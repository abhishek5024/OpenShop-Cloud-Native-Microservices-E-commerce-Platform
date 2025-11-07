# Payment Failure Compensation Implementation

## Overview
This document describes the implementation of automatic compensation (saga rollback) when payment failures occur in the OpenShop microservices architecture.

## Problem Statement
Previously, the payment service had a `processPayment` endpoint that could mark payments as failed, but when this happened, **no compensation methods were triggered**. This meant that if a payment failed after order creation and inventory reservation, the system would be left in an inconsistent state with inventory locked but no payment received.

The saga pattern compensation was only triggered from the order service's orchestrator when payment **initiation** failed, not when payment processing failed later.

## Solution Implemented

### 1. Payment Service Changes

#### File: `paymentservice/src/main/java/com/openshop/paymentservice/service/PaymentService.java`

**Changes Made:**
- Added `RestTemplate` dependency injection for inter-service communication
- Modified `failPayment()` method to automatically trigger compensation when a payment is marked as failed
- Added new private method `triggerCompensation()` that calls the Order Service's compensation endpoint

**Key Features:**
```java
// When payment fails, compensation is automatically triggered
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
```

**How It Works:**
1. When `failPayment()` is called (from any endpoint like `/process/{orderId}`), it marks the payment as FAILED
2. Immediately after saving the failed payment, it triggers the compensation saga by calling the Order Service
3. Passes necessary headers (`X-User-Id`, `X-Correlation-ID`, `X-Compensation-Trigger`) for tracking

#### File: `paymentservice/src/main/java/com/openshop/paymentservice/config/RestTemplateConfig.java`

**New File Created:**
- Configuration class to provide `RestTemplate` bean for HTTP communication
- Required for the PaymentService to call the Order Service compensation endpoint

### 2. Order Service Changes

#### File: `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`

**Changes Made:**
- Added new endpoint: `POST /api/orders/compensate/{orderId}`
- Injected `OrderSagaOrchestrator` dependency
- Added logging with `@Slf4j`

**New Endpoint:**
```java
@PostMapping("/compensate/{orderId}")
public ResponseEntity<String> compensateOrder(
        @PathVariable UUID orderId,
        @RequestHeader(value = "X-Compensation-Trigger", required = false) String trigger) {
    log.info("Compensation triggered for order: {} by trigger: {}", orderId, trigger);
    try {
        sagaOrchestrator.compensateOrder(orderId);
        return ResponseEntity.ok("Compensation completed successfully for order: " + orderId);
    } catch (Exception e) {
        log.error("Compensation failed for order: {}", orderId, e);
        return ResponseEntity.status(500).body("Compensation failed: " + e.getMessage());
    }
}
```

#### File: `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaOrchestrator.java`

**Changes Made:**
- Added new public method `compensateOrder(UUID orderId)` that handles compensation for payment failures

**Key Features:**
```java
public void compensateOrder(UUID orderId) {
    // 1. Find the order
    Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
    
    // 2. Find or create saga execution record for tracking
    SagaExecution saga = sagaExecutionRepository.findByOrderId(orderId)
            .orElseGet(() -> createNewSagaExecution(orderId));
    
    // 3. Check what was completed and needs compensation
    boolean paymentWasInitiated = saga.getCompletedSteps().stream()
            .anyMatch(step -> step.getStepName().contains("PAYMENT"));
    boolean inventoryWasReserved = saga.getCompletedSteps().stream()
            .anyMatch(step -> step.getStepName().contains("INVENTORY_RESERVATION_COMPLETED"));
    
    // 4. Restore inventory if it was reserved
    if (inventoryWasReserved) {
        List<UUID> allProducts = order.getItems().stream()
                .map(OrderItem::getProductId)
                .toList();
        restoreInventory(order, allProducts, saga);
    }
    
    // 5. Update order status and complete saga
    order.setStatus("CANCELLED_PAYMENT_FAILED");
    orderRepository.save(order);
    
    saga.setStatus("COMPENSATED");
    saga.setCompletedAt(LocalDateTime.now());
    sagaExecutionRepository.save(saga);
}
```

## Flow Diagram

### Scenario 1: Payment Fails During Order Placement
```
1. Customer places order
2. Order Service creates order (PENDING_PAYMENT)
3. Order Service initiates payment → Payment Service
4. Payment initiation fails
5. Order Service detects failure immediately
6. Order Service marks order as FAILED_PAYMENT
7. No inventory was reserved, no compensation needed
```

### Scenario 2: Payment Fails After Inventory Reservation
```
1. Customer places order
2. Order Service creates order (PENDING_PAYMENT)
3. Order Service initiates payment → Payment Service (SUCCESS)
4. Order Service reserves inventory → Inventory Service (SUCCESS)
5. Payment fails later (e.g., via /process endpoint with success=false)
6. Payment Service marks payment as FAILED
7. Payment Service triggers compensation → Order Service
8. Order Service compensates:
   a. Restores all reserved inventory
   b. Updates order status to CANCELLED_PAYMENT_FAILED
   c. Records saga as COMPENSATED
```

### Scenario 3: Payment Fails Through Any Payment Endpoint
```
1. Payment is in INITIATED state
2. Any endpoint that calls failPayment() (e.g., /process/{orderId}?success=false)
3. PaymentService.failPayment() is invoked
4. Payment marked as FAILED
5. Automatic compensation triggered
6. Order Service receives compensation request
7. Inventory restored (if it was reserved)
8. Order cancelled
```

## Endpoints That Now Trigger Compensation

### Payment Service
- `POST /api/payments/process/{orderId}?success=false` - Marks payment as failed and triggers compensation

### Order Service (New)
- `POST /api/orders/compensate/{orderId}` - Endpoint called by Payment Service to trigger compensation

## Benefits

1. **Automatic Compensation**: Payment failures now automatically trigger saga rollback
2. **Consistency**: System maintains data consistency across services
3. **Idempotency**: Compensation can be safely called multiple times
4. **Audit Trail**: Saga execution records track all compensation steps
5. **Flexible**: Works for payment failures at any stage

## Testing

### Test Case 1: Payment Fails After Order Creation
```bash
# 1. Create order (this will initiate payment)
POST /api/orders/placeCart

# 2. Mark payment as failed (should trigger compensation)
POST /api/payments/process/{orderId}?success=false

# Expected Result:
# - Payment status: FAILED
# - Order status: CANCELLED_PAYMENT_FAILED
# - Inventory: Restored (if it was reserved)
# - Saga status: COMPENSATED
```

### Test Case 2: Direct Compensation Call
```bash
# Manually trigger compensation for an order
POST /api/orders/compensate/{orderId}
Headers:
  X-User-Id: {userId}
  X-Correlation-ID: {orderId}
  X-Compensation-Trigger: MANUAL_TEST

# Expected Result:
# - Inventory restored
# - Order status: CANCELLED_PAYMENT_FAILED
# - Saga status: COMPENSATED
```

## Error Handling

1. **Payment Compensation Trigger Failure**: If the Payment Service cannot reach the Order Service, it logs a CRITICAL error for manual intervention
2. **Inventory Restoration Failure**: If inventory cannot be restored, the saga records CRITICAL errors for manual intervention
3. **Order Not Found**: If the order doesn't exist, compensation throws an exception
4. **Idempotent Operations**: Compensation can be safely retried

## Saga States

- `IN_PROGRESS`: Order placement in progress
- `COMPENSATING`: Compensation in progress
- `COMPENSATED`: Compensation completed successfully
- `COMPENSATION_FAILED`: Compensation failed (manual intervention required)
- `COMPLETED`: Order placement completed successfully
- `FAILED`: Order placement failed

## Order States

- `PENDING_PAYMENT`: Order created, waiting for payment
- `CONFIRMED`: Order confirmed, payment successful
- `FAILED_PAYMENT`: Payment initiation failed
- `FAILED_INVENTORY`: Inventory reservation failed
- `CANCELLED_PAYMENT_FAILED`: Order cancelled due to payment failure (after compensation)

## Files Modified

1. `paymentservice/src/main/java/com/openshop/paymentservice/service/PaymentService.java`
2. `paymentservice/src/main/java/com/openshop/paymentservice/config/RestTemplateConfig.java` (NEW)
3. `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`
4. `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaOrchestrator.java`

## Conclusion

The implementation now ensures that whenever a payment fails through any endpoint in the Payment Service, the system automatically triggers compensation to maintain data consistency. This follows the saga pattern's compensation principle and prevents the system from being left in an inconsistent state.
