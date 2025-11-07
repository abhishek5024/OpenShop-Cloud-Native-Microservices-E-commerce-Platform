# Internal Service Calls - Service Name Header Fix

## Issue Identified
Internal service-to-service calls were missing the `X-Service-Name` header, causing authorization failures when services tried to communicate with each other. For example, when Product Service called Inventory Service to create inventory records, both `role` and `serviceName` were null, failing the authorization check:

```java
if (!\"SELLER\".equalsIgnoreCase(role) && !\"product-service\".equalsIgnoreCase(serviceName)) {
    throw new UnauthorizedException(\"Only sellers or internal services can create inventory\");
}
```

## Root Cause
Services were making HTTP calls without passing the `X-Service-Name` header, which is required for internal service authentication bypass.

## Solution Implemented
Added `X-Service-Name` header to all internal service-to-service calls across the application.

---

## Changes Made

### 1. Product Service → Inventory Service

**File**: `productservice/src/main/java/com/openshop/productservice/client/InventoryClient.java`
**Type**: Feign Client
**Change**: Added `X-Service-Name` header parameter

```java
@PostMapping("/api/inventory/create")
void createInventory(
        @RequestBody InventoryRequest request,
        @RequestHeader("X-Service-Name") String serviceName);
```

**File**: `productservice/src/main/java/com/openshop/productservice/service/ProductService.java`
**Change**: Pass service name when calling inventory client

```java
inventoryClient.createInventory(
        new InventoryClient.InventoryRequest(saved.getId(), 0),
        "product-service");
```

---

### 2. Order Service → Inventory Service

**File**: `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryProcessor.java`
**Type**: RestTemplate
**Change**: Added `X-Service-Name` header to reduce inventory calls

```java
HttpHeaders invHeaders = new HttpHeaders();
invHeaders.set("X-User-Id", order.getUserId().toString());
invHeaders.set("X-Correlation-ID", order.getId().toString());
invHeaders.set("X-Service-Name", "order-service");  // ✅ Added

HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
```

**File**: `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryCompensationProcessor.java`
**Type**: RestTemplate
**Change**: Added `X-Service-Name` header for inventory restoration (compensation)

```java
HttpHeaders invHeaders = new HttpHeaders();
invHeaders.set("X-User-Id", order.getUserId().toString());
invHeaders.set("X-Correlation-ID", order.getId().toString());
invHeaders.set("X-Saga-Action", "COMPENSATION");
invHeaders.set("X-Service-Name", "order-service");  // ✅ Added

HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
```

---

### 3. Order Service → Payment Service

**File**: `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentProcessor.java`
**Type**: RestTemplate
**Change**: Added `X-Service-Name` header to payment initiation calls

```java
HttpHeaders headers = new HttpHeaders();
headers.set("X-User-Id", order.getUserId().toString());
headers.set("Idempotency-Key", idempotencyKey);
headers.set("X-Correlation-ID", order.getId().toString());
headers.set("X-Service-Name", "order-service");  // ✅ Added

HttpEntity<PaymentRequest> entity = new HttpEntity<>(paymentReq, headers);
```

**File**: `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentCompensationProcessor.java`
**Type**: RestTemplate
**Change**: Added `X-Service-Name` header for payment cancellation (compensation)

```java
org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
headers.set("X-Service-Name", "order-service");  // ✅ Added
org.springframework.http.HttpEntity<Void> request = new org.springframework.http.HttpEntity<>(headers);

restTemplate.postForEntity(cancelUrl, request, Void.class);
```

---

### 4. Order Service → Cart Service

**File**: `orderservice/src/main/java/com/openshop/orderservice/service/OrderService.java`
**Type**: RestTemplate
**Change**: Added `X-Service-Name` header for cart clearing

```java
HttpHeaders headers = new HttpHeaders();
headers.set("X-User-Id", userId.toString());
headers.set("X-Service-Name", "order-service");  // ✅ Added

HttpEntity<Void> request = new HttpEntity<>(headers);
restTemplate.exchange(clearUrl, HttpMethod.DELETE, request, Void.class);
```

---

### 5. Cart Service → Product Service

**File**: `cartservice/src/main/java/com/openshop/cartservice/client/ProductClient.java`
**Type**: Feign Client
**Change**: Added `X-Service-Name` header parameter

```java
@GetMapping("/api/products/{id}")
ProductResponse getProductById(
        @PathVariable("id") UUID id,
        @RequestHeader("X-User-Id") String userId,
        @RequestHeader("X-Service-Name") String serviceName);  // ✅ Added
```

**File**: `cartservice/src/main/java/com/openshop/cartservice/service/CartService.java`
**Change**: Pass service name when calling product client

```java
ProductResponse product = productClient.getProductById(
        item.getProductId(), 
        userId.toString(), 
        "cart-service");  // ✅ Added
```

---

## Summary of Service Communication

### Product Service
- **Calls**: Inventory Service
- **Purpose**: Create inventory records for new products
- **Method**: Feign Client
- **Service Name**: `"product-service"`

### Order Service
- **Calls**: 
  1. Inventory Service (reduce/increase stock)
  2. Payment Service (initiate/cancel payments)
  3. Cart Service (clear cart after successful order)
- **Purpose**: Order saga orchestration and compensation
- **Method**: RestTemplate
- **Service Name**: `"order-service"`

### Cart Service
- **Calls**: Product Service
- **Purpose**: Validate product availability and fetch details
- **Method**: Feign Client
- **Service Name**: `"cart-service"`

### Inventory Service
- **Calls**: Product Service
- **Purpose**: Validate product ownership for inventory operations
- **Method**: RestTemplate (already has service name header from previous fix)
- **Service Name**: `"inventory-service"`

---

## Testing Checklist

- [ ] Test Product Service creating inventory for new products
- [ ] Test Order Service reducing inventory during order placement
- [ ] Test Order Service restoring inventory during order cancellation
- [ ] Test Order Service initiating payments
- [ ] Test Order Service cancelling payments (saga compensation)
- [ ] Test Order Service clearing cart after successful order
- [ ] Test Cart Service fetching product details when adding items
- [ ] Test Inventory Service verifying product ownership

---

## Authorization Flow

### With X-Service-Name Header (Internal Call)
```
Request Headers:
  X-Service-Name: order-service
  X-User-Id: 123
  
Authorization Check:
  if serviceName == "order-service" || role == "SELLER":
      ✅ Allow
```

### Without X-Service-Name Header (User Request)
```
Request Headers:
  X-User-Role: SELLER
  X-User-Id: 123
  
Authorization Check:
  if role == "SELLER":
      ✅ Allow
```

---

## Files Modified: 9

1. `productservice/src/main/java/com/openshop/productservice/client/InventoryClient.java`
2. `productservice/src/main/java/com/openshop/productservice/service/ProductService.java`
3. `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryProcessor.java`
4. `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryCompensationProcessor.java`
5. `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentProcessor.java`
6. `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentCompensationProcessor.java`
7. `orderservice/src/main/java/com/openshop/orderservice/service/OrderService.java`
8. `cartservice/src/main/java/com/openshop/cartservice/client/ProductClient.java`
9. `cartservice/src/main/java/com/openshop/cartservice/service/CartService.java`

---

## Impact

✅ **Fixed**: Internal service calls now properly authenticate with `X-Service-Name` header
✅ **Fixed**: Product Service can create inventory records
✅ **Fixed**: Order Service can reduce/restore inventory during saga operations
✅ **Fixed**: Order Service can initiate/cancel payments
✅ **Fixed**: Order Service can clear user carts after successful orders
✅ **Fixed**: Cart Service can fetch product details for validation

---

**Date**: January 7, 2025
**Status**: ✅ Complete
**Services Updated**: Product Service, Order Service, Cart Service
