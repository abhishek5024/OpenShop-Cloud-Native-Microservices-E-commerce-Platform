# Inventory Service Logging Implementation Summary

## Overview
Added comprehensive logging to the Inventory Service to track inventory operations, stock management, authorization checks, and system behavior for better monitoring and debugging.

## Logging Framework
- **Framework**: SLF4J with Logback (via Spring Boot starter)
- **Annotation**: `@Slf4j` from Lombok for automatic logger injection
- **Log Levels Used**: INFO, WARN, ERROR, DEBUG

## Components Updated

### 1. InventoryController
**File**: `inventoryservice/src/main/java/com/openshop/inventoryservice/controller/InventoryController.java`

**Logging Added**:
- **createInventory()**: 
  - INFO: Inventory creation request with productId, quantity, role, and service name
  - WARN: Unauthorized inventory creation attempts
  - INFO: Successful inventory creation with inventoryId
  
- **getInventory()**: 
  - DEBUG: Inventory retrieval requests
  - DEBUG: Inventory found/not found status with quantity details
  
- **increaseStock()**: 
  - INFO: Stock increase request with productId, quantity, userId, role, and service
  - WARN: Unauthorized stock increase attempts
  - INFO: Successful stock increase with new quantity
  
- **reduceStock()**: 
  - INFO: Stock reduction request with productId, quantity, and service name
  - WARN: Unauthorized stock reduction attempts
  - INFO: Successful stock reduction with new quantity
  - ERROR: Stock reduction failures with error details

### 2. InventoryService
**File**: `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryService.java`

**Logging Added**:
- **getByProductId()**: 
  - DEBUG: Inventory retrieval attempts
  
- **createInventory()**: 
  - INFO: Inventory creation with productId, quantity, and validation status
  - WARN: Product validation failures
  - INFO: Successful inventory creation with inventoryId and quantity
  
- **addStock()**: 
  - INFO: Stock addition request with productId, quantity, userId, and role
  - WARN: Product not found errors
  - WARN: Unauthorized stock modification attempts (seller verification)
  - INFO: New inventory record creation for products
  - INFO: Successful stock addition with previous, added, and new quantities
  
- **reduceStock()**: 
  - INFO: Stock reduction request with productId and quantity
  - ERROR: Product not found in inventory
  - WARN: Insufficient stock warnings with available vs requested quantities
  - INFO: Successful stock reduction with previous, reduced, and new quantities

### 3. GlobalExceptionHandler
**File**: `inventoryservice/src/main/java/com/openshop/inventoryservice/exception/GlobalExceptionHandler.java`

**Logging Added**:
- **handleUnauthorized()**: 
  - WARN: Unauthorized access attempts with exception message
  
- **handleBadRequest()**: 
  - WARN: Invalid requests with exception message
  
- **handleRuntimeException()**: 
  - ERROR: Runtime exceptions with full stack trace

### 4. ProductClient (Already Had Logging)
**File**: `inventoryservice/src/main/java/com/openshop/inventoryservice/client/ProductClient.java`

**Existing Logging** (no changes needed):
- INFO: Product existence checks and detail fetching
- ERROR: Communication failures with product service

## Logging Best Practices Implemented

1. **Structured Logging**: Consistent format with contextual information (productId, userId, quantity, role, service)
2. **Appropriate Log Levels**:
   - INFO: Normal operations and state changes
   - WARN: Unusual conditions, authorization failures, validation issues
   - ERROR: Failures that prevent operation completion
   - DEBUG: Detailed information for troubleshooting
3. **Security**: Authorization failures logged at WARN level for security monitoring
4. **Inventory Tracking**: Previous and new quantities logged for audit trail
5. **Service Integration**: Service names and roles logged for inter-service call tracking
6. **Exception Handling**: Full stack traces for ERROR level logs

## Key Operations Logged

### Inventory Management
- Inventory creation with validation
- Stock retrieval and availability checks
- Stock increase operations
- Stock reduction operations
- New inventory record creation

### Authorization & Security
- Role-based access control (SELLER, internal services)
- Seller ownership verification
- Unauthorized access attempts
- Service-to-service authentication

### Service Interactions
- Product service calls for validation
- Product existence checks
- Product detail retrieval including seller ID

### Error Conditions
- Product validation failures
- Insufficient stock scenarios
- Unauthorized modification attempts
- Product not found errors
- Service communication failures

## Benefits

1. **Audit Trail**: Complete record of all stock movements with quantities
2. **Security Monitoring**: Track unauthorized access and modification attempts
3. **Debugging**: Detailed logs help identify inventory discrepancies
4. **Compliance**: Stock level changes tracked with before/after states
5. **Performance Analysis**: Identify bottlenecks in inventory operations
6. **Seller Management**: Track which sellers are modifying which products

## Log Examples

### Successful Stock Increase
```
INFO - Increase stock request - productId: abc-123, quantity: 50, userId: 5, role: SELLER, service: null
INFO - Adding stock - productId: abc-123, quantity: 50, userId: 5, role: SELLER
INFO - Stock added successfully - productId: abc-123, previousQuantity: 100, addedQuantity: 50, newQuantity: 150
INFO - Stock increased successfully - productId: abc-123, newQuantity: 150
```

### Stock Reduction (Order Processing)
```
INFO - Reduce stock request - productId: abc-123, quantity: 3, service: order-service
INFO - Reducing stock - productId: abc-123, quantity: 3
INFO - Stock reduced successfully - productId: abc-123, previousQuantity: 150, reducedQuantity: 3, newQuantity: 147
INFO - Stock reduced successfully - productId: abc-123, newQuantity: 147
```

### Authorization Failure
```
INFO - Increase stock request - productId: abc-123, quantity: 10, userId: 7, role: SELLER, service: null
INFO - Adding stock - productId: abc-123, quantity: 10, userId: 7, role: SELLER
WARN - Unauthorized stock addition attempt - userId: 7 does not own productId: abc-123
WARN - Unauthorized access attempt: Unauthorized: You can only modify inventory for your own products
```

### Insufficient Stock
```
INFO - Reduce stock request - productId: abc-123, quantity: 200, service: order-service
INFO - Reducing stock - productId: abc-123, quantity: 200
WARN - Insufficient stock - productId: abc-123, available: 147, requested: 200
ERROR - Failed to reduce stock - productId: abc-123, quantity: 200 - Error: Insufficient stock
```

### Inventory Creation
```
INFO - Create inventory request - productId: def-456, quantity: 100, role: SELLER, service: null
INFO - Creating inventory - productId: def-456, quantity: 100, skipValidation: false
INFO - Inventory created successfully - productId: def-456, inventoryId: 25, quantity: 100
INFO - Inventory created successfully - productId: def-456, inventoryId: 25
```

## Configuration

The logging configuration is inherited from Spring Boot defaults:
- Console output enabled
- Log level: INFO (can be configured in `application.properties`)
- Pattern includes timestamp, level, thread, logger name, and message

To adjust log levels, add to `application.properties`:
```properties
logging.level.com.openshop.inventoryservice=INFO
logging.level.com.openshop.inventoryservice.service=DEBUG
logging.level.com.openshop.inventoryservice.client=INFO
```

## Special Considerations

### Circular Dependency Handling
The service logs when product validation is skipped (when called from product-service) to avoid circular dependencies:
```
INFO - Creating inventory - productId: abc-123, quantity: 100, skipValidation: true
```

### Seller Authorization
The service specifically logs seller ownership verification to ensure inventory security:
```
WARN - Unauthorized stock addition attempt - userId: 7 does not own productId: abc-123
```

### Stock Level Tracking
All stock changes include previous, change amount, and new quantity for complete audit trail:
```
INFO - Stock added successfully - productId: abc-123, previousQuantity: 100, addedQuantity: 50, newQuantity: 150
```

## Implementation Date
November 11, 2025
