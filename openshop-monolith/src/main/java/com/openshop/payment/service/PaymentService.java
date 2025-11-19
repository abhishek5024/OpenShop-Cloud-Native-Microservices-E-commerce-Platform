package com.openshop.payment.service;

import com.openshop.payment.model.Payment;
import com.openshop.payment.repository.PaymentRepository;
import com.openshop.payment.dto.PaymentRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;

    /**
     * Process payment - simplified for monolithic architecture
     * No Camel/Saga needed - transactions handled by @Transactional
     */
    @Transactional
    public Payment processPayment(PaymentRequest paymentRequest) {
        log.info("Processing payment for order: {}, amount: {}", 
                paymentRequest.getOrderId(), paymentRequest.getAmount());

        // Check for duplicate payment
        Optional<Payment> existing = paymentRepository.findByOrderId(paymentRequest.getOrderId());
        if (existing.isPresent()) {
            log.info("Payment already exists for order: {}", paymentRequest.getOrderId());
            return existing.get();
        }

        Payment payment = Payment.builder()
                .orderId(paymentRequest.getOrderId())
                .userId(paymentRequest.getUserId())
                .amount(paymentRequest.getAmount())
                .transactionId(UUID.randomUUID().toString())
                .status("SUCCESS")
                .timestamp(LocalDateTime.now())
                .build();

        Payment saved = paymentRepository.save(payment);
        log.info("Payment processed successfully - orderId: {}, transactionId: {}", 
                paymentRequest.getOrderId(), saved.getTransactionId());
        
        return saved;
    }

    /**
     * Initiate payment with idempotency support
     */
    @Transactional
    public Payment initiatePayment(Payment paymentRequest, String idempotencyKey) {
        // Check if payment with this idempotency key already exists
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            log.info("Duplicate payment request detected for idempotency key: {}, returning existing payment", 
                    idempotencyKey);
            return existing.get();
        }

        Payment payment = Payment.builder()
                .orderId(paymentRequest.getOrderId())
                .userId(paymentRequest.getUserId())
                .amount(paymentRequest.getAmount())
                .transactionId(UUID.randomUUID().toString())
                .status("INITIATED")
                .idempotencyKey(idempotencyKey)
                .timestamp(LocalDateTime.now())
                .build();

        log.info("Initiating new payment for order: {} with idempotency key: {}", 
                paymentRequest.getOrderId(), idempotencyKey);
        return paymentRepository.save(payment);
    }

    /**
     * Confirm payment (success)
     */
    @Transactional
    public Payment confirmPayment(UUID orderId) {
        log.info("Confirming payment for orderId: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> {
                    log.error("Payment not found for orderId: {}", orderId);
                    return new RuntimeException("No payment found for order: " + orderId);
                });

        payment.setStatus("SUCCESS");
        payment.setTimestamp(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);
        log.info("Payment confirmed - orderId: {}, transactionId: {}", orderId, saved.getTransactionId());
        return saved;
    }

    /**
     * Mark payment as failed
     * In monolithic architecture, the @Transactional annotation will handle rollback
     */
    @Transactional
    public Payment failPayment(UUID orderId) {
        log.warn("Failing payment for orderId: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found for order: " + orderId));

        payment.setStatus("FAILED");
        payment.setTimestamp(LocalDateTime.now());
        Payment savedPayment = paymentRepository.save(payment);
        
        log.warn("Payment marked as failed for order: {}", orderId);
        return savedPayment;
    }

    /**
     * Cancel/Refund payment
     */
    @Transactional
    public Payment cancelPayment(UUID orderId) {
        log.info("Cancelling payment for orderId: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> {
                    log.error("Payment not found for cancellation - orderId: {}", orderId);
                    return new RuntimeException("No payment found for order: " + orderId);
                });

        payment.setStatus("REFUNDED");
        payment.setTimestamp(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);
        log.info("Payment refunded successfully - orderId: {}, transactionId: {}", 
                orderId, saved.getTransactionId());
        return saved;
    }

    /**
     * Get payment status by order ID
     */
    public Optional<Payment> getPaymentStatus(UUID orderId) {
        log.debug("Fetching payment status for orderId: {}", orderId);
        return paymentRepository.findByOrderId(orderId);
    }

    /**
     * Get payment by ID
     */
    public Payment getPaymentById(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new RuntimeException("Payment not found: " + paymentId));
    }
}
