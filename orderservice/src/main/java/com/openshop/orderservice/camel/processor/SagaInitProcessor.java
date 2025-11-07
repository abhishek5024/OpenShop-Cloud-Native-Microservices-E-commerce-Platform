package com.openshop.orderservice.camel.processor;

import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.SagaExecution;
import com.openshop.orderservice.repository.SagaExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Initializes saga execution tracking for Camel saga
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SagaInitProcessor implements Processor {

    private final SagaExecutionRepository sagaExecutionRepository;

    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        
        log.info("Initializing saga execution for order: {}", order.getId());
        
        // Create saga execution record
        SagaExecution saga = SagaExecution.builder()
                .orderId(order.getId())
                .sagaType("ORDER_PLACEMENT_CAMEL")
                .currentStep("SAGA_INITIALIZED")
                .status("IN_PROGRESS")
                .startedAt(LocalDateTime.now())
                .completedSteps(new ArrayList<>())
                .build();
        
        saga = sagaExecutionRepository.save(saga);
        
        // Store saga in exchange properties for access by other processors
        exchange.setProperty("sagaExecution", saga);
        exchange.setProperty("sagaId", saga.getId());
        
        // Set headers for routing
        exchange.getIn().setHeader("orderId", order.getId());
        exchange.getIn().setHeader("userId", order.getUserId());
        
        log.info("Saga execution initialized with ID: {} for order: {}", saga.getId(), order.getId());
    }
}
