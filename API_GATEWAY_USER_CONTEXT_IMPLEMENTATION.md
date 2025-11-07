# API Gateway User Context Implementation

## Overview
This document describes how the API Gateway passes user information (userId, username, and roles) to downstream microservices.

## Implementation Summary

### 1. JWT Token Enhancement
**File: `userservice/src/main/java/com/openshop/userservice/jwt/JwtUtil.java`**

The JWT token now includes three key pieces of information:
- **username** (subject claim)
- **role** (custom claim)
- **userId** (custom claim) - **NEW**

#### Changes Made:
- Updated `generateToken()` method to accept `userId` parameter
- Added `extractUserId()` method to extract userId from JWT tokens
- JWT tokens now contain: `{ sub: "username", role: "USER/SELLER/ADMIN", userId: 123 }`

### 2. AuthController Update
**File: `userservice/src/main/java/com/openshop/userservice/controller/AuthController.java`**

#### Changes Made:
- Updated login endpoint to pass `user.getId()` when generating JWT tokens
- Modified: `jwtUtil.generateToken(username, String.valueOf(user.getRole()), user.getId())`

### 3. API Gateway Header Propagation
**File: `apigateway/src/main/java/com/openshop/apigateway/config/JwtRequestFilter.java`**

The API Gateway now extracts user information from JWT tokens and forwards it to downstream services via HTTP headers.

#### Headers Forwarded:
- **X-User-Name**: Contains the username (e.g., "john.doe")
- **X-User-Role**: Contains the user role (e.g., "USER", "SELLER", "ADMIN")
- **X-User-Id**: Contains the user ID (e.g., "123") - **NEW**

#### Changes Made:
- Extract `userId` from JWT claims
- Add `X-User-Id` header to downstream requests
- Handle null userId gracefully

## How to Use in Downstream Services

### Example 1: Reading Headers in Spring Controller

```java
@RestController
@RequestMapping("/api/orders")
public class OrderController {
    
    @GetMapping
    public ResponseEntity<List<Order>> getUserOrders(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Name") String username,
            @RequestHeader("X-User-Role") String role) {
        
        // Use the extracted information
        List<Order> orders = orderService.getOrdersByUserId(userId);
        return ResponseEntity.ok(orders);
    }
}
```

### Example 2: Optional Headers

```java
@GetMapping("/products")
public ResponseEntity<List<Product>> getProducts(
        @RequestHeader(value = "X-User-Id", required = false) Long userId,
        @RequestHeader(value = "X-User-Role", required = false) String role) {
    
    // Handle both authenticated and unauthenticated requests
    if (userId != null) {
        // Personalized response for authenticated users
        return ResponseEntity.ok(productService.getPersonalizedProducts(userId));
    } else {
        // Generic response for anonymous users
        return ResponseEntity.ok(productService.getAllProducts());
    }
}
```

### Example 3: Using in Service Layer

```java
@Service
public class CartService {
    
    public Cart getCart(Long userId) {
        // The userId comes from the X-User-Id header
        // passed by the API Gateway
        return cartRepository.findByUserId(userId)
            .orElse(new Cart(userId));
    }
}
```

## Request Flow

1. **Client** → Sends request with JWT token in Authorization header
   ```
   Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...
   ```

2. **API Gateway** → Validates JWT and extracts claims
   - username from subject claim
   - role from custom claim
   - userId from custom claim

3. **API Gateway** → Forwards request to microservice with headers
   ```
   X-User-Name: john.doe
   X-User-Role: USER
   X-User-Id: 123
   ```

4. **Microservice** → Reads headers and processes request
   ```java
   @RequestHeader("X-User-Id") Long userId
   ```

## Security Considerations

1. **Header Validation**: Downstream services should trust these headers as they come from the API Gateway, which has already validated the JWT token.

2. **Internal Network**: Ensure microservices are only accessible through the API Gateway in production environments.

3. **Header Tampering**: If services are exposed directly (not recommended), implement additional validation of these headers or use JWT tokens directly.

## Benefits

1. **Simplified Microservices**: Services don't need to parse JWT tokens
2. **Consistent User Context**: All services receive the same user information
3. **Performance**: JWT parsing happens once at the gateway
4. **Flexibility**: Easy to add more user context in the future

## API Gateway Routes Configuration

All protected routes use the `JwtRequestFilter`:

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: order-service
          uri: http://localhost:8083
          predicates:
            - Path=/api/orders/**
          filters:
            - JwtRequestFilter
```

## Testing

### Get JWT Token
```bash
# Login to get token
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "john", "password": "password"}'
```

Response:
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "expiresIn": 36000,
  "user": {
    "id": 123,
    "username": "john",
    "role": "USER"
  }
}
```

### Use Token in Requests
```bash
# Make authenticated request
curl -X GET http://localhost:8080/api/orders \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
```

The downstream service will receive:
- `X-User-Id: 123`
- `X-User-Name: john`
- `X-User-Role: USER`

## Troubleshooting

### Headers Not Received
- Verify the route in `application.yml` includes `JwtRequestFilter`
- Check API Gateway logs for JWT parsing errors
- Ensure JWT token is valid and not expired

### Invalid userId
- Verify JWT token was generated with the new `generateToken()` signature
- Old tokens (before the update) won't have userId claim
- Users need to re-login to get new tokens with userId

## Migration Notes

**IMPORTANT**: After deploying these changes:
1. Existing JWT tokens will NOT have the `userId` claim
2. Users must re-login to receive new tokens with userId
3. Downstream services should handle missing `X-User-Id` header gracefully during migration period
4. Consider implementing a token refresh mechanism for seamless transition

## Future Enhancements

Possible additions:
- `X-User-Email`: Email address
- `X-User-Permissions`: Fine-grained permissions beyond roles
- `X-Tenant-Id`: For multi-tenant applications
- `X-Request-Id`: For distributed tracing
