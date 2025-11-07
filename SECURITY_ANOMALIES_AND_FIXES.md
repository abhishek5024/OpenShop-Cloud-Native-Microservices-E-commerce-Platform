# Security Anomalies Found and Fixes Required

## Critical Security Issues Identified

### 1. JWT Token Configuration Issues
**Location**: `userservice/src/main/java/com/openshop/userservice/jwt/JwtUtil.java`
- **Issue**: Token validity is set to 10 hours (36,000,000 ms) which is extremely high
- **Line**: `private static final long TOKEN_VALIDITY = 1000L * 60L * 60L * 10L;` 
- **Risk**: Long-lived tokens increase security risk if compromised
- **Fix**: Reduce to 15-30 minutes with refresh token mechanism

### 2. Product Service - Missing Authorization on Product Creation
**Location**: `productservice/src/main/java/com/openshop/productservice/controller/ProductController.java`
- **Issue**: `createProduct()` endpoint doesn't verify seller identity or attach sellerId
- **Line**: `@PostMapping` method at line 18
- **Risk**: Any authenticated user can create products without being a seller
- **Fix**: Add sellerId from JWT token and verify user role is SELLER

### 3. Product Service - Any Seller Can View Any Product
**Location**: `productservice/src/main/java/com/openshop/productservice/service/ProductService.java`
- **Issue**: No authorization check in `getProductById()` and `getAllProducts()`
- **Risk**: Sellers can view other sellers' product details including pricing strategies
- **Fix**: For sellers, filter products to show only their own products

### 4. Product Service - Missing Product Existence Check Before Update
**Location**: `productservice/src/main/java/com/openshop/productservice/service/ProductService.java`
- **Issue**: Update method checks existence but could be more robust
- **Current**: Only throws generic RuntimeException
- **Fix**: Add proper exception handling and validation

### 5. Cart Service - User Can Access Any User's Cart
**Location**: `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`
- **Issue**: X-User-Id header can be manipulated; no verification against JWT token
- **Line**: All endpoints use `@RequestHeader("X-User-Id")` without validation
- **Risk**: User A can access User B's cart by changing the header
- **Fix**: Validate X-User-Id against JWT token userId claim

### 6. Cart Service - Missing Product Existence Validation
**Location**: `cartservice/src/main/java/com/openshop/cartservice/service/CartService.java`
- **Issue**: Product validation exists but could fail silently
- **Risk**: Adding non-existent products to cart
- **Fix**: Already implemented - validates product before adding

### 7. Cart Service - Missing Cart Item Ownership Validation
**Location**: `cartservice/src/main/java/com/openshop/cartservice/controller/CartController.java`
- **Issue**: `removeItem()` doesn't verify the item belongs to the user's cart
- **Line**: Line 30 - removeItem method
- **Risk**: User can remove items from another user's cart if they know the itemId
- **Fix**: Verify item belongs to user's cart before removal

### 8. Order Service - User Can View Any User's Orders
**Location**: `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`
- **Issue**: X-User-Id header can be manipulated
- **Line**: `getOrdersByUserId()` method at line 39
- **Risk**: User A can view User B's orders by changing the header
- **Fix**: Validate X-User-Id against JWT token userId claim

### 9. Order Service - Missing Order Ownership Validation on Compensation
**Location**: `orderservice/src/main/java/com/openshop/orderservice/controller/OrderController.java`
- **Issue**: External compensation endpoint has no authorization check
- **Line**: `compensateOrder()` method at line 47
- **Risk**: Anyone can trigger compensation for any order
- **Fix**: Add authentication and validate order ownership

### 10. Inventory Service - No Authorization Checks
**Location**: `inventoryservice/src/main/java/com/openshop/inventoryservice/controller/InventoryController.java`
- **Issue**: All inventory operations lack authorization
- **Risk**: Any authenticated user can modify inventory
- **Fix**: Only allow sellers to modify their own product inventory, and system services

### 11. Inventory Service - Missing Product Existence Validation
**Location**: `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryService.java`
- **Issue**: Operations don't verify product exists in product service
- **Risk**: Inventory can be created/modified for non-existent products
- **Fix**: Validate product exists before inventory operations

### 12. User Service - Missing User Existence Check on Delete
**Location**: `userservice/src/main/java/com/openshop/userservice/controller/UserController.java`
- **Issue**: Already checks for user existence before delete (good)
- **Status**: OK - No fix needed

### 13. User Service - User Can Update Any User Profile
**Location**: `userservice/src/main/java/com/openshop/userservice/controller/UserController.java`
- **Issue**: The /me endpoint properly uses authentication
- **Status**: OK - Already secured

### 14. Missing Role-Based Access Control
**Multiple Locations**: All services
- **Issue**: No separation between BUYER and SELLER operations
- **Risk**: Buyers can access seller endpoints and vice versa
- **Fix**: Add role validation on all endpoints

## Summary of Fixes Required

1. ✅ Reduce JWT token validity from 10 hours to 30 minutes
2. ✅ Add seller authorization on product creation with sellerId from JWT
3. ✅ Implement product access control - sellers see only their products
4. ✅ Validate X-User-Id header against JWT token in all services
5. ✅ Add cart item ownership validation before removal
6. ✅ Add order ownership validation
7. ✅ Implement inventory authorization - only product owner can modify
8. ✅ Add product existence validation in inventory operations
9. ✅ Add role-based access control throughout
10. ✅ Secure order compensation endpoint
11. ✅ Add proper exception handling with custom exceptions
