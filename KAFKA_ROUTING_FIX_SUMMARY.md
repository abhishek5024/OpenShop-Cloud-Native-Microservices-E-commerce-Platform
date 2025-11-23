# Kafka Message Routing Fix - Summary

## Problem Description

The inventory service was encountering a `MessageConversionException`:
```
Cannot convert from [OrderInventoryReserveRequestEvent] to [InventoryRestoreRequestEvent]
```

This error occurred when the `consumeInventoryRestoreRequest` method tried to process messages from the Kafka topic.

## Root Cause

Both consumer methods in `InventoryRequestConsumer` were listening to the **same Kafka topic**:

```java
// Both listening to ORDER_INVENTORY_RESERVE_REQUEST
@KafkaListener(topics = KafkaTopics.ORDER_INVENTORY_RESERVE_REQUEST, groupId = "inventory-service-group")
public void consumeInventoryReserveRequest(OrderInventoryReserveRequestEvent event) { ... }

@KafkaListener(topics = KafkaTopics.ORDER_INVENTORY_RESERVE_REQUEST, groupId = "inventory-service-group")
public void consumeInventoryRestoreRequest(InventoryRestoreRequestEvent event) { ... }
```

When `OrderSagaService.processShippingFailure()` sent an `InventoryRestoreRequestEvent` to the same topic, the `consumeInventoryRestoreRequest` method tried to deserialize an `OrderInventoryReserveRequestEvent` as an `InventoryRestoreRequestEvent`, causing the conversion error.

## Solution Implemented

### 1. Added New Kafka Topic for Inventory Restore

Modified `common-events/src/main/java/com/openshop/events/constants/KafkaTopics.java`:
```java
public static final String ORDER_INVENTORY_RESERVE_REQUEST = "order.inventory.reserve.request";
public static final String INVENTORY_ORDER_RESERVE_RESPONSE = "inventory.order.reserve.response";
public static final String ORDER_INVENTORY_RESTORE_REQUEST = "order.inventory.restore.request";  // NEW
```

### 2. Updated OrderSagaService

Modified `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaService.java`:
```java
// Changed from ORDER_INVENTORY_RESERVE_REQUEST to ORDER_INVENTORY_RESTORE_REQUEST
kafkaTemplate.send(KafkaTopics.ORDER_INVENTORY_RESTORE_REQUEST, String.valueOf(orderId), restoreRequest);
```

### 3. Updated InventoryRequestConsumer

Modified `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryRequestConsumer.java`:
```java
// Now listening to the correct dedicated topic
@KafkaListener(topics = KafkaTopics.ORDER_INVENTORY_RESTORE_REQUEST, groupId = "inventory-service-group")
public void consumeInventoryRestoreRequest(InventoryRestoreRequestEvent event) { ... }
```

### 4. Rebuilt All Affected Services

Successfully rebuilt:
- ✅ common-events (contains the new topic constant)
- ✅ orderservice (sends to the new topic)
- ✅ inventoryservice (listens to the new topic)

## Message Flow After Fix

### Normal Flow (Reserve)
1. Order Service → `order.inventory.reserve.request` → Inventory Service
2. Inventory Service → `inventory.order.reserve.response` → Order Service

### Compensation Flow (Restore)
1. Order Service → `order.inventory.restore.request` → Inventory Service
2. Inventory Service processes restore (no response needed)

## Benefits

1. **Clear Separation**: Reserve and restore operations use different topics
2. **Type Safety**: Each consumer handles only the correct event type
3. **Maintainability**: Easier to understand message flow
4. **Reliability**: No more message conversion errors

## Next Steps

1. **Restart all services** to apply the changes:
   - Order Service
   - Inventory Service
   
2. **Test the compensation flow**:
   - Trigger a shipping failure scenario
   - Verify inventory restore request is sent to the new topic
   - Confirm inventory is restored correctly

3. **Monitor logs** for successful message routing

## Files Modified

1. `common-events/src/main/java/com/openshop/events/constants/KafkaTopics.java` - Added new topic constant
2. `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaService.java` - Updated to use new topic
3. `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryRequestConsumer.java` - Updated listener annotation

## Related Documentation

See `ORDER_STATUS_FIX_SUMMARY.md` for the order status constraint fix that was also applied.
