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
 * Completes the order saga by updating order status to CONFIRMED
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCompletionProcessor implements Processor {

    private final OrderRepository orderRepository;
    private final SagaExecutionRepository sagaExecutionRepository;

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Completing order: {}", order.getId());
        
        // Update order status to CONFIRMED
        order.setStatus(OrderStatus.CREATED);
        order.setCreatedAt(LocalDateTime.now());
        orderRepository.save(order);
        
        // Update saga execution to COMPLETED
        saga.setStatus("COMPLETED");
        saga.setCurrentStep("COMPLETED");
        saga.setCompletedAt(LocalDateTime.now());
        
        SagaStep finalStep = new SagaStep();
        finalStep.setStepName("ORDER_CONFIRMED");
        finalStep.setStatus("COMPLETED");
        finalStep.setTimestamp(LocalDateTime.now());
        finalStep.setDetails("Order confirmed and saga completed successfully");
        saga.getCompletedSteps().add(finalStep);
        
        sagaExecutionRepository.save(saga);
        
        log.info("Order saga completed successfully for order: {}", order.getId());
    }
}
