package com.openshop.inventoryservice.service;

import com.openshop.events.constants.KafkaTopics;
import com.openshop.events.inventory.InventoryReserveResponseEvent;
import com.openshop.events.inventory.InventoryRestoreRequestEvent;
import com.openshop.events.order.OrderInventoryReserveRequestEvent;
import com.openshop.inventoryservice.model.InventoryReservation;
import com.openshop.inventoryservice.repository.InventoryReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryRequestConsumerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @InjectMocks
    private InventoryRequestConsumer inventoryRequestConsumer;

    private UUID orderId;
    private Long userId;
    private String correlationId;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        userId = 1L;
        correlationId = orderId.toString();
    }

    // ==================== SUCCESSFUL RESERVATION TESTS ====================

    @Test
    void consumeInventoryReserveRequest_shouldSuccessfullyReserveAllItems() {
        // Given
        OrderInventoryReserveRequestEvent event = createReserveRequestEvent(2);
        when(reservationRepository.findByCorrelationId(correlationId)).thenReturn(Optional.empty());
        when(inventoryService.reduceInventory(any(UUID.class), anyInt())).thenReturn(true);

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(event);

        // Then
        verify(inventoryService, times(2)).reduceInventory(any(UUID.class), anyInt());
        
        ArgumentCaptor<InventoryReservation> reservationCaptor = 
                ArgumentCaptor.forClass(InventoryReservation.class);
        verify(reservationRepository).save(reservationCaptor.capture());
        
        InventoryReservation savedReservation = reservationCaptor.getValue();
        assertThat(savedReservation.getOrderId()).isEqualTo(orderId);
        assertThat(savedReservation.getCorrelationId()).isEqualTo(correlationId);
        assertThat(savedReservation.getStatus()).isEqualTo("RESERVED");

        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(response.getFailureReason()).isNull();
        assertThat(response.getReservedItems()).hasSize(2);
        assertThat(response.getReservedItems()).allMatch(InventoryReserveResponseEvent.ReservedItem::isReserved);
    }

    // ==================== IDEMPOTENCY TESTS ====================

    @Test
    void consumeInventoryReserveRequest_shouldReturnCachedResponse_whenDuplicateRequest() {
        // Given
        OrderInventoryReserveRequestEvent event = createReserveRequestEvent(2);
        InventoryReservation existingReservation = InventoryReservation.builder()
                .id(1L)
                .orderId(orderId)
                .correlationId(correlationId)
                .status("RESERVED")
                .details("Already processed")
                .build();
        
        when(reservationRepository.findByCorrelationId(correlationId))
                .thenReturn(Optional.of(existingReservation));

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(event);

        // Then
        verify(inventoryService, never()).reduceInventory(any(UUID.class), anyInt());
        verify(reservationRepository, never()).save(any());
        
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("RESERVED");
        assertThat(response.getOrderId()).isEqualTo(orderId);
    }

    @Test
    void consumeInventoryReserveRequest_shouldReturnFailedCachedResponse_whenDuplicateFailedRequest() {
        // Given
        OrderInventoryReserveRequestEvent event = createReserveRequestEvent(2);
        InventoryReservation existingReservation = InventoryReservation.builder()
                .id(1L)
                .orderId(orderId)
                .correlationId(correlationId)
                .status("FAILED")
                .details("Previously failed")
                .build();
        
        when(reservationRepository.findByCorrelationId(correlationId))
                .thenReturn(Optional.of(existingReservation));

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(event);

        // Then
        verify(inventoryService, never()).reduceInventory(any(UUID.class), anyInt());
        
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).contains("Previously failed");
    }

    // ==================== PARTIAL FAILURE AND ROLLBACK TESTS ====================

    @Test
    void consumeInventoryReserveRequest_shouldRollbackPreviousReservations_whenOneItemFails() {
        // Given
        OrderInventoryReserveRequestEvent event = createReserveRequestEvent(3);
        when(reservationRepository.findByCorrelationId(correlationId)).thenReturn(Optional.empty());
        
        UUID productId1 = UUID.randomUUID();
        UUID productId2 = UUID.randomUUID();
        UUID productId3 = UUID.randomUUID();
        
        OrderInventoryReserveRequestEvent customEvent = OrderInventoryReserveRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .items(Arrays.asList(
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId1).quantity(2).build(),
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId2).quantity(1).build(),
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId3).quantity(3).build()
                ))
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        // First two items succeed, third fails
        when(inventoryService.reduceInventory(productId1, 2)).thenReturn(true);
        when(inventoryService.reduceInventory(productId2, 1)).thenReturn(true);
        when(inventoryService.reduceInventory(productId3, 3)).thenReturn(false);

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(customEvent);

        // Then
        // Verify reduction attempts
        verify(inventoryService).reduceInventory(productId1, 2);
        verify(inventoryService).reduceInventory(productId2, 1);
        verify(inventoryService).reduceInventory(productId3, 3);
        
        // Verify rollback of successful reservations
        verify(inventoryService).increaseInventory(productId1.toString(), 2);
        verify(inventoryService).increaseInventory(productId2.toString(), 1);
        
        // Verify failed status saved
        ArgumentCaptor<InventoryReservation> reservationCaptor = 
                ArgumentCaptor.forClass(InventoryReservation.class);
        verify(reservationRepository).save(reservationCaptor.capture());
        assertThat(reservationCaptor.getValue().getStatus()).isEqualTo("FAILED");

        // Verify failure response
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).contains("Insufficient inventory for product: " + productId3);
    }

    @Test
    void consumeInventoryReserveRequest_shouldRollbackOnException_duringReservation() {
        // Given
        UUID productId1 = UUID.randomUUID();
        UUID productId2 = UUID.randomUUID();
        
        OrderInventoryReserveRequestEvent customEvent = OrderInventoryReserveRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .items(Arrays.asList(
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId1).quantity(2).build(),
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId2).quantity(1).build()
                ))
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(reservationRepository.findByCorrelationId(correlationId)).thenReturn(Optional.empty());
        
        // First item succeeds, second throws exception
        when(inventoryService.reduceInventory(productId1, 2)).thenReturn(true);
        when(inventoryService.reduceInventory(productId2, 1))
                .thenThrow(new RuntimeException("Database error"));

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(customEvent);

        // Then
        // Verify rollback of first item
        verify(inventoryService).increaseInventory(productId1.toString(), 2);
        
        // Verify failed response published
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).contains("Error reserving inventory");
    }

    @Test
    void consumeInventoryReserveRequest_shouldHandleRollbackFailure_gracefully() {
        // Given
        UUID productId1 = UUID.randomUUID();
        UUID productId2 = UUID.randomUUID();
        
        OrderInventoryReserveRequestEvent customEvent = OrderInventoryReserveRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .items(Arrays.asList(
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId1).quantity(2).build(),
                        OrderInventoryReserveRequestEvent.InventoryItem.builder()
                                .productId(productId2).quantity(1).build()
                ))
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
        
        when(reservationRepository.findByCorrelationId(correlationId)).thenReturn(Optional.empty());
        
        // First succeeds, second fails
        when(inventoryService.reduceInventory(productId1, 2)).thenReturn(true);
        when(inventoryService.reduceInventory(productId2, 1)).thenReturn(false);
        
        // Rollback fails
        doThrow(new RuntimeException("Rollback failed"))
                .when(inventoryService).increaseInventory(productId1.toString(), 2);

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(customEvent);

        // Then - Should still publish failure response despite rollback failure
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
    }

    // ==================== GLOBAL EXCEPTION HANDLING TESTS ====================

    @Test
    void consumeInventoryReserveRequest_shouldPublishFailureResponse_whenUnexpectedException() {
        // Given
        OrderInventoryReserveRequestEvent event = createReserveRequestEvent(1);
        when(reservationRepository.findByCorrelationId(correlationId))
                .thenThrow(new RuntimeException("Database connection lost"));

        // When
        inventoryRequestConsumer.consumeInventoryReserveRequest(event);

        // Then
        ArgumentCaptor<InventoryReserveResponseEvent> responseCaptor =
                ArgumentCaptor.forClass(InventoryReserveResponseEvent.class);
        verify(kafkaTemplate).send(
                eq(KafkaTopics.INVENTORY_ORDER_RESERVE_RESPONSE),
                eq(orderId.toString()),
                responseCaptor.capture()
        );

        InventoryReserveResponseEvent response = responseCaptor.getValue();
        assertThat(response.getStatus()).isEqualTo("FAILED");
        assertThat(response.getFailureReason()).contains("Inventory processing error");
    }

    // ==================== INVENTORY RESTORE TESTS ====================

    @Test
    void consumeInventoryRestoreRequest_shouldRestoreAllItems() {
        // Given
        InventoryRestoreRequestEvent event = createRestoreRequestEvent(2);
        doNothing().when(inventoryService).increaseInventory(anyString(), anyInt());

        // When
        inventoryRequestConsumer.consumeInventoryRestoreRequest(event);

        // Then
        verify(inventoryService).increaseInventory("100", 2);
        verify(inventoryService).increaseInventory("200", 1);
    }

    @Test
    void consumeInventoryRestoreRequest_shouldLogError_whenRestoreFails() {
        // Given
        InventoryRestoreRequestEvent event = createRestoreRequestEvent(1);
        doThrow(new RuntimeException("Restore failed"))
                .when(inventoryService).increaseInventory(anyString(), anyInt());

        // When
        inventoryRequestConsumer.consumeInventoryRestoreRequest(event);

        // Then - Should not throw exception, just log error
        verify(inventoryService).increaseInventory("100", 2);
    }

    @Test
    void consumeInventoryRestoreRequest_shouldContinueRestoringOtherItems_whenOneFails() {
        // Given
        InventoryRestoreRequestEvent event = createRestoreRequestEvent(3);
        doNothing().when(inventoryService).increaseInventory("100", 2);
        doThrow(new RuntimeException("Item 2 restore failed"))
                .when(inventoryService).increaseInventory("200", 1);
        doNothing().when(inventoryService).increaseInventory("300", 3);

        // When
        inventoryRequestConsumer.consumeInventoryRestoreRequest(event);

        // Then - Should attempt all restorations
        verify(inventoryService).increaseInventory("100", 2);
        verify(inventoryService).increaseInventory("200", 1);
        verify(inventoryService).increaseInventory("300", 3);
    }

    // ==================== HELPER METHODS ====================

    private OrderInventoryReserveRequestEvent createReserveRequestEvent(int itemCount) {
        List<OrderInventoryReserveRequestEvent.InventoryItem> items = new ArrayList<>();
        
        for (int i = 0; i < itemCount; i++) {
            items.add(OrderInventoryReserveRequestEvent.InventoryItem.builder()
                    .productId(UUID.randomUUID())
                    .quantity(i == 0 ? 2 : i == 1 ? 1 : 3)
                    .build());
        }

        return OrderInventoryReserveRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .items(items)
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    private InventoryRestoreRequestEvent createRestoreRequestEvent(int itemCount) {
        List<InventoryRestoreRequestEvent.RestoreItem> items = new ArrayList<>();
        
        for (int i = 0; i < itemCount; i++) {
            items.add(InventoryRestoreRequestEvent.RestoreItem.builder()
                    .productId(UUID.randomUUID())
                    .quantity(i == 0 ? 2 : i == 1 ? 1 : 3)
                    .build());
        }

        return InventoryRestoreRequestEvent.builder()
                .orderId(orderId)
                .userId(userId)
                .items(items)
                .reason("TEST_RESTORE")
                .correlationId(correlationId)
                .timestamp(System.currentTimeMillis())
                .build();
    }
}
