package com.openshop.orderservice.camel.processor;

import com.openshop.orderservice.exception.SagaCompensationException;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderStatus;
import com.openshop.orderservice.model.SagaExecution;
import com.openshop.orderservice.model.SagaStep;
import com.openshop.orderservice.repository.OrderRepository;
import com.openshop.orderservice.repository.SagaExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Compensates payment by calling payment service to refund
 */
@Slf4j
@Component

public class PaymentCompensationProcessor implements Processor {

    private final RestTemplate restTemplate;
    private final OrderRepository orderRepository;
    private final SagaExecutionRepository sagaExecutionRepository;
    
    private final String paymentCompensateUrl;
    
    public PaymentCompensationProcessor(RestTemplate restTemplate,
                                       OrderRepository orderRepository,
                                       SagaExecutionRepository sagaExecutionRepository,
                                       @org.springframework.beans.factory.annotation.Value("${payment.service.url:http://payment-service:8084}") String paymentServiceUrl) {
        this.restTemplate = restTemplate;
        this.orderRepository = orderRepository;
        this.sagaExecutionRepository = sagaExecutionRepository;
        this.paymentCompensateUrl = paymentServiceUrl + "/api/payments/cancel";
    }

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        UUID orderId = order.getId();
        
        log.info("Starting payment compensation for order: {}", orderId);
        
        updateSagaStep(saga, "PAYMENT_COMPENSATION_STARTED", "Attempting to refund payment");
        
        try {
            String cancelUrl = paymentCompensateUrl + "/" + orderId;
            log.info("Calling payment service to cancel payment: {}", cancelUrl);
            
            // Add service name header for internal service authentication
            org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
            headers.set("X-Service-Name", "order-service");
            org.springframework.http.HttpEntity<Void> request = new org.springframework.http.HttpEntity<>(headers);
            
            restTemplate.postForEntity(cancelUrl, request, Void.class);
            log.info("Payment compensation successful for order: {}", orderId);
            updateSagaStep(saga, "PAYMENT_COMPENSATION_COMPLETED", "Payment refunded successfully");
        } catch (RestClientException e) {
            log.error("CRITICAL: Payment compensation failed for order: {}", orderId, e);
            updateSagaStep(saga, "PAYMENT_COMPENSATION_FAILED", 
                "CRITICAL: Payment refund failed - manual intervention required: " + e.getMessage());
            
            // Update order status to indicate compensation failure
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            orderRepository.save(order);
            
            throw new SagaCompensationException("Payment compensation failed for order: " + orderId, e);
        }
        
        // Update order status
        order.setStatus(OrderStatus.PAYMENT_FAILED);
        orderRepository.save(order);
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
