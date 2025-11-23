package com.openshop.paymentservice.service;

import com.openshop.events.constants.KafkaTopics;
import com.openshop.events.payment.PaymentRefundRequestEvent;
import com.openshop.events.payment.PaymentResponseEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentRefundConsumerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentRefundConsumer paymentRefundConsumer;

    private UUID orderId;
    private Long userId;
    private Double amount;
    private String transactionId;
    private String correlationId;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        userId = 1L;
        amount = 250.00;
        transactionId = "txn-" + orderId;
        correlationId = orderId.toString();
    }

    // ==================== SUCCESSFUL REFUND TESTS ====================

    @Test
    void consumeRefundRequest_shouldProcessRefundSuccessfully() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("USER_CANCELLED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, amount);

        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getOrderId()).isEqualTo(orderId);
        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getStatus()).isEqualTo("REFUNDED");
        assertThat(response.getTransactionId()).isEqualTo(transactionId);
        assertThat(response.getAmount()).isEqualTo(amount);
        assertThat(response.getPaymentMethod()).isEqualTo("CARD");
        assertThat(response.getFailureReason()).isNull();
        assertThat(response.getCorrelationId()).isEqualTo(correlationId);
    }

    @Test
    void consumeRefundRequest_shouldPublishRefundedStatus_whenServiceReturnsTrue() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("INVENTORY_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUNDED");
        assertThat(response.getTransactionId()).isEqualTo(transactionId);
    }

    // ==================== REFUND FAILURE TESTS ====================

    @Test
    void consumeRefundRequest_shouldHandleRefundFailure() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("SHIPPING_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(false);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, amount);

        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUND_FAILED");
        assertThat(response.getFailureReason()).isEqualTo("Technical failure during refund");
        assertThat(response.getOrderId()).isEqualTo(orderId);
        assertThat(response.getUserId()).isEqualTo(userId);
    }

    @Test
    void consumeRefundRequest_shouldPublishRefundFailedResponse_whenServiceReturnsFalse() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("USER_CANCELLED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(false);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUND_FAILED");
        assertThat(response.getTransactionId()).isEqualTo(transactionId);
        assertThat(response.getAmount()).isEqualTo(amount);
    }

    // ==================== EXCEPTION HANDLING TESTS ====================

    @Test
    void consumeRefundRequest_shouldHandleException_duringRefundProcessing() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("INVENTORY_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount))
                .thenThrow(new RuntimeException("Payment gateway unavailable"));

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUND_FAILED");
        assertThat(response.getFailureReason()).contains("Refund processing error");
        assertThat(response.getFailureReason()).contains("Payment gateway unavailable");
    }

    @Test
    void consumeRefundRequest_shouldPublishFailureResponse_whenUnexpectedException() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("SHIPPING_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount))
                .thenThrow(new NullPointerException("Unexpected error"));

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUND_FAILED");
        assertThat(response.getFailureReason()).isNotNull();
    }

    // ==================== REFUND REASON VALIDATION TESTS ====================

    @Test
    void consumeRefundRequest_shouldProcessRefund_forInventoryFailureReason() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("INVENTORY_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, amount);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                any(PaymentResponseEvent.class)
        );
    }

    @Test
    void consumeRefundRequest_shouldProcessRefund_forShippingFailureReason() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("SHIPPING_FAILED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, amount);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                any(PaymentResponseEvent.class)
        );
    }

    @Test
    void consumeRefundRequest_shouldProcessRefund_forUserCancelledReason() {
        // Given
        PaymentRefundRequestEvent event = createRefundRequestEvent("USER_CANCELLED");
        when(paymentService.refundPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, amount);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                any(PaymentResponseEvent.class)
        );
    }

    // ==================== EVENT VALIDATION TESTS ====================

    @Test
    void consumeRefundRequest_shouldHandleZeroAmount() {
        // Given
        PaymentRefundRequestEvent event = PaymentRefundRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .transactionId(transactionId)
                .amount(0.0)
                .reason("USER_CANCELLED")
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(paymentService.refundPayment(orderId, userId, 0.0)).thenReturn(false);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, 0.0);
        
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("REFUND_FAILED");
    }

    @Test
    void consumeRefundRequest_shouldHandleLargeAmount() {
        // Given
        Double largeAmount = 999999.99;
        PaymentRefundRequestEvent event = PaymentRefundRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .transactionId(transactionId)
                .amount(largeAmount)
                .reason("INVENTORY_FAILED")
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(paymentService.refundPayment(orderId, userId, largeAmount)).thenReturn(true);

        // When
        paymentRefundConsumer.consumeRefundRequest(event);

        // Then
        verify(paymentService).refundPayment(orderId, userId, largeAmount);
        
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getAmount()).isEqualTo(largeAmount);
        assertThat(response.getStatus()).isEqualTo("REFUNDED");
    }

    // ==================== HELPER METHODS ====================

    private PaymentRefundRequestEvent createRefundRequestEvent(String reason) {
        return PaymentRefundRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .transactionId(transactionId)
                .amount(amount)
                .reason(reason)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
    }
}
