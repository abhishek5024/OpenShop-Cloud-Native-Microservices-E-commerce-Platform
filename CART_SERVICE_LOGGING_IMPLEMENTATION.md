# Cart Service Logging Implementation Summary

## Overview
Added comprehensive logging to the Cart Service to track operations, errors, and system behavior for better monitoring and debugging.

## Logging Framework
- **Framework**: SLF4J with Logback (via Spring Boot starter)
- **Annotation**: `@Slf4j` from Lombok for automatic logger injection
- **Log Levels Used**: INFO, WARN, ERROR, DEBUG

## Components Updated

### 1. CartController
**File**: `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`

**Logging Added**:
- **getCart()**: 
  - INFO: Cart fetch request with userId
  - DEBUG: Cart retrieval details including item count
  
- **addItem()**: 
  - INFO: Item addition request with userId, productId, and quantity
  - INFO: Successful item addition confirmation
  
- **removeItem()**: 
  - INFO: Item removal request with userId and itemId
  - INFO: Successful item removal confirmation
  
- **clearCart()**: 
  - INFO: Cart clear request with userId
  - INFO: Successful cart clear confirmation
  
- **checkout()**: 
  - INFO: Checkout initiation with userId
  - WARN: Empty cart checkout attempts
  - INFO: Order placement with item count
  - INFO: Successful order placement
  - ERROR: Order placement failures with full exception stack trace

### 2. CartService
**File**: `cartservice/src/main/java/com/openshop/cartservice/service/CartService.java`

**Logging Added**:
- **getCartByUserId()**: 
  - DEBUG: Cart retrieval attempts
  - INFO: New cart creation for first-time users
  
- **addItem()**: 
  - INFO: Item addition with userId, productId, and quantity
  - WARN: Product validation failures (inactive/unavailable products)
  - DEBUG: Product validation success with price
  - INFO: Successful item addition with cartId
  - ERROR: Exceptions during item addition with full stack trace
  
- **removeItem()**: 
  - INFO: Item removal request
  - WARN: Unauthorized removal attempts (items not in user's cart)
  - INFO: Successful item removal
  
- **clearCart()**: 
  - INFO: Cart clear request
  - INFO: Successful cart clear with count of items removed

### 3. GlobalExceptionHandler
**File**: `cartservice/src/main/java/com/openshop/cartservice/exception/GlobalExceptionHandler.java`

**Logging Added**:
- **handleUnauthorized()**: 
  - WARN: Unauthorized access attempts with exception message
  
- **handleBadRequest()**: 
  - WARN: Invalid requests with exception message
  
- **handleRuntimeException()**: 
  - ERROR: Runtime exceptions with full stack trace

## Logging Best Practices Implemented

1. **Structured Logging**: Consistent format with contextual information (userId, productId, itemId)
2. **Appropriate Log Levels**:
   - INFO: Normal operations and state changes
   - WARN: Unusual conditions that don't prevent operation
   - ERROR: Failures that prevent operation completion
   - DEBUG: Detailed information for troubleshooting
3. **Security**: No sensitive data (passwords, tokens) logged
4. **Performance**: DEBUG logs for detailed tracking without impacting production performance
5. **Correlation**: UserId included in most logs for request tracing
6. **Exception Handling**: Full stack traces for ERROR level logs

## Key Operations Logged

### User Actions
- Cart retrieval and creation
- Adding items to cart
- Removing items from cart
- Clearing cart
- Checkout process

### Service Interactions
- Product service calls for validation
- Order service calls for checkout

### Error Conditions
- Product validation failures
- Unauthorized access attempts
- Empty cart checkouts
- Service communication failures

## Benefits

1. **Debugging**: Detailed logs help identify issues quickly
2. **Monitoring**: Track user behavior and system health
3. **Audit Trail**: Complete record of cart operations
4. **Performance Analysis**: Identify bottlenecks in cart operations
5. **Security**: Track unauthorized access attempts

## Log Examples

### Successful Cart Operation
```
INFO - Adding item to cart - userId: 123, productId: abc-123, quantity: 2
DEBUG - Product validated - productId: abc-123, price: 29.99
INFO - Item successfully added to cart - userId: 123, cartId: 456
```

### Failed Operation
```
INFO - Checkout initiated for userId: 123
WARN - Checkout failed for userId: 123 - Cart is empty
```

### Error Scenario
```
INFO - Adding item to cart - userId: 123, productId: abc-123, quantity: 2
ERROR - Error adding item to cart - userId: 123, productId: abc-123 - Error: Product service unavailable
[Full stack trace follows]
```

## Configuration

The logging configuration is inherited from Spring Boot defaults:
- Console output enabled
- Log level: INFO (can be configured in `application.properties`)
- Pattern includes timestamp, level, thread, logger name, and message

To adjust log levels, add to `application.properties`:
```properties
logging.level.com.openshop.cartservice=INFO
logging.level.com.openshop.cartservice.service=DEBUG
```

## Implementation Date
November 11, 2025
