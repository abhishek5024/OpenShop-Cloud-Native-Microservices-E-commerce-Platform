package com.openshop.orderservice.camel.processor;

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

import java.time.LocalDateTime;

/**
 * Creates order in database with PENDING_PAYMENT status
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCreationProcessor implements Processor {

    private final OrderRepository orderRepository;
    private final SagaExecutionRepository sagaExecutionRepository;

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Creating order with status PENDING_PAYMENT for order: {}", order.getId());
        
        // Set order status and save
        order.setStatus(OrderStatus.PAYMENT_PENDING);
        orderRepository.save(order);
        
        // Update saga execution
        updateSagaStep(saga, "ORDER_CREATED", "Order created with status PENDING_PAYMENT");
        
        // Update exchange body with saved order
        exchange.getIn().setBody(order);
        
        log.info("Order created successfully: {}", order.getId());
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
