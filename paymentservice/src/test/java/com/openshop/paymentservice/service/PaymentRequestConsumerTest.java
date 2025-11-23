package com.openshop.paymentservice.service;

import com.openshop.events.constants.KafkaTopics;
import com.openshop.events.order.OrderPaymentRequestEvent;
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
class PaymentRequestConsumerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentRequestConsumer paymentRequestConsumer;

    private UUID orderId;
    private Long userId;
    private Double amount;
    private String correlationId;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        userId = 1L;
        amount = 250.00;
        correlationId = orderId.toString();
    }

    // ==================== SUCCESSFUL PAYMENT TESTS ====================

    @Test
    void consumePaymentRequest_shouldProcessPaymentSuccessfully() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        verify(paymentService).processPayment(orderId, userId, amount);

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
        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(response.getTransactionId()).isEqualTo("txn-" + orderId);
        assertThat(response.getAmount()).isEqualTo(amount);
        assertThat(response.getPaymentMethod()).isEqualTo("CARD");
        assertThat(response.getFailureReason()).isNull();
        assertThat(response.getCorrelationId()).isEqualTo(correlationId);
    }

    @Test
    void consumePaymentRequest_shouldPublishSuccessResponseWithCorrectTransactionId() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount)).thenReturn(true);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getTransactionId()).startsWith("txn-");
        assertThat(response.getTransactionId()).contains(orderId.toString());
    }

    // ==================== PAYMENT FAILURE TESTS ====================

    @Test
    void consumePaymentRequest_shouldHandlePaymentFailure() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount)).thenReturn(false);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        verify(paymentService).processPayment(orderId, userId, amount);

        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).isEqualTo("Payment processing failed");
        assertThat(response.getOrderId()).isEqualTo(orderId);
        assertThat(response.getUserId()).isEqualTo(userId);
    }

    @Test
    void consumePaymentRequest_shouldPublishFailureResponse_whenServiceReturnsFalse() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount)).thenReturn(false);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getTransactionId()).isNotNull();
        assertThat(response.getAmount()).isEqualTo(amount);
    }

    // ==================== EXCEPTION HANDLING TESTS ====================

    @Test
    void consumePaymentRequest_shouldHandleException_duringPaymentProcessing() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount))
                .thenThrow(new RuntimeException("Payment gateway timeout"));

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).contains("Payment processing error");
        assertThat(response.getFailureReason()).contains("Payment gateway timeout");
    }

    @Test
    void consumePaymentRequest_shouldPublishFailureResponse_whenUnexpectedException() {
        // Given
        OrderPaymentRequestEvent event = createPaymentRequestEvent();
        when(paymentService.processPayment(orderId, userId, amount))
                .thenThrow(new NullPointerException("Unexpected error"));

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).isNotNull();
    }

    // ==================== EVENT VALIDATION TESTS ====================

    @Test
    void consumePaymentRequest_shouldHandleZeroAmount() {
        // Given
        OrderPaymentRequestEvent event = OrderPaymentRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .amount(0.0)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(paymentService.processPayment(orderId, userId, 0.0)).thenReturn(false);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        verify(paymentService).processPayment(orderId, userId, 0.0);
        
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
    }

    @Test
    void consumePaymentRequest_shouldHandleLargeAmount() {
        // Given
        Double largeAmount = 999999.99;
        OrderPaymentRequestEvent event = OrderPaymentRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .amount(largeAmount)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(paymentService.processPayment(orderId, userId, largeAmount)).thenReturn(true);

        // When
        paymentRequestConsumer.consumePaymentRequest(event);

        // Then
        verify(paymentService).processPayment(orderId, userId, largeAmount);
        
        ArgumentCaptor<PaymentResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(PaymentResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_ORDER_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        PaymentResponseEvent response = responseCaptor.getValue();
        assertThat(response.getAmount()).isEqualTo(largeAmount);
    }

    // ==================== HELPER METHODS ====================

    private OrderPaymentRequestEvent createPaymentRequestEvent() {
        return OrderPaymentRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .amount(amount)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
    }
}
