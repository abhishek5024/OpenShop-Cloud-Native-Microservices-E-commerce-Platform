# Swagger/OpenAPI Documentation Summary

## Overview
Comprehensive Swagger/OpenAPI documentation has been successfully added to all REST API endpoints in the OpenShop monolith application using springdoc-openapi.

## Configuration

### 1. Dependencies (pom.xml)
The springdoc-openapi dependency was already present:
```xml
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.8.6</version>
</dependency>
```

### 2. Application Properties
OpenAPI configuration is already set in `application.properties`:
```properties
springdoc.api-docs.enabled=true
springdoc.swagger-ui.enabled=true
springdoc.swagger-ui.path=/swagger-ui.html
```

### 3. OpenAPI Configuration Class
Created `src/main/java/com/openshop/config/OpenApiConfig.java` with:
- API title, version, and description
- Contact information
- License information
- Server configurations (development and production)
- JWT Bearer authentication security scheme

## Documented Controllers

### 1. User Management (`UserController`)
**Tag:** User Management  
**Base Path:** `/api/users`  
**Endpoints:**
- `DELETE /api/users/{id}` - Delete user by ID (Admin only)
- `GET /api/users/me` - Get current user profile
- `PUT /api/users/me` - Update current user profile

### 2. Product Management (`ProductController`)
**Tag:** Product Management  
**Base Path:** `/api/products`  
**Endpoints:**
- `POST /api/products` - Create a new product (Seller only)
- `PUT /api/products/{id}` - Update an existing product (Owner only)
- `GET /api/products/{id}` - Get product by ID
- `GET /api/products` - Get all products with pagination

**Features:**
- Pagination support (page, size, sortBy, sortDir)
- Detailed parameter descriptions
- Response schema definitions

### 3. Shopping Cart (`CartController`)
**Tag:** Shopping Cart  
**Base Path:** `/api/cart`  
**Endpoints:**
- `GET /api/cart` - Get user's shopping cart (Customer only)
- `POST /api/cart/items` - Add item to cart (Customer only)
- `DELETE /api/cart/items/{itemId}` - Remove item from cart (Customer only)
- `DELETE /api/cart/items` - Clear shopping cart (Customer only)
- `POST /api/cart/checkout` - Checkout cart (Customer only)

### 4. Order Management (`OrderController`)
**Tag:** Order Management  
**Base Path:** `/api/orders`  
**Endpoints:**
- `GET /api/orders` - Get user's orders with pagination (Customer only)
- `GET /api/orders/{orderId}` - Get order by ID
- `PUT /api/orders/{orderId}/status` - Update order status

**Features:**
- Pagination support for order listing
- Authorization checks for order access
- Status update with inventory release on cancellation

### 5. Inventory Management (`InventoryController`)
**Tag:** Inventory Management  
**Base Path:** `/api/inventory`  
**Endpoints:**
- `POST /api/inventory` - Create inventory for a product (Seller only)
- `PATCH /api/inventory/{productId}/increase` - Increase product stock (Owner only)
- `PATCH /api/inventory/{productId}/decrease` - Decrease product stock (Owner only)
- `GET /api/inventory/{productId}` - Get inventory by product ID (Public)

### 6. Payment Management (`PaymentController`)
**Tag:** Payment Management  
**Base Path:** `/api/payments`  
**Endpoints:**
- `POST /api/payments` - Initiate a payment
- `PUT /api/payments/{orderId}/confirm` - Confirm payment
- `PUT /api/payments/{orderId}/fail` - Mark payment as failed
- `GET /api/payments/{orderId}` - Get payment status
- `DELETE /api/payments/{orderId}` - Cancel/refund payment (Saga compensation)

**Features:**
- Idempotency support via Idempotency-Key header
- Saga pattern compensation endpoint

### 7. Shipping Management (`ShippingController`)
**Tag:** Shipping Management  
**Base Path:** `/api/shipping`  
**Endpoints:**
- `POST /api/shipping` - Create a shipment
- `GET /api/shipping/{orderId}` - Get shipment by order ID
- `PATCH /api/shipping/{shipmentId}/status` - Update shipment status (Seller/Admin only)

### 8. Notification Management (`NotificationController`)
**Tag:** Notification Management  
**Base Path:** `/api/notifications`  
**Endpoints:**
- `POST /api/notifications` - Send a notification (Admin only)
- `GET /api/notifications` - Get user notifications (Admin only)

## Swagger Annotations Used

### Class-Level Annotations
- `@Tag` - Groups endpoints and provides controller description
- `@SecurityRequirement` - Specifies JWT authentication requirement

### Method-Level Annotations
- `@Operation` - Provides endpoint summary and description
- `@ApiResponses` - Documents possible response codes
- `@ApiResponse` - Details specific response with status code and description
- `@Parameter` - Describes path variables and request parameters

### Schema Annotations
- `@Schema` - References response/request body schemas

## Security Configuration

All endpoints are protected with JWT Bearer authentication:
```java
@SecurityRequirement(name = "bearer-jwt")
```

Users must obtain a JWT token by calling the login endpoint and include it in the Authorization header:
```
Authorization: Bearer <jwt-token>
```

## Response Codes Documented

Common response codes across all endpoints:
- **200 OK** - Successful operation
- **201 Created** - Resource successfully created
- **204 No Content** - Successful deletion
- **400 Bad Request** - Invalid request body or parameters
- **401 Unauthorized** - Missing or invalid JWT token
- **403 Forbidden** - Insufficient permissions
- **404 Not Found** - Resource not found
- **500 Internal Server Error** - Server-side error

## Accessing Swagger UI

Once the application is running, access the Swagger UI at:
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **OpenAPI JSON:** http://localhost:8080/v3/api-docs
- **OpenAPI YAML:** http://localhost:8080/v3/api-docs.yaml

## Testing the Documentation

1. Start the application:
   ```bash
   mvn spring-boot:run
   ```

2. Open browser and navigate to: http://localhost:8080/swagger-ui.html

3. Authenticate:
   - Click "Authorize" button
   - Enter JWT token obtained from login endpoint
   - Click "Authorize" then "Close"

4. Test endpoints:
   - Select any endpoint
   - Click "Try it out"
   - Fill in required parameters
   - Click "Execute"
   - View response

## Benefits

1. **Comprehensive Documentation** - All endpoints are fully documented with descriptions
2. **Interactive Testing** - Test APIs directly from the browser
3. **Schema Validation** - Request/response schemas are clearly defined
4. **Security Integration** - JWT authentication is integrated
5. **Developer-Friendly** - Easy to understand and use
6. **Standard Compliance** - Follows OpenAPI 3.0 specification
7. **Auto-Generated** - Documentation is generated from code annotations

## Maintenance

To keep documentation up-to-date:
1. Add `@Operation` and `@ApiResponses` to new endpoints
2. Use `@Parameter` for path/query parameters
3. Ensure `@Tag` is present on controller classes
4. Update descriptions when endpoint behavior changes
5. Document all possible response codes

## Next Steps

- Access Swagger UI to verify all endpoints are documented
- Test authentication flow with JWT tokens
- Share API documentation with frontend team
- Consider adding request/response examples
- Add schema descriptions for complex DTOs
