# Payment Failure Compensation Fix

## Issue Description
When testing payment failure scenarios, the compensation saga was failing with a `NullPointerException`:
```
java.lang.NullPointerException: Cannot invoke "com.openshop.orderservice.model.SagaExecution.getCompletedSteps()" because "saga" is null
```

The error occurred in `InventoryCompensationProcessor.updateSagaStep()` at line 135.

## Root Cause Analysis

### The Problem
When the payment service triggers external compensation after a payment failure, it calls the order service's `/api/orders/compensate/{orderId}` endpoint. This endpoint:

1. Creates or retrieves a `SagaExecution` record
2. Sends the order to the Camel route `direct:triggerCompensation`
3. The Camel route invokes `InventoryCompensationProcessor`

However, the `SagaExecution` object was not being passed to the Camel exchange, so when `InventoryCompensationProcessor` tried to access it via `exchange.getProperty("sagaExecution", SagaExecution.class)`, it returned `null`.

The processor then tried to call `saga.getCompletedSteps()` without checking if `saga` was null, causing the `NullPointerException`.

## Solution Implemented

### 1. Made Saga Handling Null-Safe in InventoryCompensationProcessor
**File:** `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryCompensationProcessor.java`

Modified the `updateSagaStep()` method to handle null saga objects gracefully:

```java
private void updateSagaStep(SagaExecution saga, String stepName, String details) {
    // Only update saga if it exists (may be null for external compensation)
    if (saga != null) {
        SagaStep step = new SagaStep();
        step.setStepName(stepName);
        step.setStatus("COMPLETED");
        step.setTimestamp(LocalDateTime.now());
        step.setDetails(details);
        saga.getCompletedSteps().add(step);
        saga.setCurrentStep(stepName);
        sagaExecutionRepository.save(saga);
    } else {
        log.debug("Saga is null, skipping saga step update for: {}", stepName);
    }
}
```

**Rationale:** This ensures the processor can still perform its core function (restoring inventory) even if saga tracking is unavailable.

### 2. Pass Saga in Headers from OrderController
**File:** `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`

Modified the compensation endpoint to pass the saga execution in headers:

```java
// Prepare headers for Camel compensation route
Map<String, Object> headers = new HashMap<>();
headers.put("orderId", orderId);
headers.put("userId", order.getUserId());
headers.put("trigger", trigger);
headers.put("sagaExecution", saga); // Pass saga in headers

// Send to Camel external compensation route
camelProducerTemplate.sendBodyAndHeaders(
    "direct:triggerCompensation",
    order,
    headers
);
```

**Note:** Camel's `ProducerTemplate` doesn't have a direct method to set exchange properties, so we pass it in headers and convert it to a property in the route.

### 3. Transfer Saga from Header to Exchange Property in Camel Route
**File:** `orderservice/src/main/java/com/openshop/orderservice/camel/OrderSagaRoute.java`

Added a processor in the external compensation route to transfer the saga from header to exchange property:

```java
from("direct:triggerCompensation")
    .routeId("saga-external-compensation-trigger")
    .log("External compensation triggered for orderId: ${header.orderId}")
    // Transfer saga from header to exchange property for processor access
    .process(exchange -> {
        Object saga = exchange.getIn().getHeader("sagaExecution");
        if (saga != null) {
            exchange.setProperty("sagaExecution", saga);
        }
    })
    .bean(inventoryCompensationProcessor)
    .log("External compensation completed for orderId: ${header.orderId}");
```

**Rationale:** Processors access exchange properties, not headers, so we need to convert the header to a property.

## Files Modified

1. `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryCompensationProcessor.java`
   - Made `updateSagaStep()` method null-safe

2. `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`
   - Pass saga execution in headers when triggering compensation

3. `orderservice/src/main/java/com/openshop/orderservice/camel/OrderSagaRoute.java`
   - Added processor to transfer saga from header to exchange property

## Testing

To test the fix:

1. Rebuild the order service:
   ```bash
   cd orderservice && mvn clean install -DskipTests
   ```

2. Restart the order service

3. Trigger a payment failure scenario:
   - Place an order
   - Manually fail the payment via the payment service endpoint
   - Verify that:
     - The compensation is triggered successfully
     - Inventory is restored properly
     - No `NullPointerException` occurs
     - Saga execution is tracked (if saga object is available)

## Expected Behavior

After this fix:

1. **With Saga Context:** When saga execution exists, it will be tracked and updated throughout the compensation process
2. **Without Saga Context:** Even if saga is null, the compensation will proceed and inventory will be restored successfully
3. **No Crashes:** The `NullPointerException` will no longer occur
4. **Proper Logging:** Appropriate log messages indicate when saga tracking is skipped

## Additional Notes

This fix makes the compensation process more resilient by:
- Ensuring core functionality (inventory restoration) works even without saga tracking
- Properly passing saga context when available for better observability
- Following defensive programming practices with null checks
- Maintaining backward compatibility with existing saga-based compensation flows

The fix is backward compatible and doesn't affect normal saga flows during order placement.
