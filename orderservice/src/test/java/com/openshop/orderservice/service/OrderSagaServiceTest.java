package com.openshop.orderservice.service;

import com.openshop.events.constants.KafkaTopics;
import com.openshop.events.inventory.InventoryRestoreRequestEvent;
import com.openshop.events.order.OrderInventoryReserveRequestEvent;
import com.openshop.events.order.OrderNotificationRequestEvent;
import com.openshop.events.order.OrderShippingRequestEvent;
import com.openshop.events.payment.PaymentRefundRequestEvent;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderItem;
import com.openshop.orderservice.model.OrderStatus;
import com.openshop.orderservice.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderSagaServiceTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderSagaService orderSagaService;

    private Order testOrder;
    private UUID orderId;
    private Long userId;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        userId = 1L;

        OrderItem item1 = OrderItem.builder()
                .id(1L)
                .productId(100L)
                .quantity(2)
                .price(new BigDecimal("50.00"))
                .build();

        OrderItem item2 = OrderItem.builder()
                .id(2L)
                .productId(200L)
                .quantity(1)
                .price(new BigDecimal("100.00"))
                .build();

        testOrder = Order.builder()
                .id(orderId)
                .userId(userId)
                .status(OrderStatus.PENDING)
                .totalPrice(new BigDecimal("200.00"))
                .items(Arrays.asList(item1, item2))
                .build();
    }

    // ==================== PAYMENT SUCCESS TESTS ====================

    @Test
    void processPaymentSuccess_shouldUpdateOrderStatusAndPublishInventoryReserveRequest() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processPaymentSuccess(orderId, "txn-123");

        // Then
        verify(orderRepository).findById(orderId);
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.PAYMENT_COMPLETED
        ));

        ArgumentCaptor<OrderInventoryReserveRequestEvent> eventCaptor =
                ArgumentCaptor.forClass(OrderInventoryReserveRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_INVENTORY_RESERVE_REQUEST),
                eq(orderId.toString()),
                eventCaptor.capture()
        );

        OrderInventoryReserveRequestEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getOrderId()).isEqualTo(orderId);
        assertThat(capturedEvent.getUserId()).isEqualTo(userId);
        assertThat(capturedEvent.getItems()).hasSize(2);
        assertThat(capturedEvent.getCorrelationId()).isEqualTo(orderId.toString());
    }

    @Test
    void processPaymentSuccess_shouldThrowException_whenOrderNotFound() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> orderSagaService.processPaymentSuccess(orderId, "txn-123"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Order not found");

        verify(orderRepository, never()).save(any());
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    // ==================== INVENTORY RESERVE SUCCESS TESTS ====================

    @Test
    void processInventoryReserveSuccess_shouldUpdateOrderStatusAndPublishShippingRequest() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processInventoryReserveSuccess(orderId);

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.INVENTORY_RESERVED
        ));

        ArgumentCaptor<OrderShippingRequestEvent> eventCaptor =
                ArgumentCaptor.forClass(OrderShippingRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_SHIPPING_REQUEST),
                eq(orderId.toString()),
                eventCaptor.capture()
        );

        OrderShippingRequestEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getOrderId()).isEqualTo(orderId);
        assertThat(capturedEvent.getUserId()).isEqualTo(userId);
        assertThat(capturedEvent.getOrderAmount()).isEqualTo(testOrder.getTotalPrice());
    }

    // ==================== SHIPPING SUCCESS TESTS ====================

    @Test
    void processShippingSuccess_shouldCompleteOrderAndPublishNotification() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processShippingSuccess(orderId, "ship-123", "TRACK-456");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.CONFIRMED
        ));

        ArgumentCaptor<OrderNotificationRequestEvent> eventCaptor =
                ArgumentCaptor.forClass(OrderNotificationRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_NOTIFICATION_REQUEST),
                eq(orderId.toString()),
                eventCaptor.capture()
        );

        OrderNotificationRequestEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getOrderId()).isEqualTo(orderId);
        assertThat(capturedEvent.getNotificationType()).isEqualTo("ORDER_CONFIRMED");
        assertThat(capturedEvent.getMessage()).contains("TRACK-456");
    }

    // ==================== PAYMENT FAILURE TESTS ====================

    @Test
    void processPaymentFailure_shouldMarkOrderAsFailed() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processPaymentFailure(orderId, "txn-123");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.FAILED
        ));
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    // ==================== INVENTORY FAILURE COMPENSATION TESTS ====================

    @Test
    void processInventoryReserveFailure_shouldRefundPaymentAndMarkOrderOutOfStock() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processInventoryReserveFailure(orderId, "Insufficient stock");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.OUT_OF_STOCK
        ));

        ArgumentCaptor<PaymentRefundRequestEvent> eventCaptor =
                ArgumentCaptor.forClass(PaymentRefundRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_REFUND_REQUEST),
                eq(orderId.toString()),
                eventCaptor.capture()
        );

        PaymentRefundRequestEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getOrderId()).isEqualTo(orderId);
        assertThat(capturedEvent.getReason()).isEqualTo("INVENTORY_FAILED");
        assertThat(capturedEvent.getAmount()).isEqualTo(testOrder.getTotalPrice());
    }

    // ==================== SHIPPING FAILURE COMPENSATION TESTS ====================

    @Test
    void processShippingFailure_shouldRestoreInventoryRefundPaymentAndCancelOrder() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processShippingFailure(orderId, "Shipping service unavailable");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.FAILED
        ));

        // Verify inventory restore request
        ArgumentCaptor<InventoryRestoreRequestEvent> inventoryCaptor =
                ArgumentCaptor.forClass(InventoryRestoreRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_INVENTORY_RESTORE_REQUEST),
                eq(orderId.toString()),
                inventoryCaptor.capture()
        );

        InventoryRestoreRequestEvent inventoryEvent = inventoryCaptor.getValue();
        assertThat(inventoryEvent.getOrderId()).isEqualTo(orderId);
        assertThat(inventoryEvent.getReason()).isEqualTo("SHIPPING_FAILED");
        assertThat(inventoryEvent.getItems()).hasSize(2);

        // Verify refund request
        ArgumentCaptor<PaymentRefundRequestEvent> refundCaptor =
                ArgumentCaptor.forClass(PaymentRefundRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_REFUND_REQUEST),
                eq(orderId.toString()),
                refundCaptor.capture()
        );

        PaymentRefundRequestEvent refundEvent = refundCaptor.getValue();
        assertThat(refundEvent.getOrderId()).isEqualTo(orderId);
        assertThat(refundEvent.getReason()).isEqualTo("SHIPPING_FAILED");
    }

    // ==================== REFUND SUCCESS TESTS ====================

    @Test
    void processPaymentRefundSuccess_shouldMarkOrderAsRefunded() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processPaymentRefundSuccess(orderId, "txn-123");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.REFUNDED
        ));
    }

    // ==================== REFUND FAILURE TESTS ====================

    @Test
    void processPaymentRefundFailure_shouldMarkOrderAsRefundFailedAndNotifyAdmin() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.processPaymentRefundFailure(orderId, "Bank declined");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.REFUND_FAILED
        ));

        ArgumentCaptor<OrderNotificationRequestEvent> eventCaptor =
                ArgumentCaptor.forClass(OrderNotificationRequestEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_NOTIFICATION_REQUEST),
                eq(orderId.toString()),
                eventCaptor.capture()
        );

        OrderNotificationRequestEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getNotificationType()).isEqualTo("REFUND_FAILED");
        assertThat(capturedEvent.getMessage()).contains("Manual intervention required");
    }

    // ==================== USER CANCELLATION TESTS ====================

    @Test
    void cancelOrder_shouldCancelOrderWithInventoryReserved() {
        // Given
        testOrder.setStatus(OrderStatus.INVENTORY_RESERVED);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.cancelOrder(orderId, userId, "Changed my mind");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.CANCELLED
        ));

        // Verify both inventory restore and refund requests
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_INVENTORY_RESTORE_REQUEST),
                eq(orderId.toString()),
                any(InventoryRestoreRequestEvent.class)
        );
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_REFUND_REQUEST),
                eq(orderId.toString()),
                any(PaymentRefundRequestEvent.class)
        );
        verify(kafkaTemplate).send(
                eq(KafkaTopics.ORDER_NOTIFICATION_REQUEST),
                eq(orderId.toString()),
                any(OrderNotificationRequestEvent.class)
        );
    }

    @Test
    void cancelOrder_shouldCancelOrderWithPaymentCompleted() {
        // Given
        testOrder.setStatus(OrderStatus.PAYMENT_COMPLETED);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));
        when(orderRepository.save(any(Order.class))).thenReturn(testOrder);

        // When
        orderSagaService.cancelOrder(orderId, userId, "Changed my mind");

        // Then
        verify(orderRepository).save(argThat(order ->
                order.getStatus() == OrderStatus.CANCELLED
        ));

        // Verify only refund request (no inventory to restore)
        verify(kafkaTemplate, never()).send(
                eq(KafkaTopics.ORDER_INVENTORY_RESTORE_REQUEST),
                anyString(),
                any()
        );
        verify(kafkaTemplate).send(
                eq(KafkaTopics.PAYMENT_REFUND_REQUEST),
                eq(orderId.toString()),
                any(PaymentRefundRequestEvent.class)
        );
    }

    @Test
    void cancelOrder_shouldThrowException_whenOrderAlreadyCancelled() {
        // Given
        testOrder.setStatus(OrderStatus.CANCELLED);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));

        // When & Then
        assertThatThrownBy(() -> orderSagaService.cancelOrder(orderId, userId, "reason"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("already in CANCELLED status");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancelOrder_shouldThrowException_whenOrderConfirmed() {
        // Given
        testOrder.setStatus(OrderStatus.CONFIRMED);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));

        // When & Then
        assertThatThrownBy(() -> orderSagaService.cancelOrder(orderId, userId, "reason"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("confirmed/shipped and cannot be cancelled");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancelOrder_shouldThrowException_whenUnauthorizedUser() {
        // Given
        Long differentUserId = 999L;
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(testOrder));

        // When & Then
        assertThatThrownBy(() -> orderSagaService.cancelOrder(orderId, differentUserId, "reason"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Unauthorized");

        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancelOrder_shouldThrowException_whenOrderNotFound() {
        // Given
        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> orderSagaService.cancelOrder(orderId, userId, "reason"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Order not found");
    }
}
