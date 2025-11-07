package com.openshop.orderservice.camel.processor;

import com.openshop.orderservice.dto.PaymentRequest;
import com.openshop.orderservice.model.Order;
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

/**
 * Processes payment through Payment Service
 */
@Slf4j
@Component
public class PaymentProcessor implements Processor {

    private final RestTemplate restTemplate;
    private final SagaExecutionRepository sagaExecutionRepository;
    
    private final String paymentServiceUrl;
    
    public PaymentProcessor(RestTemplate restTemplate, 
                           SagaExecutionRepository sagaExecutionRepository,
                           @org.springframework.beans.factory.annotation.Value("${payment.service.url:http://payment-service:8084}") String paymentServiceUrl) {
        this.restTemplate = restTemplate;
        this.sagaExecutionRepository = sagaExecutionRepository;
        this.paymentServiceUrl = paymentServiceUrl + "/api/payments/initiate";
    }

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Processing payment for order: {} amount: {}", order.getId(), order.getTotalPrice());
        
        // Update saga step
        updateSagaStep(saga, "PAYMENT_INITIATED", "Initiating payment");
        
        // Create payment request
        PaymentRequest paymentReq = PaymentRequest.builder()
                .orderId(order.getId())
                .userId(order.getUserId())
                .amount(order.getTotalPrice())
                .status("INITIATED")
                .build();
        
        // Create idempotency key
        String idempotencyKey = order.getId().toString() + "-payment";
        
        // Set headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", order.getUserId().toString());
        headers.set("Idempotency-Key", idempotencyKey);
        headers.set("X-Correlation-ID", order.getId().toString());
        headers.set("X-Service-Name", "order-service");
        
        HttpEntity<PaymentRequest> entity = new HttpEntity<>(paymentReq, headers);
        
        boolean paymentSuccess = false;
        
        try {
            log.info("Calling payment service with idempotency key: {}", idempotencyKey);
            restTemplate.postForEntity(paymentServiceUrl, entity, String.class);
            paymentSuccess = true;
            log.info("Payment successful for order: {}", order.getId());
            updateSagaStep(saga, "PAYMENT_COMPLETED", "Payment processed successfully");
        } catch (RestClientException e) {
            log.error("Payment failed for order: {}", order.getId(), e);
            updateSagaStep(saga, "PAYMENT_FAILED", "Payment processing failed: " + e.getMessage());
        }
        
        // Set header for routing decision
        exchange.getIn().setHeader("paymentSuccess", paymentSuccess);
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
