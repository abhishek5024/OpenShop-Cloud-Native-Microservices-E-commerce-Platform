# Order Service - Delivery Parameters Implementation

## Overview
The order service has been enhanced to accept optional delivery parameters during order creation. These parameters are **not persisted in the database** but are passed directly to the shipping service when the order reaches the shipping stage.

## Changes Made

### 1. New DTO Created
**File**: `orderservice/src/main/java/com/openshop/orderservice/dto/CreateOrderRequest.java`

```java
public class CreateOrderRequest {
    private String shippingAddress;
    private String city;
    private String state;
    private String zipCode;
    private String country;
    private String phoneNumber;
}
```

All fields are **optional**. If not provided, default values will be used.

### 2. Controller Updated
**File**: `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`

The `POST /api/orders` endpoint now accepts an optional request body with delivery parameters.

### 3. Service Layer Updated
- `OrderService.createOrder()` - Accepts and stores delivery params in memory
- `OrderSagaService` - Maintains an in-memory cache of delivery params and passes them to shipping service

### 4. Memory Management
- Delivery params are stored in a `ConcurrentHashMap` (thread-safe)
- Automatically removed after use (when shipping request is created)
- Cleaned up on order failures to prevent memory leaks

## API Usage Examples

### Example 1: Create Order with Full Delivery Details

**Endpoint**: `POST /api/orders`

**Headers**:
```
X-User-Id: 123
Idempotency-Key: unique-key-12345
Content-Type: application/json
```

**Request Body**:
```json
{
  "shippingAddress": "123 Main Street, Apt 4B",
  "city": "San Francisco",
  "state": "California",
  "zipCode": "94102",
  "country": "United States",
  "phoneNumber": "+1-415-555-0123"
}
```

**Response**: `200 OK`
```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "userId": 123,
  "totalPrice": 299.99,
  "status": "CREATED",
  "createdAt": "2025-11-23T22:30:00",
  "items": [
    {
      "productId": "prod-123",
      "quantity": 2,
      "price": 149.99
    }
  ]
}
```

### Example 2: Create Order with Partial Delivery Details

**Endpoint**: `POST /api/orders`

**Headers**:
```
X-User-Id: 456
Idempotency-Key: unique-key-67890
Content-Type: application/json
```

**Request Body** (Only some fields provided):
```json
{
  "shippingAddress": "456 Oak Avenue",
  "city": "New York",
  "zipCode": "10001"
}
```

**Note**: Missing fields (state, country, phoneNumber) will use default values when passed to shipping service.

### Example 3: Create Order without Delivery Details

**Endpoint**: `POST /api/orders`

**Headers**:
```
X-User-Id: 789
Idempotency-Key: unique-key-11111
Content-Type: application/json
```

**Request Body**: Empty or no body
```json
{}
```

**Alternative**: You can omit the body entirely since it's optional.

**Note**: All delivery fields will use default placeholder values when passed to shipping service:
- shippingAddress: "Customer Address"
- city: "City"
- state: "State"
- zipCode: "000000"
- country: "Country"
- phoneNumber: "0000000000"

## cURL Examples

### With Full Delivery Details
```bash
curl -X POST http://localhost:8083/api/orders \
  -H "X-User-Id: 123" \
  -H "Idempotency-Key: unique-key-12345" \
  -H "Content-Type: application/json" \
  -d '{
    "shippingAddress": "123 Main Street, Apt 4B",
    "city": "San Francisco",
    "state": "California",
    "zipCode": "94102",
    "country": "United States",
    "phoneNumber": "+1-415-555-0123"
  }'
```

### With Partial Details
```bash
curl -X POST http://localhost:8083/api/orders \
  -H "X-User-Id: 456" \
  -H "Idempotency-Key: unique-key-67890" \
  -H "Content-Type: application/json" \
  -d '{
    "shippingAddress": "456 Oak Avenue",
    "city": "New York",
    "zipCode": "10001"
  }'
```

### Without Delivery Details
```bash
curl -X POST http://localhost:8083/api/orders \
  -H "X-User-Id: 789" \
  -H "Idempotency-Key: unique-key-11111" \
  -H "Content-Type: application/json" \
  -d '{}'
```

Or simply omit the body:
```bash
curl -X POST http://localhost:8083/api/orders \
  -H "X-User-Id: 789" \
  -H "Idempotency-Key: unique-key-11111"
```

## Bruno/Postman Collection Example

### Request Configuration

**Method**: POST  
**URL**: `{{baseUrl}}/api/orders`

**Headers**:
| Key | Value |
|-----|-------|
| X-User-Id | 123 |
| Idempotency-Key | {{$randomUUID}} |
| Content-Type | application/json |

**Body** (JSON):
```json
{
  "shippingAddress": "789 Elm Street, Suite 200",
  "city": "Los Angeles",
  "state": "California",
  "zipCode": "90001",
  "country": "United States",
  "phoneNumber": "+1-310-555-0199"
}
```

## Flow Diagram

```
1. Client sends POST request to /api/orders with optional delivery params
   ↓
2. OrderController receives request and passes to OrderService
   ↓
3. OrderService creates order in database (delivery params NOT saved)
   ↓
4. OrderService stores delivery params in memory cache (OrderSagaService)
   ↓
5. Order proceeds through saga: Payment → Inventory → Shipping
   ↓
6. When inventory is reserved, OrderSagaService retrieves delivery params
   ↓
7. Delivery params are sent to Shipping Service via Kafka event
   ↓
8. Delivery params removed from memory cache (cleanup)
```

## Important Notes

1. **Not Persisted**: Delivery parameters are never saved to the database
2. **Optional**: All fields are optional - client can send partial or no delivery data
3. **Thread-Safe**: Uses `ConcurrentHashMap` for thread-safe storage
4. **Auto-Cleanup**: Params are automatically removed after use or on failures
5. **Memory Efficient**: Only stored temporarily during order processing
6. **Default Values**: If not provided, default placeholder values are used
7. **Saga Flow**: Params are passed to shipping service during the saga flow

## Testing Recommendations

1. Test with all fields provided
2. Test with partial fields
3. Test with no fields (empty body)
4. Test with no body at all
5. Test concurrent orders to verify thread-safety
6. Test order failure scenarios to verify cleanup

## Backward Compatibility

✅ **Fully Backward Compatible**  
- Existing clients that don't send delivery params will continue to work
- The request body is optional (`@RequestBody(required = false)`)
- Default values ensure shipping service always receives valid data
