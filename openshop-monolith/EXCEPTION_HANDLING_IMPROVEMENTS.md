# Exception Handling Improvements

## Overview
This document outlines the comprehensive exception handling enhancements made to the OpenShop application to ensure robust error handling, proper logging, and meaningful error messages for clients.

## Custom Exception Classes Created

### Cart Module
1. **CartNotFoundException** - Thrown when a cart is not found
2. **InsufficientStockException** - Thrown when there is insufficient stock for a product

### Order Module
1. **OrderNotFoundException** - Thrown when an order is not found
2. **OrderPlacementException** - Thrown when order placement fails

### Inventory Module
1. **InventoryNotFoundException** - Thrown when inventory is not found

## Global Exception Handler Enhancements

### New Exception Handlers Added

#### 1. Cart-Related Exceptions
- `CartNotFoundException` - Returns 404 with error code `CART_NOT_FOUND`
- `InsufficientStockException` - Returns 409 with error code `INSUFFICIENT_STOCK`

#### 2. Order-Related Exceptions
- `OrderNotFoundException` - Returns 404 with error code `ORDER_NOT_FOUND`
- `OrderPlacementException` - Returns 500 with error code `ORDER_PLACEMENT_FAILED`

#### 3. Inventory-Related Exceptions
- `InventoryNotFoundException` - Returns 404 with error code `INVENTORY_NOT_FOUND`

#### 4. Database Exceptions
- `DataAccessException` - Returns 500 with error code `DATABASE_ERROR`
- Enhanced `DataIntegrityViolationException` handling with better logging

#### 5. Security Exceptions
- `BadCredentialsException` - Returns 401 with error code `BAD_CREDENTIALS`
- `AuthenticationException` - Returns 401 with error code `AUTHENTICATION_FAILED`
- Enhanced `AccessDeniedException` handling

#### 6. Request Validation Exceptions
- `MissingServletRequestParameterException` - Returns 400 with error code `MISSING_PARAMETER`
- `MethodArgumentTypeMismatchException` - Returns 400 with error code `TYPE_MISMATCH`

#### 7. Runtime Exceptions
- `NullPointerException` - Returns 500 with error code `NULL_POINTER`
- `IllegalStateException` - Returns 409 with error code `ILLEGAL_STATE`

## Service Layer Improvements

### OrderService
**Enhanced Exception Handling:**
- Added input validation for null/empty parameters
- Wrapped database operations in try-catch blocks with specific exception handling
- Improved transaction management with `@Transactional(rollbackFor = Exception.class)`
- Better error messages for failed operations
- Proper exception propagation (custom exceptions are re-thrown, others are wrapped)

**Key Improvements:**
- `placeCartOrder()`: Validates cart data, handles UUID parsing errors, database errors, and inventory reservation failures
- `getOrderById()`: Validates order ID, handles database access errors
- `updateOrderStatus()`: Validates inputs, handles database update errors

### UserServiceImpl
**Enhanced Exception Handling:**
- Added input validation for all methods (null checks, empty string checks)
- Specific exception handling for `DuplicateUsernameException` and `UserNotFoundException`
- Wrapped generic exceptions with meaningful error messages
- Better logging at appropriate log levels

**Key Improvements:**
- `createUser()`: Validates user data before processing, handles duplicate username errors
- `updateUser()`: Validates update data, handles duplicate username during updates
- `deleteUser()`: Validates user existence before deletion
- All finder methods: Validate input parameters and handle database errors

## Controller Layer Improvements

### CartController
**Enhanced Exception Handling:**
- `checkout()`: 
  - Validates cart is not empty (throws `IllegalArgumentException`)
  - Validates stock availability (throws `InsufficientStockException`)
  - Wraps inventory check errors properly
  - Uses `OrderPlacementException` for order failures
  - Returns proper ResponseEntity with typed responses

**Benefits:**
- Clear error messages for clients
- Proper HTTP status codes
- Detailed logging for debugging
- No generic error responses

## Best Practices Implemented

### 1. Input Validation
- All service methods validate input parameters
- Null checks for object parameters
- Empty/blank checks for string parameters
- Range validation where applicable

### 2. Exception Specificity
- Custom exceptions for business logic errors
- Specific handling for different exception types
- Re-throw custom exceptions, wrap generic ones

### 3. Logging Strategy
- `log.error()`: For unexpected errors and failures
- `log.warn()`: For expected error conditions (not found, validation failures)
- `log.info()`: For successful operations
- `log.debug()`: For detailed debugging information
- Stack traces only logged at DEBUG level to prevent information leakage

### 4. Transaction Management
- Explicit `@Transactional(rollbackFor = Exception.class)` for critical operations
- Proper transaction boundaries
- Rollback on all exceptions, not just unchecked ones

### 5. Error Response Structure
All errors return consistent structure via `ErrorResponse`:
```json
{
  "message": "Human-readable error message",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "SPECIFIC_ERROR_CODE",
  "path": "/api/endpoint",
  "timestamp": "2025-11-20T22:30:00",
  "validationErrors": {} // Optional, for validation errors
}
```

### 6. Security Considerations
- No sensitive information in error messages
- Stack traces not exposed to clients
- Proper authentication error handling
- JWT token validation errors handled gracefully

## Error Code Reference

| Error Code | HTTP Status | Description |
|------------|-------------|-------------|
| USER_NOT_FOUND | 404 | User not found |
| DUPLICATE_USERNAME | 409 | Username already exists |
| PRODUCT_NOT_FOUND | 404 | Product not found |
| CART_NOT_FOUND | 404 | Cart not found |
| INSUFFICIENT_STOCK | 409 | Insufficient stock for product |
| ORDER_NOT_FOUND | 404 | Order not found |
| ORDER_PLACEMENT_FAILED | 500 | Order placement failed |
| INVENTORY_NOT_FOUND | 404 | Inventory not found |
| ENTITY_NOT_FOUND | 404 | Generic entity not found |
| UNAUTHORIZED_ACCESS | 403 | User not authorized |
| INVALID_ARGUMENT | 400 | Invalid argument provided |
| VALIDATION_FAILED | 400 | Input validation failed |
| MALFORMED_JSON | 400 | Malformed JSON request |
| DATA_INTEGRITY_VIOLATION | 409 | Database constraint violated |
| DATABASE_ERROR | 500 | Database access error |
| ACCESS_DENIED | 403 | Access denied |
| BAD_CREDENTIALS | 401 | Invalid credentials |
| AUTHENTICATION_FAILED | 401 | Authentication failed |
| MISSING_PARAMETER | 400 | Required parameter missing |
| TYPE_MISMATCH | 400 | Parameter type mismatch |
| NULL_POINTER | 500 | Null pointer error |
| ILLEGAL_STATE | 409 | Illegal system state |
| RUNTIME_ERROR | 500 | Runtime error |
| INTERNAL_ERROR | 500 | Internal server error |

## Testing Recommendations

### Unit Tests
- Test each custom exception is thrown in appropriate scenarios
- Test exception handler methods return correct HTTP status codes
- Test validation logic in service methods

### Integration Tests
- Test API endpoints return proper error responses
- Test transaction rollback on failures
- Test cascading exception handling

### Example Test Cases
```java
@Test
void testInsufficientStock_ThrowsException() {
    // Arrange: Setup cart with quantity > available stock
    // Act & Assert: Expect InsufficientStockException
}

@Test
void testOrderPlacement_DatabaseError_ReturnsProperError() {
    // Arrange: Mock database to throw exception
    // Act: Call checkout endpoint
    // Assert: Returns 500 with ORDER_PLACEMENT_FAILED
}
```

## Monitoring and Alerting

### Recommended Metrics
- Count of each exception type
- Response time for error scenarios
- Rate of 5xx errors (should be low)
- Rate of 4xx errors (monitor for abuse)

### Log Aggregation
- Centralize error logs for analysis
- Set up alerts for critical errors (500 series)
- Monitor patterns in error occurrences

## Future Improvements

1. **Circuit Breaker Pattern**: Implement for external service calls
2. **Retry Logic**: Add retry mechanisms for transient failures
3. **Rate Limiting**: Add rate limiting with proper error responses
4. **Async Error Handling**: Implement for asynchronous operations
5. **Custom Error Pages**: Add user-friendly error pages for web interface
6. **Error Analytics**: Track error patterns for continuous improvement

## Summary

The exception handling improvements provide:
- ✅ Comprehensive error coverage
- ✅ Meaningful error messages
- ✅ Proper HTTP status codes
- ✅ Secure error handling (no sensitive data exposure)
- ✅ Detailed logging for debugging
- ✅ Consistent error response format
- ✅ Input validation at all layers
- ✅ Transaction safety
- ✅ Better user experience
- ✅ Easier debugging and monitoring
