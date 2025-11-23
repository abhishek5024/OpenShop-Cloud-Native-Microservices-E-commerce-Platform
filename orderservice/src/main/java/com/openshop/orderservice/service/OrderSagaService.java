package com.openshop.orderservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class OrderSagaService {

    public void processPaymentSuccess(String orderId, String transactionId) {
        log.info("Payment successful, continue saga for orderId {} txn {}", orderId, transactionId);
        // 1. Reserve inventory if not already done
        // 2. Initiate shipping
        // 3. Send notification
    }

    public void processPaymentFailure(String orderId, String transactionId) {
        log.info("Payment failed, rolling back saga for orderId {} txn {}", orderId, transactionId);
        // 1. Cancel order
        // 2. Release inventory
        // 3. Notify user
    }
}

