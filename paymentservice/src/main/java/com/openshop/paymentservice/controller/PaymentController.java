package com.openshop.paymentservice.controller;

import com.openshop.paymentservice.model.Payment;
import com.openshop.paymentservice.service.PaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/initiate")
    public Payment initiatePayment(@RequestBody Payment paymentRequest, @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        // Generate idempotency key if not provided
        if (idempotencyKey == null || idempotencyKey.isEmpty()) {
            idempotencyKey = paymentRequest.getOrderId().toString() + "-payment";
        }
        log.info("Payment initiation request - orderId: {}, userId: {}, amount: {}, idempotencyKey: {}", 
                paymentRequest.getOrderId(), paymentRequest.getUserId(), paymentRequest.getAmount(), idempotencyKey);
        Payment payment = paymentService.initiatePayment(paymentRequest, idempotencyKey);
        log.info("Payment initiated successfully - orderId: {}, transactionId: {}, status: {}", 
                payment.getOrderId(), payment.getTransactionId(), payment.getStatus());
        return payment;
    }

    @PostMapping("/process/{orderId}")
    public Payment processPayment(@PathVariable UUID orderId, @RequestParam boolean success) {
        log.info("Processing payment for orderId: {}, success: {}", orderId, success);
        if(success) {
            Payment payment = paymentService.confirmPayment(orderId);
            log.info("Payment confirmed successfully - orderId: {}, transactionId: {}", orderId, payment.getTransactionId());
            return payment;
        }
        else {
            Payment payment = paymentService.failPayment(orderId);
            log.warn("Payment failed - orderId: {}, transactionId: {}", orderId, payment.getTransactionId());
            return payment;
        }
    }

    @GetMapping("/{orderId}")
    public Optional<Payment> getPaymentStatus(@PathVariable UUID orderId) {
        log.debug("Payment status check - orderId: {}", orderId);
        Optional<Payment> payment = paymentService.getPaymentStatus(orderId);
        if (payment.isPresent()) {
            log.debug("Payment found - orderId: {}, status: {}", orderId, payment.get().getStatus());
        } else {
            log.debug("Payment not found - orderId: {}", orderId);
        }
        return payment;
    }

    // Compensation endpoint for Saga pattern
    @PostMapping("/cancel/{orderId}")
    public Payment cancelPayment(@PathVariable UUID orderId) {
        log.info("Payment cancellation request - orderId: {}", orderId);
        Payment payment = paymentService.cancelPayment(orderId);
        log.info("Payment cancelled/refunded - orderId: {}, transactionId: {}, status: {}", 
                orderId, payment.getTransactionId(), payment.getStatus());
        return payment;
    }
}
