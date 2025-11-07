package com.openshop.orderservice.camel.processor;

import com.openshop.orderservice.dto.InventoryRequest;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderItem;
import com.openshop.orderservice.model.SagaExecution;
import com.openshop.orderservice.model.SagaStep;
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
 * Reserves inventory for all order items
 */
@Slf4j
@Component

public class InventoryProcessor implements Processor {

    private final RestTemplate restTemplate;
    private final SagaExecutionRepository sagaExecutionRepository;
    
    private final String inventoryReduceUrl;
    
    public InventoryProcessor(RestTemplate restTemplate, 
                             SagaExecutionRepository sagaExecutionRepository,
                             @org.springframework.beans.factory.annotation.Value("${inventory.service.url:http://inventory-service:8086}") String inventoryServiceUrl) {
        this.restTemplate = restTemplate;
        this.sagaExecutionRepository = sagaExecutionRepository;
        this.inventoryReduceUrl = inventoryServiceUrl + "/api/inventory/reduce";
    }

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Reserving inventory for order: {} with {} items", order.getId(), order.getItems().size());
        
        updateSagaStep(saga, "INVENTORY_RESERVATION_STARTED", "Starting inventory reservation for " + order.getItems().size() + " items");
        
        List<UUID> deductedProducts = new ArrayList<>();
        boolean inventorySuccess = true;
        
        for (OrderItem item : order.getItems()) {
            InventoryRequest invReq = InventoryRequest.builder()
                    .productId(item.getProductId().toString())
                    .quantity(item.getQuantity())
                    .build();
            
            HttpHeaders invHeaders = new HttpHeaders();
            invHeaders.set("X-User-Id", order.getUserId().toString());
            invHeaders.set("X-Correlation-ID", order.getId().toString());
            invHeaders.set("X-Service-Name", "order-service");
            
            HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
            
            try {
                log.info("Reducing inventory for product: {} quantity: {}", item.getProductId(), item.getQuantity());
                restTemplate.postForEntity(inventoryReduceUrl, invEntity, String.class);
                deductedProducts.add(item.getProductId()); // Track successfully deducted items
                log.info("Successfully reduced inventory for product: {}", item.getProductId());
            } catch (RestClientException e) {
                log.error("Failed to reduce inventory for product: {}", item.getProductId(), e);
                inventorySuccess = false;
                updateSagaStep(saga, "INVENTORY_RESERVATION_FAILED", 
                    "Failed to reserve inventory for product: " + item.getProductId() + " - " + e.getMessage());
                break;
            }
        }
        
        if (inventorySuccess) {
            log.info("All inventory reserved successfully for order: {}", order.getId());
            updateSagaStep(saga, "INVENTORY_RESERVATION_COMPLETED", 
                "Successfully reserved inventory for all " + deductedProducts.size() + " products");
        }
        
        // Store deducted products list for potential compensation
        exchange.setProperty("deductedProducts", deductedProducts);
        
        // Set header for routing decision
        exchange.getIn().setHeader("inventorySuccess", inventorySuccess);
    }
    
    private void updateSagaStep(SagaExecution saga, String stepName, String details) {
        SagaStep step = new SagaStep();
        step.setStepName(stepName);
        step.setStatus("COMPLETED");
        step.setTimestamp(LocalDateTime.now());
        step.setDetails(details);
        saga.getCompletedSteps().add(step);
        saga.setCurrentStep(stepName);
        sagaExecutionRepository.save(saga);
    }
}
