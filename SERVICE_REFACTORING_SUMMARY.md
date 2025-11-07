# Service Refactoring Summary - User Context from Headers

## Overview
All microservices have been refactored to obtain user information from HTTP headers provided by the API Gateway instead of requiring userId in path variables or request parameters.

## Changes Made

### 1. **Cart Service** (`cartservice`)
**File:** `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`

#### API Endpoint Changes:
| Old Endpoint | New Endpoint | Change |
|-------------|--------------|--------|
| `GET /api/cart/{userId}` | `GET /api/cart` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |
| `POST /api/cart/{userId}/add` | `POST /api/cart/add` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |
| `DELETE /api/cart/{userId}/remove/{itemId}` | `DELETE /api/cart/remove/{itemId}` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |
| `DELETE /api/cart/{userId}/clear` | `DELETE /api/cart/clear` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |
| `POST /api/cart/{userId}/checkout` | `POST /api/cart/checkout` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |

#### Example Usage:
```bash
# Old way
curl -X GET http://localhost:8080/api/cart/123 \
  -H "Authorization: Bearer TOKEN"

# New way (API Gateway adds X-User-Id header automatically)
curl -X GET http://localhost:8080/api/cart \
  -H "Authorization: Bearer TOKEN"
```

---

### 2. **Order Service** (`orderservice`)
**File:** `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`

#### API Endpoint Changes:
| Old Endpoint | New Endpoint | Change |
|-------------|--------------|--------|
| `GET /api/orders/user/{userId}` | `GET /api/orders/user` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |

#### Example Usage:
```bash
# Old way
curl -X GET http://localhost:8080/api/orders/user/123 \
  -H "Authorization: Bearer TOKEN"

# New way (API Gateway adds X-User-Id header automatically)
curl -X GET http://localhost:8080/api/orders/user \
  -H "Authorization: Bearer TOKEN"
```

---

### 3. **Notification Service** (`notificationservice`)
**File:** `notificationservice/src/main/java/com/openshop/notificationservice/controller/NotificationController.java`

#### API Endpoint Changes:
| Old Endpoint | New Endpoint | Change |
|-------------|--------------|--------|
| `GET /api/notifications/{userId}` | `GET /api/notifications` | Removed userId from path, now uses `@RequestHeader("X-User-Id")` |

#### Example Usage:
```bash
# Old way
curl -X GET http://localhost:8080/api/notifications/123 \
  -H "Authorization: Bearer TOKEN"

# New way (API Gateway adds X-User-Id header automatically)
curl -X GET http://localhost:8080/api/notifications \
  -H "Authorization: Bearer TOKEN"
```

---

### 4. **Shipping Service** (`shippingservice`)
**File:** `shippingservice/src/main/java/com/openshop/shippingservice/controller/ShippingController.java`

#### API Endpoint Changes:
| Old Endpoint | New Endpoint | Change |
|-------------|--------------|--------|
| `POST /api/shipping?orderId=...&userId=...&address=...` | `POST /api/shipping?orderId=...&address=...` | Removed userId from request params, now uses `@RequestHeader("X-User-Id")` |

#### Example Usage:
```bash
# Old way
curl -X POST "http://localhost:8080/api/shipping?orderId=abc-123&userId=456&address=123 Main St" \
  -H "Authorization: Bearer TOKEN"

# New way (API Gateway adds X-User-Id header automatically)
curl -X POST "http://localhost:8080/api/shipping?orderId=abc-123&address=123 Main St" \
  -H "Authorization: Bearer TOKEN"
```

---

## Benefits of These Changes

### 1. **Security Enhancement**
- Users cannot manipulate userId in URLs or request parameters
- UserId is extracted from validated JWT token by API Gateway
- Prevents users from accessing other users' data by changing URL parameters

### 2. **Cleaner API Design**
- URLs are simpler and more intuitive
- No need to specify userId explicitly - it's implicit from authentication
- RESTful principles: resources identified by their own identifiers, not by user

### 3. **Consistency**
- All services follow the same pattern for user context
- Easier to understand and maintain
- Single source of truth for user identity (JWT token)

### 4. **Reduced Coupling**
- Services don't need to parse JWT tokens themselves
- API Gateway handles authentication and user context extraction
- Services only need to read HTTP headers

---

## Request Flow

```
Client
  ↓ (JWT Token in Authorization header)
API Gateway
  ↓ (Validates JWT, extracts userId, username, role)
  ↓ (Adds X-User-Id, X-User-Name, X-User-Role headers)
Microservice
  ↓ (Reads X-User-Id header)
Process Request
```

---

## Migration Guide for Frontend/API Clients

### Cart Service
```javascript
// OLD - Manual userId in path
fetch(`http://localhost:8080/api/cart/${userId}`, {
  headers: { 'Authorization': `Bearer ${token}` }
})

// NEW - userId automatically extracted from token
fetch('http://localhost:8080/api/cart', {
  headers: { 'Authorization': `Bearer ${token}` }
})
```

### Order Service
```javascript
// OLD
fetch(`http://localhost:8080/api/orders/user/${userId}`, {
  headers: { 'Authorization': `Bearer ${token}` }
})

// NEW
fetch('http://localhost:8080/api/orders/user', {
  headers: { 'Authorization': `Bearer ${token}` }
})
```

### Notification Service
```javascript
// OLD
fetch(`http://localhost:8080/api/notifications/${userId}`, {
  headers: { 'Authorization': `Bearer ${token}` }
})

// NEW
fetch('http://localhost:8080/api/notifications', {
  headers: { 'Authorization': `Bearer ${token}` }
})
```

### Shipping Service
```javascript
// OLD
fetch(`http://localhost:8080/api/shipping?orderId=${orderId}&userId=${userId}&address=${address}`, {
  method: 'POST',
  headers: { 'Authorization': `Bearer ${token}` }
})

// NEW
fetch(`http://localhost:8080/api/shipping?orderId=${orderId}&address=${address}`, {
  method: 'POST',
  headers: { 'Authorization': `Bearer ${token}` }
})
```

---

## Testing

### Prerequisites
1. Ensure API Gateway is running on port 8080
2. Ensure all microservices are running
3. Have a valid JWT token from login endpoint

### Test Cart Service
```bash
# Get user's cart
curl -X GET http://localhost:8080/api/cart \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"

# Add item to cart
curl -X POST http://localhost:8080/api/cart/add \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId": 1, "quantity": 2}'

# Clear cart
curl -X DELETE http://localhost:8080/api/cart/clear \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Test Order Service
```bash
# Get user's orders
curl -X GET http://localhost:8080/api/orders/user \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Test Notification Service
```bash
# Get user's notifications
curl -X GET http://localhost:8080/api/notifications \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Test Shipping Service
```bash
# Create shipment
curl -X POST "http://localhost:8080/api/shipping?orderId=abc-123&address=123 Main St" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

## Important Notes

1. **All requests must include valid JWT token** in Authorization header
2. **API Gateway automatically adds** X-User-Id, X-User-Name, and X-User-Role headers
3. **Services trust these headers** as they come from authenticated API Gateway
4. **Direct service access** (bypassing API Gateway) will fail as headers won't be present
5. **Frontend applications** should update API calls to remove userId from URLs

---

## Files Modified

1. `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`
2. `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`
3. `notificationservice/src/main/java/com/openshop/notificationservice/controller/NotificationController.java`
4. `shippingservice/src/main/java/com/openshop/shippingservice/controller/ShippingController.java`

---

## Related Documentation

See `API_GATEWAY_USER_CONTEXT_IMPLEMENTATION.md` for detailed information about:
- How API Gateway extracts and forwards user information
- JWT token structure
- Security considerations
- Additional implementation details
