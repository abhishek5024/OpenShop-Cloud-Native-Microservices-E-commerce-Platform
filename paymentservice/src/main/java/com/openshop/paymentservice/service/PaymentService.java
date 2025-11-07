package com.openshop.paymentservice.service;

import com.openshop.paymentservice.model.Payment;
import com.openshop.paymentservice.repository.PaymentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final RestTemplate restTemplate;
    
    private static final String ORDER_SERVICE_COMPENSATE_URL = "http://localhost:8083/api/orders/compensate";

    public PaymentService(PaymentRepository paymentRepository, RestTemplate restTemplate) {
        this.paymentRepository = paymentRepository;
        this.restTemplate = restTemplate;
    }

    // 1️⃣ Start payment with idempotency support
    @Transactional
    public Payment initiatePayment(Payment paymentRequest, String idempotencyKey) {
        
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

        log.info("Initiating new payment for order: {} with idempotency key: {}", paymentRequest.getOrderId(), idempotencyKey);
        return paymentRepository.save(payment);
    }

    // 2️⃣ Confirm payment (success)
    public Payment confirmPayment(UUID orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found"));

        payment.setStatus("SUCCESS");
        payment.setTimestamp(LocalDateTime.now());
        return paymentRepository.save(payment);
    }

    // 3️⃣ Mark payment as failed and trigger compensation
    public Payment failPayment(UUID orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found"));

        payment.setStatus("FAILED");
        payment.setTimestamp(LocalDateTime.now());
        Payment savedPayment = paymentRepository.save(payment);
        
        // Trigger compensation in Order Service
        log.warn("Payment failed for order: {}. Triggering compensation saga.", orderId);
        triggerCompensation(orderId, payment.getUserId());
        
        return savedPayment;
    }
    
    // Trigger compensation saga in Order Service
    private void triggerCompensation(UUID orderId, Long userId) {
        try {
            String compensateUrl = ORDER_SERVICE_COMPENSATE_URL + "/" + orderId;
            
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-User-Id", String.valueOf(userId));
            headers.set("X-Correlation-ID", orderId.toString());
            headers.set("X-Compensation-Trigger", "PAYMENT_FAILURE");
            
            HttpEntity<Void> entity = new HttpEntity<>(headers);
            
            log.info("Triggering compensation for order: {} due to payment failure", orderId);
            restTemplate.postForEntity(compensateUrl, entity, String.class);
            log.info("Compensation triggered successfully for order: {}", orderId);
        } catch (Exception e) {
            log.error("CRITICAL: Failed to trigger compensation for order: {} - manual intervention required", orderId, e);
        }
    }

    // 4️⃣ Compensation → refund
    public Payment cancelPayment(UUID orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found"));

        payment.setStatus("REFUNDED");
        payment.setTimestamp(LocalDateTime.now());
        return paymentRepository.save(payment);
    }

    public Optional<Payment> getPaymentStatus(UUID orderId) {
        return paymentRepository.findByOrderId(orderId);
    }
}
