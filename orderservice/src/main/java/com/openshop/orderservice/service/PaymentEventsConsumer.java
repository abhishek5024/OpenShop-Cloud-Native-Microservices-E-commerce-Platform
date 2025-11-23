package com.openshop.orderservice.service;


import com.openshop.orderservice.event.PaymentCompletedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PaymentEventsConsumer {

    private final OrderSagaService orderSagaService;

    public PaymentEventsConsumer(OrderSagaService orderSagaService) {
        this.orderSagaService = orderSagaService;
    }

    @KafkaListener(topics = "payment.order.response", groupId = "order-service-group")
    public void consumePaymentEvent(PaymentCompletedEvent event) {
        log.info("Received payment event for orderId {} with status {}", event.getOrderId(), event.getStatus());

        if ("SUCCESS".equals(event.getStatus())) {
            // Continue saga: e.g., initiate shipping
            orderSagaService.processPaymentSuccess(event.getOrderId(), event.getTransactionId());
        } else if ("FAILED".equals(event.getStatus())) {
            // Compensating transaction: cancel order, release inventory
            orderSagaService.processPaymentFailure(event.getOrderId(), event.getTransactionId());
        } else {
            log.warn("Unknown payment status {} for orderId {}", event.getStatus(), event.getOrderId());
        }
    }
}

