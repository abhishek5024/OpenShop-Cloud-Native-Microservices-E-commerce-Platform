package com.openshop.payment.controller;

import com.openshop.payment.dto.InitiatePaymentRequestDTO;
import com.openshop.payment.model.Payment;
import com.openshop.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Initiate a new payment (POST /api/payments)
     * Returns 201 Created with Location header
     */
    @PostMapping
    public ResponseEntity<Payment> initiatePayment(
            @Valid @RequestBody InitiatePaymentRequestDTO paymentRequest, 
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        // Generate idempotency key if not provided
        if (idempotencyKey == null || idempotencyKey.isEmpty()) {
            idempotencyKey = paymentRequest.getOrderId().toString() + "-payment";
        }
        log.info("Payment initiation request - orderId: {}, userId: {}, idempotencyKey: {}",
                paymentRequest.getOrderId(), paymentRequest.getUserId() , idempotencyKey);
        Payment payment = paymentService.initiatePayment(paymentRequest, idempotencyKey);
        log.info("Payment initiated successfully - orderId: {}, transactionId: {}, status: {}", 
                payment.getOrderId(), payment.getTransactionId(), payment.getStatus());
        
        // Return 201 Created with Location header
        return ResponseEntity.created(
            org.springframework.web.servlet.support.ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(payment.getOrderId())
                .toUri()
        ).body(payment);
    }

    /**
     * Confirm payment (PUT /api/payments/{orderId}/confirm)
     * Returns 200 OK
     */
    @PutMapping("/{orderId}/confirm")
    public ResponseEntity<Payment> confirmPayment(@PathVariable UUID orderId) {
        log.info("Confirming payment for orderId: {}", orderId);
        Payment payment = paymentService.confirmPayment(orderId);
        log.info("Payment confirmed successfully - orderId: {}, transactionId: {}", orderId, payment.getTransactionId());
        return ResponseEntity.ok(payment);
    }

    /**
     * Mark payment as failed (PUT /api/payments/{orderId}/fail)
     * Returns 200 OK
     */
    @PutMapping("/{orderId}/fail")
    public ResponseEntity<Payment> failPayment(@PathVariable UUID orderId) {
        log.warn("Marking payment as failed for orderId: {}", orderId);
        Payment payment = paymentService.failPayment(orderId);
        log.warn("Payment failed - orderId: {}, transactionId: {}", orderId, payment.getTransactionId());
        return ResponseEntity.ok(payment);
    }

    /**
     * Get payment status (GET /api/payments/{orderId})
     * Returns 200 OK or 404 Not Found
     */
    @GetMapping("/{orderId}")
    public ResponseEntity<Payment> getPaymentStatus(@PathVariable UUID orderId) {
        log.debug("Payment status check - orderId: {}", orderId);
        return paymentService.getPaymentStatus(orderId)
                .map(payment -> {
                    log.debug("Payment found - orderId: {}, status: {}", orderId, payment.getStatus());
                    return ResponseEntity.ok(payment);
                })
                .orElseGet(() -> {
                    log.debug("Payment not found - orderId: {}", orderId);
                    return ResponseEntity.notFound().build();
                });
    }

    /**
     * Cancel/refund payment (DELETE /api/payments/{orderId})
     * Compensation endpoint for Saga pattern
     * Returns 200 OK
     */
    @DeleteMapping("/{orderId}")
    public ResponseEntity<Payment> cancelPayment(@PathVariable UUID orderId) {
        log.info("Payment cancellation request - orderId: {}", orderId);
        Payment payment = paymentService.cancelPayment(orderId);
        log.info("Payment cancelled/refunded - orderId: {}, transactionId: {}, status: {}", 
                orderId, payment.getTransactionId(), payment.getStatus());
        return ResponseEntity.ok(payment);
    }
}
