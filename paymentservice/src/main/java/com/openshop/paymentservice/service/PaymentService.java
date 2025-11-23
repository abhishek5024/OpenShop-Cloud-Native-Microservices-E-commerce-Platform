package com.openshop.paymentservice.service;

import com.openshop.paymentservice.dto.PaymentRequest;
import com.openshop.paymentservice.dto.PaymentWebhookDTO;
import com.openshop.paymentservice.event.PaymentCompletedEvent;
import com.openshop.paymentservice.model.Payment;
import com.openshop.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.ProducerTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ProducerTemplate camelProducerTemplate;
    private final EventPublisher eventPublisher;

    // 1️⃣ Start payment with idempotency support
    @Transactional
    public Payment initiatePayment(PaymentRequest paymentRequest, String idempotencyKey) {
        
        // Check if payment with this idempotency key already exists
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            log.info("Duplicate payment request detected for idempotency key: {}, returning existing payment", idempotencyKey);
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

        //  Logic For Payment Gateway Integration would go here (omitted for brevity)

        log.info("Initiating new payment for order: {} with idempotency key: {}", paymentRequest.getOrderId(), idempotencyKey);
        return paymentRepository.save(payment);
    }

    // 2️⃣ Confirm payment (success)
    public Payment confirmPayment(UUID orderId) {
        log.info("Confirming payment for orderId: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> {
                    log.error("Payment not found for orderId: {}", orderId);
                    return new RuntimeException("No payment found");
                });

        payment.setStatus("SUCCESS");
        payment.setTimestamp(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);
        log.info("Payment confirmed - orderId: {}, transactionId: {}", orderId, saved.getTransactionId());
        return saved;
    }

    // 3️⃣ Mark payment as failed and trigger compensation via Camel
    public Payment failPayment(UUID orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found"));

        payment.setStatus("FAILED");
        payment.setTimestamp(LocalDateTime.now());
        Payment savedPayment = paymentRepository.save(payment);
        
        // Trigger compensation in Order Service via Camel
        log.warn("Payment failed for order: {}. Triggering compensation saga via Camel.", orderId);
        triggerCompensation(orderId, payment.getUserId());
        
        return savedPayment;
    }
    
    /**
     * Trigger compensation saga in Order Service using Apache Camel
     * This uses Camel's resilient routing with retry logic and error handling
     */
    private void triggerCompensation(UUID orderId, Long userId) {
        Map<String, Object> headers = new HashMap<>();
        headers.put("orderId", orderId);
        headers.put("userId", userId);
        
        try {
            log.info("Sending compensation trigger to Camel route for order: {}", orderId);
            
            // Send async via Camel (non-blocking)
            // Camel route handles retry, error handling, and DLQ
            camelProducerTemplate.sendBodyAndHeaders(
                "direct:triggerCompensation",
                null,
                headers
            );
            
            log.info("Compensation trigger sent successfully to Camel for order: {}", orderId);
        } catch (Exception e) {
            log.error("ERROR: Failed to send compensation trigger to Camel for order: {}", orderId, e);
            // Camel route will handle retries and DLQ
        }
    }

    // 4️⃣ Compensation → refund
    public Payment cancelPayment(UUID orderId) {
        log.info("Cancelling payment for orderId: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> {
                    log.error("Payment not found for cancellation - orderId: {}", orderId);
                    return new RuntimeException("No payment found");
                });

        payment.setStatus("REFUNDED");
        payment.setTimestamp(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);
        log.info("Payment refunded successfully - orderId: {}, transactionId: {}", orderId, saved.getTransactionId());
        return saved;
    }

    public Optional<Payment> getPaymentStatus(UUID orderId) {
        log.debug("Fetching payment status for orderId: {}", orderId);
        return paymentRepository.findByOrderId(orderId);
    }

    public void processPaymentWebhook(PaymentWebhookDTO webhookDTO) {

        if(Objects.equals(webhookDTO.getStatus(), "FAILED")){
            log.info("Processing failed payment webhook for orderId: {}", webhookDTO.getOrderId());

            PaymentCompletedEvent paymentCompletedEvent = PaymentCompletedEvent.builder()
                    .orderId(webhookDTO.getOrderId())
                    .status("FAILED")
                    .transactionId(webhookDTO.getTransactionId())
                    .build();

            eventPublisher.publish("payment.order.response", paymentCompletedEvent);

        } else if (Objects.equals(webhookDTO.getStatus(), "SUCCESS")){
            PaymentCompletedEvent paymentCompletedEvent = PaymentCompletedEvent.builder()
                    .orderId(webhookDTO.getOrderId())
                    .status("SUCCESS")
                    .transactionId(webhookDTO.getTransactionId())
                    .build();

            eventPublisher.publish("payment.order.response", paymentCompletedEvent);

            log.info("Processing successful payment webhook for orderId: {}", webhookDTO.getOrderId());

        }

    }
}
