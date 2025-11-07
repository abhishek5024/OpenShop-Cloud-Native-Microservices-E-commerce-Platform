# Inter-Service Communication: User ID Header Analysis

## Executive Summary

This document analyzes all inter-service communication in the OpenShop microservices architecture to identify where `X-User-Id` headers need to be passed but are currently missing.

**Date:** January 7, 2025  
**Status:** Critical Issues Found

---

## Services Overview

The following services were analyzed:
1. **API Gateway** - JWT validation and header injection
2. **Cart Service** - Manages shopping carts
3. **Order Service** - Handles order placement and saga orchestration
4. **Product Service** - Product catalog management
5. **Inventory Service** - Stock management
6. **Payment Service** - Payment processing
7. **Shipping Service** - Shipping management
8. **Notification Service** - User notifications
9. **User Service** - User authentication and management

---

## Critical Issues Found

### ❌ ISSUE #1: CartService → OrderService (Missing userId)

**Location:** `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`

**Problem:**
```java
@PostMapping("/checkout")
public ResponseEntity<String> checkout(@RequestHeader("X-User-Id") Long userId) {
    Cart cart = cartService.getCartByUserId(userId);
    
    // ❌ ISSUE: userId header NOT passed to OrderService
    String orderServiceUrl = "http://localhost:8083/api/orders/placeCart";
    ResponseEntity<String> response =
            restTemplate.postForEntity(orderServiceUrl, cart, String.class);
    
    if (response.getStatusCode().is2xxSuccessful()) {
        cartService.clearCart(userId);
    }
    
    return response;
}
```

**Impact:**
- The OrderService receives the cart object but loses the user context
- The cart DTO contains userId, but if OrderService needs to make additional calls that require authentication context, it won't have the headers

**Recommendation:**
```java
@PostMapping("/checkout")
public ResponseEntity<String> checkout(@RequestHeader("X-User-Id") Long userId,
                                      @RequestHeader("X-User-Name") String username,
                                      @RequestHeader("X-User-Role") String role) {
    Cart cart = cartService.getCartByUserId(userId);
    
    // ✅ SOLUTION: Pass headers to downstream service
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-User-Id", userId.toString());
    headers.set("X-User-Name", username);
    headers.set("X-User-Role", role);
    headers.setContentType(MediaType.APPLICATION_JSON);
    
    HttpEntity<Cart> request = new HttpEntity<>(cart, headers);
    
    String orderServiceUrl = "http://localhost:8083/api/orders/placeCart";
    ResponseEntity<String> response =
            restTemplate.postForEntity(orderServiceUrl, request, String.class);
    
    if (response.getStatusCode().is2xxSuccessful()) {
        cartService.clearCart(userId);
    }
    
    return response;
}
```

---

### ❌ ISSUE #2: OrderService → InventoryService (Missing userId)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaOrchestrator.java`

**Problem:**
```java
// Line ~50-60: Inventory reduction
for (OrderItem item : order.getItems()) {
    InventoryRequest invReq = InventoryRequest.builder()
            .productId(item.getProductId().toString())
            .quantity(item.getQuantity())
            .build();
    
    try {
        // ❌ ISSUE: No userId header passed
        restTemplate.postForEntity(INVENTORY_REDUCE_URL, invReq, String.class);
        deductedProducts.add(item.getProductId());
    } catch (RestClientException e) {
        // ...
    }
}
```

**Impact:**
- InventoryService cannot track which user performed inventory operations
- Audit trails will be incomplete
- Cannot implement user-specific rate limiting or fraud detection

**Recommendation:**
```java
for (OrderItem item : order.getItems()) {
    InventoryRequest invReq = InventoryRequest.builder()
            .productId(item.getProductId().toString())
            .quantity(item.getQuantity())
            .build();
    
    // ✅ SOLUTION: Add headers
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-User-Id", order.getUserId().toString());
    headers.set("X-Correlation-ID", order.getId().toString());
    
    HttpEntity<InventoryRequest> entity = new HttpEntity<>(invReq, headers);
    
    try {
        restTemplate.postForEntity(INVENTORY_REDUCE_URL, entity, String.class);
        deductedProducts.add(item.getProductId());
    } catch (RestClientException e) {
        // ...
    }
}
```

---

### ❌ ISSUE #3: OrderService → InventoryService (Compensation - Missing userId)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaOrchestrator.java`

**Problem:**
```java
// Line ~180-200: Inventory restoration during compensation
for (UUID productId : deductedProducts) {
    OrderItem item = order.getItems().stream()
            .filter(i -> i.getProductId().equals(productId))
            .findFirst()
            .orElse(null);
    
    if (item != null) {
        InventoryRequest invReq = InventoryRequest.builder()
                .productId(productId.toString())
                .quantity(item.getQuantity())
                .build();
        
        try {
            // ❌ ISSUE: No userId header during compensation
            restTemplate.postForEntity(INVENTORY_INCREASE_URL, invReq, String.class);
            restored++;
        } catch (RestClientException e) {
            // ...
        }
    }
}
```

**Impact:**
- Same as Issue #2 but during compensation flow
- Audit logs won't show who triggered the compensation

**Recommendation:**
```java
for (UUID productId : deductedProducts) {
    OrderItem item = order.getItems().stream()
            .filter(i -> i.getProductId().equals(productId))
            .findFirst()
            .orElse(null);
    
    if (item != null) {
        InventoryRequest invReq = InventoryRequest.builder()
                .productId(productId.toString())
                .quantity(item.getQuantity())
                .build();
        
        // ✅ SOLUTION: Add headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", order.getUserId().toString());
        headers.set("X-Correlation-ID", order.getId().toString());
        headers.set("X-Saga-Action", "COMPENSATION");
        
        HttpEntity<InventoryRequest> entity = new HttpEntity<>(invReq, headers);
        
        try {
            restTemplate.postForEntity(INVENTORY_INCREASE_URL, entity, String.class);
            restored++;
        } catch (RestClientException e) {
            // ...
        }
    }
}
```

---

### ❌ ISSUE #4: OrderService → CartService (Clear Cart - Missing userId)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/service/OrderService.java`

**Problem:**
```java
private void clearCart(Long userId) {
    try {
        log.info("Attempting to clear cart for user: {}", userId);
        String clearUrl = CART_SERVICE_CLEAR_URL + userId;
        // ❌ ISSUE: DELETE request without userId header
        restTemplate.delete(clearUrl);
        log.info("Cart cleared successfully for user: {}", userId);
    } catch (RestClientException e) {
        log.error("Failed to clear cart for user: {} - order still confirmed", userId, e);
    }
}
```

**Impact:**
- CartService endpoint might validate the userId from header against the path parameter
- Without header, the request might be rejected or fail security checks
- Inconsistent with API Gateway pattern where userId comes from header

**Current CartService Implementation:**
The CartService currently doesn't have a `DELETE /api/cart/clear/{userId}` endpoint - it only has `DELETE /api/cart/clear` which expects the userId from header!

**Recommendation:**
```java
private void clearCart(Long userId) {
    try {
        log.info("Attempting to clear cart for user: {}", userId);
        
        // ✅ SOLUTION: Use the correct endpoint with headers
        String clearUrl = "http://localhost:8083/api/cart/clear";
        
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", userId.toString());
        
        HttpEntity<Void> request = new HttpEntity<>(headers);
        
        restTemplate.exchange(clearUrl, HttpMethod.DELETE, request, Void.class);
        log.info("Cart cleared successfully for user: {}", userId);
    } catch (RestClientException e) {
        log.error("Failed to clear cart for user: {} - order still confirmed", userId, e);
    }
}
```

**CRITICAL:** The URL is also wrong! It should not include the userId in the path.

---

### ✅ CORRECT: OrderService → PaymentService (Headers Passed)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/service/OrderSagaOrchestrator.java`

**Implementation:**
```java
private boolean initiatePayment(Order order, SagaExecution saga) {
    PaymentRequest paymentReq = PaymentRequest.builder()
            .orderId(order.getId())
            .userId(order.getUserId())
            .amount(order.getTotalPrice())
            .status("INITIATED")
            .build();
    
    // ✅ CORRECT: Headers are passed
    String idempotencyKey = order.getId().toString() + "-payment";
    
    HttpHeaders headers = new HttpHeaders();
    headers.set("Idempotency-Key", idempotencyKey);
    headers.set("X-Correlation-ID", order.getId().toString());
    
    HttpEntity<PaymentRequest> entity = new HttpEntity<>(paymentReq, headers);
    
    try {
        restTemplate.postForEntity(PAYMENT_SERVICE_URL, entity, String.class);
        return true;
    } catch (RestClientException e) {
        return false;
    }
}
```

**Note:** While this is good practice, it should also include `X-User-Id` header:
```java
headers.set("X-User-Id", order.getUserId().toString());
```

---

### ⚠️ ISSUE #5: CartService → ProductService (Missing userId for audit)

**Location:** `cartservice/src/main/java/com/openshop/cartservice/service/CartService.java`

**Problem:**
```java
@Transactional
public Cart addItem(Long userId, CartItem item) {
    // ⚠️ MINOR ISSUE: No userId header when fetching product details
    ResponseEntity<ProductResponse> response = restTemplate.getForEntity(
            PRODUCT_SERVICE_URL,
            ProductResponse.class,
            item.getProductId()
    );
    
    ProductResponse product = response.getBody();
    // ...
}
```

**Impact:**
- ProductService cannot track which users are viewing products
- Cannot implement personalized pricing or recommendations
- Analytics and audit trails are incomplete

**Recommendation:**
```java
@Transactional
public Cart addItem(Long userId, CartItem item) {
    // ✅ SOLUTION: Add headers for better tracking
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-User-Id", userId.toString());
    
    HttpEntity<Void> request = new HttpEntity<>(headers);
    
    ResponseEntity<ProductResponse> response = restTemplate.exchange(
            PRODUCT_SERVICE_URL,
            HttpMethod.GET,
            request,
            ProductResponse.class,
            item.getProductId()
    );
    
    ProductResponse product = response.getBody();
    // ...
}
```

---

### ✅ CORRECT: ProductService → InventoryService (No userId needed)

**Location:** `productservice/src/main/java/com/openshop/productservice/service/ProductService.java`

**Implementation:**
```java
public Product addProduct(Product product) {
    Product saved = productRepository.save(product);
    
    // ✅ OK: This is a system-level operation
    // The sellerId is already in the product object
    String inventoryUrl = "http://localhost:8086/api/inventory/create";
    restTemplate.postForObject(inventoryUrl,
            new InventoryRequest(saved.getId(), 0),
            Void.class);
    
    return saved;
}
```

**Analysis:**
This is acceptable as-is because:
1. It's a system-level operation (product creation triggers inventory creation)
2. The sellerId is already tracked in the product object
3. This is not a user-initiated action requiring user context

However, for consistency and audit purposes, it would be better to pass seller context:
```java
// Optional improvement:
HttpHeaders headers = new HttpHeaders();
headers.set("X-User-Id", product.getSellerId().toString());
headers.set("X-User-Role", "SELLER");
headers.set("X-Action", "PRODUCT_CREATION");

HttpEntity<InventoryRequest> entity = new HttpEntity<>(
    new InventoryRequest(saved.getId(), 0),
    headers
);

restTemplate.postForEntity(inventoryUrl, entity, Void.class);
```

---

## Summary of Issues

| Issue | Service From | Service To | Endpoint | Severity | Status |
|-------|--------------|------------|----------|----------|--------|
| #1 | CartService | OrderService | POST /placeCart | **HIGH** | ❌ Missing |
| #2 | OrderService | InventoryService | POST /reduce | **HIGH** | ❌ Missing |
| #3 | OrderService | InventoryService | POST /increase | **HIGH** | ❌ Missing |
| #4 | OrderService | CartService | DELETE /clear | **CRITICAL** | ❌ Wrong URL + Missing |
| #5 | CartService | ProductService | GET /{id} | **MEDIUM** | ⚠️ Optional |
| Payment | OrderService | PaymentService | POST /initiate | **LOW** | ✅ Partial (add userId) |
| Inventory | ProductService | InventoryService | POST /create | **LOW** | ✅ Optional |

---

## Recommended Actions

### Priority 1 (Critical - Fix Immediately)
1. **Fix Issue #4** - OrderService clearCart URL and headers
   - Change URL from `http://localhost:8083/api/cart/clear/{userId}` to `http://localhost:8083/api/cart/clear`
   - Add `X-User-Id` header

### Priority 2 (High - Fix Soon)
2. **Fix Issue #1** - CartService checkout to OrderService
3. **Fix Issue #2** - OrderService inventory reduction
4. **Fix Issue #3** - OrderService inventory restoration

### Priority 3 (Medium - Improve Audit Trail)
5. **Fix Issue #5** - CartService product fetch
6. **Enhance Payment** - Add userId to payment initiation headers

### Priority 4 (Low - Best Practice)
7. **Enhance Product → Inventory** - Add seller context headers

---

## Implementation Pattern

For all inter-service calls, follow this pattern:

```java
// 1. Create headers
HttpHeaders headers = new HttpHeaders();
headers.set("X-User-Id", userId.toString());
headers.set("X-User-Name", username); // if available
headers.set("X-User-Role", role); // if available
headers.set("X-Correlation-ID", correlationId); // for tracing
headers.setContentType(MediaType.APPLICATION_JSON); // if sending body

// 2. Create entity with headers
HttpEntity<RequestBody> entity = new HttpEntity<>(requestBody, headers);

// 3. Make request
ResponseEntity<ResponseBody> response = restTemplate.exchange(
    url,
    HttpMethod.POST, // or GET, PUT, DELETE
    entity,
    ResponseBody.class
);
```

---

## Best Practices for Inter-Service Communication

1. **Always propagate user context** - Pass X-User-Id, X-User-Name, X-User-Role
2. **Use correlation IDs** - Track requests across services with X-Correlation-ID
3. **Handle header propagation** - Create utility methods for header creation
4. **Document endpoints** - Clearly specify which headers are required vs optional
5. **Implement header validation** - Downstream services should validate expected headers
6. **Audit logging** - Log all inter-service calls with user context
7. **Security** - Ensure services are only accessible through API Gateway in production

---

## Testing Recommendations

1. **Unit Tests** - Mock RestTemplate and verify headers are set
2. **Integration Tests** - Test actual service-to-service calls with headers
3. **Security Tests** - Verify services reject requests without required headers
4. **Audit Tests** - Verify all operations are logged with user context

---

## Notes

- The API Gateway correctly extracts userId from JWT and sets headers for all downstream services
- The issue is that internal service-to-service calls don't propagate these headers
- This breaks the security and audit chain when services call each other
- All identified issues should be fixed to maintain consistent user context throughout the system
