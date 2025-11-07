package com.openshop.orderservice.camel.processor;

import com.openshop.orderservice.dto.InventoryRequest;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderItem;
import com.openshop.orderservice.model.SagaExecution;
import com.openshop.orderservice.model.SagaStep;
import com.openshop.orderservice.repository.OrderRepository;
import com.openshop.orderservice.repository.SagaExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Compensates inventory by restoring stock for deducted products
 */
@Slf4j
@Component

public class InventoryCompensationProcessor implements Processor {

    private final RestTemplate restTemplate;
    private final OrderRepository orderRepository;
    private final SagaExecutionRepository sagaExecutionRepository;
    
    private final String inventoryIncreaseUrl;
    
    public InventoryCompensationProcessor(RestTemplate restTemplate,
                                         OrderRepository orderRepository,
                                         SagaExecutionRepository sagaExecutionRepository,
                                         @org.springframework.beans.factory.annotation.Value("${inventory.service.url:http://inventory-service:8086}") String inventoryServiceUrl) {
        this.restTemplate = restTemplate;
        this.orderRepository = orderRepository;
        this.sagaExecutionRepository = sagaExecutionRepository;
        this.inventoryIncreaseUrl = inventoryServiceUrl + "/api/inventory/increase";
    }

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        // Get list of products that were successfully deducted
        @SuppressWarnings("unchecked")
        List<UUID> deductedProducts = exchange.getProperty("deductedProducts", List.class);
        
        // If no deductedProducts list exists, assume all items need restoration
        // (This happens when compensation is triggered externally, e.g., from payment service)
        if (deductedProducts == null) {
            deductedProducts = order.getItems().stream()
                    .map(OrderItem::getProductId)
                    .toList();
            log.info("No deductedProducts list found, will attempt to restore all {} items", deductedProducts.size());
        }
        
        log.info("Starting inventory compensation for order: {} - restoring {} products", 
            order.getId(), deductedProducts.size());
        
        updateSagaStep(saga, "INVENTORY_COMPENSATION_STARTED", 
            "Restoring inventory for " + deductedProducts.size() + " products");
        
        int restored = 0;
        List<UUID> failedRestores = new ArrayList<>();
        
        // Only restore items that were actually deducted
        for (UUID productId : deductedProducts) {
            OrderItem item = order.getItems().stream()
                    .filter(i -> i.getProductId().equals(productId))
                    .findFirst()
                    .orElse(null);
            
            if (item != null) {
                InventoryRequest invReq = InventoryRequest.builder()
                        .productId(productId.toString())
                        .quantity(item.getQuantity())
                        .build();
                
                HttpHeaders invHeaders = new HttpHeaders();
                invHeaders.set("X-User-Id", order.getUserId().toString());
                invHeaders.set("X-Correlation-ID", order.getId().toString());
                invHeaders.set("X-Saga-Action", "COMPENSATION");
                invHeaders.set("X-Service-Name", "order-service");
                
                HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
                
                try {
                    log.info("Restoring inventory for product: {} quantity: {}", productId, item.getQuantity());
                    restTemplate.postForEntity(inventoryIncreaseUrl, invEntity, String.class);
                    restored++;
                    log.info("Successfully restored inventory for product: {}", productId);
                } catch (RestClientException e) {
                    log.error("CRITICAL: Failed to restore inventory for product: {}", productId, e);
                    failedRestores.add(productId);
                }
            }
        }
        
        if (!failedRestores.isEmpty()) {
            String errorMsg = "CRITICAL: Failed to restore inventory for products: " + failedRestores + 
                " - manual intervention required";
            updateSagaStep(saga, "INVENTORY_COMPENSATION_PARTIAL", errorMsg);
            log.error(errorMsg);
            
            // Update order status to indicate partial compensation
            order.setStatus("FAILED_INVENTORY_COMPENSATION_PARTIAL");
            orderRepository.save(order);
        } else {
            updateSagaStep(saga, "INVENTORY_COMPENSATION_COMPLETED", 
                "Successfully restored inventory for " + restored + " products");
            log.info("Inventory compensation completed successfully for order: {}", order.getId());
            
            // Update order status
            order.setStatus("FAILED_INVENTORY");
            orderRepository.save(order);
        }
    }
    
    private void updateSagaStep(SagaExecution saga, String stepName, String details) {
        // Only update saga if it exists (may be null for external compensation)
        if (saga != null) {
            SagaStep step = new SagaStep();
            step.setStepName(stepName);
            step.setStatus("COMPLETED");
            step.setTimestamp(LocalDateTime.now());
            step.setDetails(details);
            saga.getCompletedSteps().add(step);
            saga.setCurrentStep(stepName);
            sagaExecutionRepository.save(saga);
        } else {
            log.debug("Saga is null, skipping saga step update for: {}", stepName);
        }
    }
}
