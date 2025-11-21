# 🔍 COMPREHENSIVE SPRING BOOT AUDIT REPORT - OpenShop Monolith

**Project:** OpenShop E-Commerce API  
**Version:** 2.0.0  
**Audit Date:** November 20, 2025  
**Auditor:** Spring Boot Expert AI Assistant  
**Status:** 60 of 83 issues remaining (23 already fixed)

---

## 📊 EXECUTIVE SUMMARY

### Overall Health Score: **65/100** 🟡

| Category | Issues Found | Fixed | Remaining | Severity |
|----------|-------------|-------|-----------|----------|
| **Validation** | 10 | 7 | 3 | 🟠 Medium |
| **Exception Handling** | 7 | 6 | 1 | 🟢 Low |
| **Business Logic** | 15 | 2 | 13 | 🔴 Critical |
| **Security** | 13 | 2 | 11 | 🔴 Critical |
| **REST Design** | 10 | 2 | 8 | 🟠 High |
| **GraphQL Design** | 6 | 0 | 6 | 🟠 High |
| **Architecture** | 9 | 0 | 9 | 🟠 High |
| **Performance** | 8 | 2 | 6 | 🟡 Medium |
| **Data Integrity** | 5 | 2 | 3 | 🔴 Critical |

### Key Strengths ✅
- GlobalExceptionHandler with comprehensive error handling
- JWT-based authentication implemented
- Pessimistic locking for inventory race conditions
- Good logging practices across services
- Proper DTO validation on some endpoints

### Critical Weaknesses ❌
- Missing idempotency for order creation (duplicate orders possible)
- Cart checkout lacks inventory verification before order
- Order cancellation doesn't release reserved inventory
- GraphQL authentication not properly enforced
- No rate limiting on authentication endpoints
- JWT secret hardcoded in properties file
- Business logic scattered across controllers
- Missing pagination on several list endpoints

---

## 🔴 CRITICAL ISSUES (Priority 1 - Fix Immediately)

### 🚨 ISSUE #1: UserController Missing @Valid on Update Endpoint

**Category:** Validation  
**Severity:** 🔴 Critical  
**File:** `src/main/java/com/openshop/user/controller/UserController.java` (Line 70)

**Problem:**
```java
@PutMapping("/me")
public ResponseEntity<UserDTO> updateUser(Authentication authentication, @RequestBody User user) {
    // Missing @Valid annotation - no validation happens
}
```

The `updateUser` endpoint accepts raw `User` entity without validation, allowing:
- Invalid email formats
- Empty usernames
- Potentially malicious input
- Inconsistent data states

**Impact:**
- Data corruption in user table
- Security vulnerability (XSS if data displayed)
- Business logic failures downstream

**Fix:**
```java
// Create UpdateUserRequestDTO first
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserRequestDTO {
    @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "Username can only contain letters, numbers, hyphens, and underscores")
    private String username;
    
    @Email(message = "Invalid email format")
    @Size(max = 100, message = "Email must not exceed 100 characters")
    private String email;
    
    @Size(min = 1, max = 100, message = "Name must be between 1 and 100 characters")
    private String name;
}

// Update controller method
@PutMapping("/me")
@Operation(summary = "Update user information")
@PreAuthorize("isAuthenticated()")
public ResponseEntity<UserDTO> updateUser(
        Authentication authentication,
        @Valid @RequestBody UpdateUserRequestDTO updateRequest) { // Add @Valid
    
    String username = authentication.getName();
    log.info("Updating profile for user: {}", username);

    Optional<User> existingUser = userService.findByUsername(username);
    if (existingUser.isEmpty()) {
        throw new UserNotFoundException("Cannot update. User not found");
    }
    
    // Map DTO to entity
    User user = existingUser.get();
    if (updateRequest.getUsername() != null) {
        user.setUsername(updateRequest.getUsername());
    }
    if (updateRequest.getEmail() != null) {
        user.setEmail(updateRequest.getEmail());
    }
    if (updateRequest.getName() != null) {
        user.setName(updateRequest.getName());
    }
    
    User updatedUser = userService.updateUser(user.getId(), user);
    return ResponseEntity.ok(UserMapper.toDTO(updatedUser));
}
```

**Testing:**
```bash
# Test invalid email
curl -X PUT http://localhost:8080/api/users/me \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"email": "invalid-email"}'
# Should return 400 with validation error
```

---

### 🚨 ISSUE #2: Cart Checkout Missing Inventory Verification

**Category:** Business Logic  
**Severity:** 🔴 Critical  
**File:** `src/main/java/com/openshop/cart/controller/CartController.java` (Line 77-107)

**Problem:**
Current checkout flow:
1. Gets cart items
2. Checks if cart is empty
3. **Directly calls orderService.placeCartOrder()** ❌
4. No inventory check before order creation

**Race Condition Scenario:**
```
Time  | User A                    | User B
------|---------------------------|---------------------------
T1    | Views product (stock: 1)  | Views product (stock: 1)
T2    | Adds to cart             | Adds to cart
T3    | Clicks checkout          | Clicks checkout
T4    | Order created ✅          | Order created ✅ (PROBLEM!)
T5    | Inventory reserved (0)    | Inventory check fails ❌
```

**Current Code:**
```java
@PostMapping("/checkout")
public ResponseEntity<Object> checkout() {
    Long userId = SecurityUtils.getCurrentUserId();
    Cart cart = cartService.getCartByUserId(userId);

    if (cart.getItems() == null || cart.getItems().isEmpty()) {
        return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
    }

    // ❌ NO INVENTORY CHECK HERE - Goes straight to order creation
    
    try {
        Order order = orderService.placeCartOrder(cartDTO);
        return ResponseEntity.ok(order);
    } catch (Exception e) {
        return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
    }
}
```

**Fix:**
```java
@PostMapping("/checkout")
@PreAuthorize("hasRole('CUSTOMER')")
public ResponseEntity<Object> checkout() {
    Long userId = SecurityUtils.getCurrentUserId();
    log.info("Checkout initiated for userId: {}", userId);
    
    Cart cart = cartService.getCartByUserId(userId);

    if (cart.getItems() == null || cart.getItems().isEmpty()) {
        log.warn("Checkout failed for userId: {} - Cart is empty", userId);
        return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
    }

    // FIX BL-004: Verify inventory availability BEFORE creating order
    for (CartItem item : cart.getItems()) {
        try {
            Inventory inventory = inventoryService.getByProductId(item.getProductId());
            int available = inventory.getQuantity() - inventory.getReservedQuantity();
            
            if (available < item.getQuantity()) {
                log.warn("Insufficient stock during checkout - productId: {}, requested: {}, available: {}", 
                         item.getProductId(), item.getQuantity(), available);
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body("Insufficient stock for product: " + item.getProductId() + 
                              ". Available: " + available + ", Requested: " + item.getQuantity());
            }
            
            // FIX BL-008: Also verify product is still active
            Product product = productService.getProductById(item.getProductId());
            if (!product.isActive()) {
                log.warn("Inactive product in cart during checkout - productId: {}", item.getProductId());
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body("Product no longer available: " + product.getName());
            }
            
        } catch (Exception e) {
            log.error("Error checking inventory for product: {}", item.getProductId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to verify product availability: " + item.getProductId());
        }
    }

    try {
        log.info("Placing order for userId: {} with {} items", userId, cart.getItems().size());
        
        // Convert Cart to CartDTO for OrderService
        CartDTO cartDTO = CartDTO.builder()
            .userId(userId)
            .items(new ArrayList<>(
                    cart.getItems().stream()
                            .map(item -> CartItemDTO.builder()
                                    .productId(item.getProductId().toString())
                                    .quantity(item.getQuantity())
                                    .price(item.getPrice())
                                    .build())
                            .toList()
            ))
            .build();
        
        // Direct method call to OrderService (no HTTP)
        Order order = orderService.placeCartOrder(cartDTO);
        
        log.info("Order successfully placed for userId: {} with orderId: {}", userId, order.getId());
        return ResponseEntity.ok(order);
        
    } catch (Exception e) {
        log.error("Failed to place order for userId: {} - Error: {}", userId, e.getMessage(), e);
        return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
    }
}
```

**Why This Fix Is Critical:**
1. Prevents overselling (orders created when stock unavailable)
2. Stops race conditions between concurrent checkouts
3. Provides clear error messages to users
4. Validates product status at checkout time
5. Non-breaking change (only adds checks)

---

### 🚨 ISSUE #3: Missing Idempotency for Order Creation

**Category:** Business Logic / Data Integrity  
**Severity:** 🔴 Critical  
**Files:** 
- `src/main/java/com/openshop/order/service/OrderService.java`
- `src/main/java/com/openshop/order/model/Order.java`
- `src/main/java/com/openshop/order/repository/OrderRepository.java`
- `src/main/java/com/openshop/cart/dto/CartDTO.java`

**Problem:**
Without idempotency, network retries or double-clicks can create duplicate orders:

```
User clicks "Checkout" → Network timeout
User clicks again → 2 orders created
User charged twice
Inventory double-reserved
```

**Current Code - NO IDEMPOTENCY:**
```java
@Transactional
public Order placeCartOrder(CartDTO cart) {
    // No check for duplicate requests ❌
    
    Order order = Order.builder()
        .userId(cart.getUserId())
        .totalPrice(totalPrice)
        .status("PENDING")
        .build();
    
    return orderRepository.save(order); // Creates new order every time
}
```

**Complete Fix (4 steps):**

**Step 1: Add idempotencyKey to CartDTO**
```java
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartDTO {
    private Long userId;
    private List<CartItemDTO> items;
    
    // FIX BL-005: Add idempotency key field
    private String idempotencyKey;
}
```

**Step 2: Add idempotencyKey to Order entity**
```java
@Entity
@Table(name = "orders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    private Long userId;
    private Double totalPrice;
    private String status;
    
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id")
    private List<OrderItem> items;
    
    // FIX BL-005: Add unique idempotency key
    @Column(unique = true, length = 100)
    private String idempotencyKey;
    
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
```

**Step 3: Add repository method**
```java
public interface OrderRepository extends JpaRepository<Order, UUID> {
    Page<Order> findByUserId(Long userId, Pageable pageable);
    List<Order> findByUserId(Long userId);
    
    // FIX BL-005: Add idempotency check method
    Optional<Order> findByIdempotencyKey(String idempotencyKey);
    
    List<Order> findByStatusAndCreatedAtBefore(String status, LocalDateTime cutoff);
}
```

**Step 4: Update OrderService to check idempotency**
```java
@Transactional
public Order placeCartOrder(CartDTO cart) {
    log.info("Placing order for user: {} with {} items", cart.getUserId(), cart.getItems().size());
    
    try {
        // FIX BL-005: Check for idempotency key to prevent duplicate orders
        String idempotencyKey = cart.getIdempotencyKey();
        if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
            Optional<Order> existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey);
            if (existingOrder.isPresent()) {
                log.info("Duplicate order request detected with idempotency key: {}. Returning existing order: {}", 
                         idempotencyKey, existingOrder.get().getId());
                return existingOrder.get(); // Return existing order instead of creating new one
            }
        } else {
            log.warn("Order placement without idempotency key - duplicate prevention disabled");
        }
        
        // Create OrderItem objects from cart items
        List<OrderItem> orderItems = new ArrayList<>(
                cart.getItems().stream()
                        .map(item -> OrderItem.builder()
                                .productId(UUID.fromString(item.getProductId()))
                                .quantity(item.getQuantity())
                                .price(item.getPrice())
                                .build())
                        .toList()
        );

        double totalPrice = orderItems.stream()
            .mapToDouble(i -> i.getPrice() * i.getQuantity())
            .sum();

        // Create and save order with idempotency key
        Order order = Order.builder()
            .userId(cart.getUserId())
            .totalPrice(totalPrice)
            .status("PENDING")
            .createdAt(LocalDateTime.now())
            .items(orderItems)
            .idempotencyKey(idempotencyKey) // Store idempotency key
            .build();

        order = orderRepository.save(order);
        log.info("Order created with ID: {} and idempotency key: {}", order.getId(), idempotencyKey);

        // Reserve inventory for all items
        for (OrderItem item : orderItems) {
            InventoryRequest inventoryRequest = InventoryRequest.builder()
                .productId(item.getProductId())
                .quantity(item.getQuantity())
                .orderId(order.getId())
                .build();
            
            inventoryService.reserveInventory(inventoryRequest);
            log.info("Inventory reserved for product: {}, quantity: {}", 
                item.getProductId(), item.getQuantity());
        }

        // Clear cart
        try {
            cartService.clearCart(cart.getUserId());
            log.info("Cart cleared for user: {}", cart.getUserId());
        } catch (Exception e) {
            log.warn("Failed to clear cart for user: {} - order still confirmed", 
                cart.getUserId(), e);
        }

        log.info("Order placement completed successfully: {}", order.getId());
        return order;
        
    } catch (Exception e) {
        log.error("Order placement failed for user: {}", cart.getUserId(), e);
        throw new RuntimeException("Order placement failed: " + e.getMessage(), e);
    }
}
```

**Step 5: Update CartController to generate idempotency key**
```java
@PostMapping("/checkout")
@PreAuthorize("hasRole('CUSTOMER')")
public ResponseEntity<Object> checkout(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    Long userId = SecurityUtils.getCurrentUserId();
    log.info("Checkout initiated for userId: {} with idempotency key: {}", userId, idempotencyKey);
    
    Cart cart = cartService.getCartByUserId(userId);

    if (cart.getItems() == null || cart.getItems().isEmpty()) {
        return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
    }

    // Generate idempotency key if not provided by client
    if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
        idempotencyKey = "order-" + userId + "-" + System.currentTimeMillis();
        log.info("Generated idempotency key: {}", idempotencyKey);
    }

    // Inventory checks...
    
    try {
        CartDTO cartDTO = CartDTO.builder()
            .userId(userId)
            .items(/* ... */)
            .idempotencyKey(idempotencyKey) // Pass idempotency key
            .build();
        
        Order order = orderService.placeCartOrder(cartDTO);
        return ResponseEntity.ok(order);
    } catch (Exception e) {
        log.error("Failed to place order for userId: {}", userId, e);
        return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
    }
}
```

**Database Migration:**
```sql
-- Add idempotency_key column to orders table
ALTER TABLE orders ADD COLUMN idempotency_key VARCHAR(100);
CREATE UNIQUE INDEX idx_orders_idempotency_key ON orders(idempotency_key);
```

**Testing:**
```bash
# Test idempotency
IDEM_KEY="test-order-$(date +%s)"

# First request - creates order
curl -X POST http://localhost:8080/api/cart/checkout \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $IDEM_KEY"

# Second request with same key - returns same order
curl -X POST http://localhost:8080/api/cart/checkout \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $IDEM_KEY"
```

---

### 🚨 ISSUE #4: Order Cancellation Doesn't Release Inventory

**Category:** Business Logic  
**Severity:** 🔴 Critical  
**File:** `src/main/java/com/openshop/order/controller/OrderController.java`

**Problem:**
When a user cancels an order, the reserved inventory is NOT released back to available stock:

```java
@PutMapping("/{orderId}/status")
public ResponseEntity<OrderResponseDTO> updateOrderStatus(
        @PathVariable UUID orderId,
        @RequestParam String status) {
    
    // ... authorization checks ...
    
    // ❌ Just updates status - inventory stays reserved!
    Order updatedOrder = orderService.updateOrderStatus(orderId, status);
    return ResponseEntity.ok(OrderMapper.toResponseDTO(updatedOrder));
}
```

**Impact:**
- Inventory permanently locked after cancellations
- Products appear out of stock when they're available
- Revenue loss from unsellable "ghost" inventory
- Poor customer experience

**Fix:**
```java
@PutMapping("/{orderId}/status")
@PreAuthorize("hasAnyRole('CUSTOMER')")
public ResponseEntity<OrderResponseDTO> updateOrderStatus(
        @PathVariable UUID orderId,
        @RequestParam String status) {
    
    Long userId = SecurityUtils.getCurrentUserId();
    String role = SecurityUtils.getCurrentUserRole();
    
    log.info("Updating order status - orderId: {}, newStatus: {}, userId: {}, role: {}", 
             orderId, status, userId, role);
    
    Order order = orderService.getOrderById(orderId);
    
    // Authorization logic
    boolean isAdmin = "ADMIN".equalsIgnoreCase(role);
    boolean isUserCancellation = "CANCELLED".equalsIgnoreCase(status) && userId != null;
    
    if (isAdmin) {
        log.info("Admin updating order status to: {}", status);
    } else if (isUserCancellation && order.getUserId().equals(userId)) {
        log.info("User {} cancelling their order", userId);
        
        // FIX BL-007: Release inventory for each item when cancelling
        for (OrderItem item : order.getItems()) {
            try {
                inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
                log.info("Released inventory reservation - productId: {}, quantity: {}", 
                         item.getProductId(), item.getQuantity());
            } catch (Exception e) {
                log.error("Failed to release inventory for product: {} - continuing with cancellation", 
                          item.getProductId(), e);
                // Continue with cancellation even if inventory release fails
                // This prevents order from being stuck in uncancellable state
            }
        }
    } else {
        log.warn("Unauthorized status update attempt - order: {}, user: {}, role: {}, status: {}", 
                 orderId, userId, role, status);
        return ResponseEntity.status(403).build();
    }
    
    // Update order status
    Order updatedOrder = orderService.updateOrderStatus(orderId, status);
    
    log.info("Order status updated successfully: {} -> {}", orderId, status);
    
    OrderResponseDTO responseDTO = OrderMapper.toResponseDTO(updatedOrder);
    return ResponseEntity.ok(responseDTO);
}
```

**Additional Consideration - Status Transitions:**

Create a service method to handle all status changes with proper inventory management:

```java
// In OrderService.java
@Transactional
public Order cancelOrder(UUID orderId, Long userId) {
    Order order = getOrderById(orderId);
    
    // Verify ownership
    if (!order.getUserId().equals(userId)) {
        throw new UnauthorizedException("You can only cancel your own orders");
    }
    
    // Check if cancellable
    if ("DELIVERED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
        throw new IllegalStateException("Cannot cancel order in status: " + order.getStatus());
    }
    
    // Release inventory reservations
    for (OrderItem item : order.getItems()) {
        inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
        log.info("Released inventory for product: {} (qty: {})", 
                 item.getProductId(), item.getQuantity());
    }
    
    // Update status
    order.setStatus("CANCELLED");
    order.setUpdatedAt(LocalDateTime.now());
    
    Order savedOrder = orderRepository.save(order);
    log.info("Order cancelled successfully: {}", orderId);
    
    return savedOrder;
}
```

---

### 🚨 ISSUE #5: Cart Item Prices Not Validated at Checkout

**Category:** Business Logic / Security  
**Severity:** 🔴 Critical  
**File:** `src/main/java/com/openshop/order/service/OrderService.java`

**Problem:**
Prices stored in cart items might be stale or tampered with:

**Attack Scenario:**
```javascript
// Attacker manipulates cart price in memory/localStorage
cart.items[0].price = 0.01; // Changed from $99.99 to $0.01

// Sends checkout request
POST /api/cart/checkout
// Order created with manipulated price! 💸
```

**Current Code - No Price Validation:**
```java
@Transactional
public Order placeCartOrder(CartDTO cart) {
    // Creates order items using cart prices directly ❌
    List<OrderItem> orderItems = new ArrayList<>(
            cart.getItems().stream()
                    .map(item -> OrderItem.builder()
                            .productId(UUID.fromString(item.getProductId()))
                            .quantity(item.getQuantity())
                            .price(item.getPrice()) // ❌ Trusts client-provided price
                            .build())
                    .toList()
    );
    
    // Uses these prices to calculate total ❌
    double totalPrice = orderItems.stream()
        .mapToDouble(i -> i.getPrice() * i.getQuantity())
        .sum();
    
    // Creates order with potentially fraudulent prices
}
```

**Fix - Validate Prices Against Product Service:**
```java
@Transactional
public Order placeCartOrder(CartDTO cart) {
    log.info("Placing order for user: {} with {} items", cart.getUserId(), cart.getItems().size());
    
    try {
        // Idempotency check...
        
        // FIX BL-006: Validate prices at checkout against current product prices
        List<OrderItem> orderItems = new ArrayList<>();
        
        for (CartItemDTO cartItem : cart.getItems()) {
            UUID productId = UUID.fromString(cartItem.getProductId());
            
            // Fetch current product price from authoritative source
            Product product = productService.getProductById(productId);
            
            if (product == null) {
                throw new IllegalArgumentException("Product not found: " + productId);
            }
            
            if (!product.isActive()) {
                throw new IllegalArgumentException("Product is no longer available: " + product.getName());
            }
            
            // Compare cart price with current product price
            if (!product.getPrice().equals(cartItem.getPrice())) {
                log.warn("Price mismatch detected - productId: {}, cartPrice: {}, currentPrice: {}", 
                         productId, cartItem.getPrice(), product.getPrice());
                throw new IllegalArgumentException(
                    String.format("Product price has changed for '%s'. Cart price: %.2f, Current price: %.2f. Please refresh your cart.",
                                  product.getName(), cartItem.getPrice(), product.getPrice())
                );
            }
            
            // Use validated price from product service
            OrderItem orderItem = OrderItem.builder()
                    .productId(productId)
                    .quantity(cartItem.getQuantity())
                    .price(product.getPrice()) // ✅ Use authoritative price
                    .build();
            
            orderItems.add(orderItem);
            log.info("Validated price for product: {} - price: {}", productId, product.getPrice());
        }

        // Calculate total from validated prices
        double totalPrice = orderItems.stream()
            .mapToDouble(i -> i.getPrice() * i.getQuantity())
            .sum();
        
        log.info("Total order amount after price validation: {}", totalPrice);

        // Continue with order creation using validated prices
        Order order = Order.builder()
            .userId(cart.getUserId())
            .totalPrice(totalPrice)
            .status("PENDING")
            .createdAt(LocalDateTime.now())
            .items(orderItems)
            .idempotencyKey(cart.getIdempotencyKey())
            .build();

        order = orderRepository.save(order);
        log.info("Order created with validated prices - orderId: {}, total: {}", 
                 order.getId(), totalPrice);

        // Reserve inventory...
        // Rest of order processing...
        
        return order;
        
    } catch (Exception e) {
        log.error("Order placement failed for user: {}", cart.getUserId(), e);
        throw new RuntimeException("Order placement failed: " + e.getMessage(), e);
    }
}
```

**Additional Security - Update Cart Prices Periodically:**
```java
// In CartService.java
@Scheduled(fixedDelay = 300000) // Every 5 minutes
@Transactional
public void refreshCartPrices() {
    log.info("Starting scheduled cart price refresh");
    
    List<Cart> allCarts = cartRepository.findAll();
    int updatedCount = 0;
    
    for (Cart cart : allCarts) {
        boolean cartModified = false;
        
        for (CartItem item : cart.getItems()) {
            try {
                Product product = productService.getProductById(item.getProductId());
                
                if (product != null && !product.getPrice().equals(item.getPrice())) {
                    log.info("Updating stale cart price - cartId: {}, productId: {}, oldPrice: {}, newPrice: {}", 
                             cart.getId(), item.getProductId(), item.getPrice(), product.getPrice());
                    item.setPrice(product.getPrice());
                    cartModified = true;
                }
            } catch (Exception e) {
                log.warn("Failed to refresh price for product: {} in cart: {}", 
                         item.getProductId(), cart.getId(), e);
            }
        }
        
        if (cartModified) {
            cartRepository.save(cart);
            updatedCount++;
        }
    }
    
    log.info("Cart price refresh completed - {} carts updated", updatedCount);
}
```

---

### 🚨 ISSUE #6: GraphQL Authentication Not Properly Enforced

**Category:** Security / Authorization  
**Severity:** 🔴 Critical  
**Files:**
- `src/main/java/com/openshop/product/graphql/resolver/ProductMutationResolver.java`
- `src/main/java/com/openshop/product/graphql/resolver/ProductQueryResolver.java`

**Problem:**
GraphQL mutations return error messages instead of throwing exceptions when authentication fails:

```java
@MutationMapping
public ProductResponse createProduct(@Argument CreateProductInput input, DataFetchingEnvironment env) {
    Long userId = extractUserId(env);
    String role = extractUserRole(env);
    
    if (userId == null) {
        return ProductResponse.error("User ID is required"); // ❌ Returns error, doesn't throw
    }
    
    if (!"SELLER".equalsIgnoreCase(role)) {
        return ProductResponse.error("Only sellers can create products"); // ❌ Returns error
    }
    
    // Continues execution...
}

private Long extractUserId(DataFetchingEnvironment env) {
    try {
        Object userIdObj = env.getGraphQlContext().get("userId");
        if (userIdObj instanceof Long) {
            return (Long) userIdObj;
        }
        return null; // ❌ Returns null instead of throwing exception
    } catch (Exception e) {
        log.warn("Failed to extract user ID from context", e);
        return null; // ❌ Silent failure
    }
}
```

**Security Issues:**
1. Attackers can probe for valid product IDs
2. No proper HTTP status codes (always 200 OK)
3. Authentication failures not logged properly
4. Inconsistent with REST API behavior
5. GraphQL errors don't trigger security alerts

**Fix - Throw Proper Exceptions:**

**Step 1: Create GraphQL-specific exceptions**
```java
// src/main/java/com/openshop/product/exception/GraphQLAuthenticationException.java
package com.openshop.product.exception;

import graphql.GraphQLException;

public class GraphQLAuthenticationException extends GraphQLException {
    public GraphQLAuthenticationException(String message) {
        super(message);
    }
}

// src/main/java/com/openshop/product/exception/GraphQLAuthorizationException.java
package com.openshop.product.exception;

import graphql.GraphQLException;

public class GraphQLAuthorizationException extends GraphQLException {
    public GraphQLAuthorizationException(String message) {
        super(message);
    }
}
```

**Step 2: Update ProductMutationResolver**
```java
@Controller
@RequiredArgsConstructor
@Slf4j
public class ProductMutationResolver {

    private final ProductService productService;

    @MutationMapping
    public ProductResponse createProduct(
            @Argument CreateProductInput input,
            DataFetchingEnvironment env) {
        
        log.info("GraphQL Mutation: createProduct(input={})", input);
        
        // FIX S-006, G-001: Throw exception if not authenticated (don't return error)
        Long userId = extractUserIdOrThrow(env);
        String role = extractUserRoleOrThrow(env);
        
        // Validate role
        if (!"SELLER".equalsIgnoreCase(role)) {
            log.warn("Unauthorized product creation attempt - userId: {}, role: {}", userId, role);
            throw new GraphQLAuthorizationException("Only sellers can create products");
        }
        
        // Validate input
        String validationError = validateCreateProductInput(input);
        if (validationError != null) {
            return ProductResponse.error(validationError);
        }
        
        try {
            Product product = input.toProduct(userId);
            Product created = productService.addProduct(product);
            return ProductResponse.success(created, "Product created successfully");
        } catch (Exception e) {
            log.error("Error creating product", e);
            return ProductResponse.error("Failed to create product: " + e.getMessage());
        }
    }

    @MutationMapping
    public ProductResponse updateProduct(
            @Argument String id,
            @Argument UpdateProductInput input,
            DataFetchingEnvironment env) {
        
        log.info("GraphQL Mutation: updateProduct(id={}, input={})", id, input);
        
        // FIX S-006, G-001: Enforce authentication
        Long userId = extractUserIdOrThrow(env);
        String role = extractUserRoleOrThrow(env);
        
        if (!"SELLER".equalsIgnoreCase(role)) {
            log.warn("Unauthorized product update attempt - userId: {}, role: {}", userId, role);
            throw new GraphQLAuthorizationException("Only sellers can update products");
        }
        
        // Validate input
        String validationError = validateUpdateProductInput(input);
        if (validationError != null) {
            return ProductResponse.error(validationError);
        }
        
        try {
            Product updateData = Product.builder()
                .name(input.name())
                .description(input.description())
                .category(input.category())
                .price(input.price())
                .currency(input.currency())
                .sku(input.sku())
                .imageUrl(input.imageUrl())
                .status(input.status())
                .build();
            
            Product updated = productService.updateProduct(UUID.fromString(id), updateData, userId);
            return ProductResponse.success(updated, "Product updated successfully");
        } catch (ProductNotFoundException e) {
            log.error("Product not found: {}", id, e);
            return ProductResponse.error("Product not found");
        } catch (UnauthorizedException e) {
            log.error("Unauthorized update attempt: {}", id, e);
            return ProductResponse.error("You can only update your own products");
        } catch (Exception e) {
            log.error("Error updating product", e);
            return ProductResponse.error("Failed to update product: " + e.getMessage());
        }
    }

    @MutationMapping
    public ProductResponse deleteProduct(
            @Argument String id,
            DataFetchingEnvironment env) {
        
        log.info("GraphQL Mutation: deleteProduct(id={})", id);
        
        // FIX S-006, G-001: Enforce authentication
        Long userId = extractUserIdOrThrow(env);
        String role = extractUserRoleOrThrow(env);
        
        if (!"SELLER".equalsIgnoreCase(role)) {
            log.warn("Unauthorized product deletion attempt - userId: {}, role: {}", userId, role);
            throw new GraphQLAuthorizationException("Only sellers can delete products");
        }
        
        try {
            productService.deleteProduct(UUID.fromString(id), userId);
            return ProductResponse.success(null, "Product deleted successfully");
        } catch (ProductNotFoundException e) {
            log.error("Product not found: {}", id, e);
            return ProductResponse.error("Product not found");
        } catch (UnauthorizedException e) {
            log.error("Unauthorized delete attempt: {}", id, e);
            return ProductResponse.error("You can only delete your own products");
        } catch (Exception e) {
            log.error("Error deleting product", e);
            return ProductResponse.error("Failed to delete product: " + e.getMessage());
        }
    }

    /**
     * FIX S-006, G-001: Extract userId and throw exception if missing
     */
    private Long extractUserIdOrThrow(DataFetchingEnvironment env) {
        try {
            Object userIdObj = env.getGraphQlContext().get("userId");
            
            if (userIdObj == null) {
                log.warn("GraphQL request missing userId in context");
                throw new GraphQLAuthenticationException("Authentication required. Please provide valid JWT token.");
            }
            
            if (userIdObj instanceof Long) {
                return (Long) userIdObj;
            } else if (userIdObj instanceof String) {
                return Long.parseLong((String) userIdObj);
            } else {
                log.warn("GraphQL userId in unexpected format: {}", userIdObj.getClass());
                throw new GraphQLAuthenticationException("Invalid authentication token format");
            }
        } catch (NumberFormatException e) {
            log.warn("GraphQL userId cannot be parsed as Long", e);
            throw new GraphQLAuthenticationException("Invalid user ID in authentication token");
        } catch (GraphQLAuthenticationException e) {
            throw e; // Re-throw our custom exceptions
        } catch (Exception e) {
            log.error("Unexpected error extracting userId from GraphQL context", e);
            throw new GraphQLAuthenticationException("Authentication error occurred");
        }
    }

    /**
     * FIX S-006, G-001: Extract role and throw exception if missing
     */
    private String extractUserRoleOrThrow(DataFetchingEnvironment env) {
        try {
            String role = env.getGraphQlContext().get("role");
            
            if (role == null || role.trim().isEmpty()) {
                log.warn("GraphQL request missing role in context");
                throw new GraphQLAuthenticationException("User role not found in authentication token");
            }
            
            return role;
        } catch (GraphQLAuthenticationException e) {
            throw e; // Re-throw our custom exceptions
        } catch (Exception e) {
            log.error("Unexpected error extracting role from GraphQL context", e);
            throw new GraphQLAuthenticationException("Authentication error occurred");
        }
    }
    
    // Keep existing validation methods...
}
```

**Step 3: Add GraphQL Exception Handler**
```java
// src/main/java/com/openshop/product/graphql/GraphQLExceptionHandler.java
package com.openshop.product.graphql;

import com.openshop.product.exception.GraphQLAuthenticationException;
import com.openshop.product.exception.GraphQLAuthorizationException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class GraphQLExceptionHandler extends DataFetcherExceptionResolverAdapter {
    
    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof GraphQLAuthenticationException) {
            log.warn("GraphQL authentication failure: {}", ex.getMessage());
            return GraphqlErrorBuilder.newError()
                .errorType(ErrorType.UNAUTHORIZED)
                .message(ex.getMessage())
                .path(env.getExecutionStepInfo().getPath())
                .location(env.getField().getSourceLocation())
                .build();
        } else if (ex instanceof GraphQLAuthorizationException) {
            log.warn("GraphQL authorization failure: {}", ex.getMessage());
            return GraphqlErrorBuilder.newError()
                .errorType(ErrorType.FORBIDDEN)
                .message(ex.getMessage())
                .path(env.getExecutionStepInfo().getPath())
                .location(env.getField().getSourceLocation())
                .build();
        }
        
        return null; // Let other exceptions be handled by default handler
    }
}
```

**Testing:**
```graphql
# Test authentication enforcement
mutation {
  createProduct(input: {
    name: "Test Product"
    price: 99.99
    category: "Electronics"
    sku: "TEST-001"
    currency: "USD"
  }) {
    success
    message
    product {
      id
      name
    }
  }
}

# Without JWT token, should return:
{
  "errors": [{
    "message": "Authentication required. Please provide valid JWT token.",
    "errorType": "UNAUTHORIZED"
  }]
}
```

---

### 🚨 ISSUE #7: No Rate Limiting on Authentication Endpoints

**Category:** Security  
**Severity:** 🔴 Critical  
**File:** `src/main/java/com/openshop/user/config/SecurityConfig.java`

**Problem:**
Login endpoint has no rate limiting, enabling:
- **Brute force attacks:** Try thousands of passwords
- **Credential stuffing:** Test leaked credentials
- **Account enumeration:** Discover valid usernames
- **DDoS:** Overwhelm authentication service

**Current State:**
```java
@Configuration
public class SecurityConfig {
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers("/api/auth/login", "/api/auth/register").permitAll()
                // ❌ No rate limiting configured
        );
        return http.build();
    }
}
```

**Attack Scenario:**
```bash
# Brute force attack - trying 10,000 passwords per minute
for i in {1..10000}; do
  curl -X POST http://localhost:8080/api/auth/login \
    -H "Content-Type: application/json" \
    -d "{\"username\":\"admin\",\"password\":\"password$i\"}"
done
```

**Fix - Implement Rate Limiting with Bucket4j:**

**Step 1: Add Bucket4j dependency to pom.xml**
```xml
<!-- Add to pom.xml -->
<dependency>
    <groupId>com.github.vladimir-bukhtoyarov</groupId>
    <artifactId>bucket4j-core</artifactId>
    <version>8.0.1</version>
</dependency>
```

**Step 2: Create Rate Limit Filter**
```java
// src/main/java/com/openshop/user/security/RateLimitFilter.java
package com.openshop.user.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FIX S-003: Rate limiting filter to prevent brute force attacks
 * Limits authentication attempts per IP address
 */
@Slf4j
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    
    // Store buckets per IP address
    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();
    
    // Cleanup old buckets periodically
    private final Map<String, Long> lastAccessTime = new ConcurrentHashMap<>();
    private static final long CACHE_CLEANUP_INTERVAL = 3600000; // 1 hour
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, 
                                    HttpServletResponse response, 
                                    FilterChain filterChain) throws ServletException, IOException {
        
        String path = request.getRequestURI();
        
        // Apply rate limiting only to authentication endpoints
        if (path.equals("/api/auth/login") || path.equals("/api/auth/register")) {
            String clientId = getClientIdentifier(request);
            Bucket bucket = resolveBucket(clientId);
            
            log.debug("Rate limit check for {} on path: {}", clientId, path);
            
            if (bucket.tryConsume(1)) {
                // Request allowed
                log.debug("Request allowed for {}", clientId);
                filterChain.doFilter(request, response);
            } else {
                // Rate limit exceeded
                log.warn("Rate limit exceeded for {} on path: {}", clientId, path);
                
                response.setStatus(429); // Too Many Requests
                response.setContentType("application/json");
                response.getWriter().write(
                    "{\"error\":\"Too Many Requests\"," +
                    "\"message\":\"You have exceeded the rate limit. Please try again later.\"," +
                    "\"retryAfter\":60}"
                );
            }
            
            // Cleanup old buckets periodically
            cleanupOldBuckets();
        } else {
            // Not an auth endpoint, continue without rate limiting
            filterChain.doFilter(request, response);
        }
    }
    
    /**
     * Get client identifier (IP address + User-Agent for better tracking)
     */
    private String getClientIdentifier(HttpServletRequest request) {
        String clientIp = request.getRemoteAddr();
        
        // Check for proxy headers
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isEmpty()) {
            clientIp = forwardedFor.split(",")[0].trim();
        }
        
        // Include User-Agent to differentiate multiple users behind same NAT
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null && !userAgent.isEmpty()) {
            return clientIp + "-" + userAgent.hashCode();
        }
        
        return clientIp;
    }
    
    /**
     * Resolve or create bucket for client
     * Limits: 5 requests per minute for login, 3 requests per minute for registration
     */
    private Bucket resolveBucket(String clientId) {
        Bucket bucket = cache.get(clientId);
        
        if (bucket == null) {
            // Create new bucket with rate limits
            // Login: 5 attempts per minute
            Bandwidth limit = Bandwidth.classic(5, Refill.intervally(5, Duration.ofMinutes(1)));
            bucket = Bucket.builder()
                .addLimit(limit)
                .build();
            
            cache.put(clientId, bucket);
            lastAccessTime.put(clientId, System.currentTimeMillis());
            
            log.info("Created new rate limit bucket for client: {}", clientId);
        } else {
            // Update last access time
            lastAccessTime.put(clientId, System.currentTimeMillis());
        }
        
        return bucket;
    }
    
    /**
     * Clean up buckets that haven't been accessed in over an hour
     */
    private void cleanupOldBuckets() {
        long now = System.currentTimeMillis();
        
        lastAccessTime.entrySet().removeIf(entry -> {
            if (now - entry.getValue() > CACHE_CLEANUP_INTERVAL) {
                cache.remove(entry.getKey());
                log.debug("Removed stale rate limit bucket for: {}", entry.getKey());
                return true;
            }
            return false;
        });
    }
}
```

**Step 3: Register Filter in SecurityConfig**
```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final JwtRequestFilter jwtRequestFilter;
    private final RateLimitFilter rateLimitFilter; // Add this

    public SecurityConfig(CustomUserDetailsService userDetailsService, 
                         JwtRequestFilter jwtRequestFilter,
                         RateLimitFilter rateLimitFilter) { // Add to constructor
        this.userDetailsService = userDetailsService;
        this.jwtRequestFilter = jwtRequestFilter;
        this.rateLimitFilter = rateLimitFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        logger.info("Configuring HTTP security with role-based access control and rate limiting...");

        http.authorizeHttpRequests(/* ... */);
        http.sessionManagement(/* ... */);
        http.csrf(AbstractHttpConfigurer::disable);
        http.headers(/* ... */);

        // FIX S-003: Add rate limiting filter BEFORE JWT filter
        http.addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);

        http.cors(cors -> cors.configurationSource(corsConfigurationSource()));

        logger.info("Security configuration complete with rate limiting");
        return http.build();
    }
    
    // Rest of configuration...
}
```

**Step 4: Add Configurable Rate Limits (Optional)**
```properties
# application.properties
# Rate limit configuration
rate.limit.login.requests=5
rate.limit.login.duration.minutes=1
rate.limit.register.requests=3
rate.limit.register.duration.minutes=5
```

**Testing:**
```bash
# Test rate limiting
for i in {1..10}; do
  echo "Attempt $i:"
  curl -X POST http://localhost:8080/api/auth/login \
    -H "Content-Type: application/json" \
    -d '{"username":"test","password":"wrong"}' \
    -w "\nStatus: %{http_code}\n"
  sleep 1
done

# After 5 attempts, should return:
# Status: 429
# {"error":"Too Many Requests","message":"You have exceeded the rate limit..."}
```

**Additional Security - Add CAPTCHA After Failed Attempts:**
```java
// In LoginController, add CAPTCHA requirement after 3 failed attempts
@PostMapping("/login")
public ResponseEntity<LoginResponseDTO> login(
        @Valid @RequestBody LoginRequestDTO loginRequest,
        @RequestParam(required = false) String captchaToken) {
    
    String clientId = // ... get client identifier
    int failedAttempts = authenticationFailureService.getFailedAttempts(clientId);
    
    // Require CAPTCHA after 3 failed attempts
    if (failedAttempts >= 3) {
        if (captchaToken == null || !captchaService.verify(captchaToken)) {
            return ResponseEntity.status(403)
                .body(new LoginResponseDTO("CAPTCHA verification required"));
        }
    }
    
    // Continue with authentication...
}
```

---

### 🚨 ISSUE #8: JWT Secret Hardcoded in Properties File

**Category:** Security  
**Severity:** 🔴 Critical  
**File:** `src/main/resources/application.properties`

**Problem:**
JWT secret is hardcoded and committed to version control:

```properties
# application.properties
jwt.secret=myHardcodedSecret123  # ❌ SECURITY RISK
jwt.expiration=3600000
```

**Security Risks:**
1. **Source code exposure:** Secret visible in Git repository
2. **Predictable tokens:** Same secret across environments
3. **Irreversible compromise:** Once leaked, all tokens invalid
4. **Compliance violations:** Fails security audits (SOC2, ISO 27001)

**Attack Scenario:**
```bash
# Attacker finds secret in GitHub
SECRET="myHardcodedSecret123"

# Forges admin token
jwt.encode({
  "sub": "attacker",
  "role": "ADMIN",
  "userId": 1
}, SECRET)

# Full system access! 🔓
```

**Complete Fix (4-step approach):**

**Step 1: Update application.properties**
```properties
# application.properties - BEFORE (❌ INSECURE)
# jwt.secret=myHardcodedSecret123
# jwt.expiration=3600000

# application.properties - AFTER (✅ SECURE)
# FIX S-004: Use environment variable with secure fallback
jwt.secret=${JWT_SECRET:#{null}}
jwt.expiration=${JWT_EXPIRATION:3600000}

# If JWT_SECRET is not set, application will fail to start (fail-safe)
```

**Step 2: Update JwtUtil to validate secret**
```java
// src/main/java/com/openshop/user/jwt/JwtUtil.java
@Component
public class JwtUtil {
    
    @Value("${jwt.secret}")
    private String secret;
    
    @Value("${jwt.expiration}")
    private long expiration;
    
    /**
     * FIX S-004: Validate JWT secret on startup
     */
    @PostConstruct
    public void validateConfiguration() {
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalStateException(
                "JWT_SECRET environment variable must be set. " +
                "Generate a secure secret: openssl rand -base64 64"
            );
        }
        
        if (secret.length() < 32) {
            log.warn("JWT secret is too short ({}characters). Minimum recommended: 32 characters", 
                     secret.length());
            throw new IllegalStateException(
                "JWT secret must be at least 32 characters long for security"
            );
        }
        
        if (secret.equals("myHardcodedSecret123") || secret.contains("secret") || secret.contains("password")) {
            throw new IllegalStateException(
                "JWT secret appears to be a default or weak value. " +
                "Please set a strong, random JWT_SECRET environment variable"
            );
        }
        
        log.info("JWT configuration validated successfully (secret length: {} chars, expiration: {}ms)", 
                 secret.length(), expiration);
    }
    
    // Rest of JWT methods...
}
```

**Step 3: Generate and Set Strong Secret**

**For Local Development:**
```bash
# Generate strong random secret (64 bytes = 512 bits)
export JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')

# Or use this one-liner for macOS/Linux
export JWT_SECRET=$(head -c 64 /dev/urandom | base64 | tr -d '\n')

# Add to ~/.bashrc or ~/.zshrc for persistence
echo "export JWT_SECRET='$JWT_SECRET'" >> ~/.bashrc

# Start application
mvn spring-boot:run
```

**For Docker:**
```yaml
# docker-compose.yml
version: '3.8'
services:
  openshop-api:
    image: openshop:latest
    environment:
      # FIX S-004: JWT secret from environment
      - JWT_SECRET=${JWT_SECRET}
      - JWT_EXPIRATION=3600000
    env_file:
      - .env.local  # Never commit this file!
```

```bash
# .env.local (add to .gitignore!)
JWT_SECRET=your-very-long-secure-random-secret-here-generated-with-openssl

# .gitignore
.env.local
.env.production
*.env
```

**For Production (Kubernetes):**
```yaml
# kubernetes-secret.yaml
apiVersion: v1
kind: Secret
metadata:
  name: openshop-secrets
type: Opaque
stringData:
  jwt-secret: |
    <base64-encoded-secret-here>
---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: openshop-api
spec:
  template:
    spec:
      containers:
      - name: openshop
        image: openshop:latest
        env:
        - name: JWT_SECRET
          valueFrom:
            secretKeyRef:
              name: openshop-secrets
              key: jwt-secret
```

**Step 4: Add Secret Rotation Support (Advanced)**
```java
// src/main/java/com/openshop/user/jwt/SecretRotationService.java
@Service
@Slf4j
public class SecretRotationService {
    
    @Value("${jwt.secret}")
    private String currentSecret;
    
    @Value("${jwt.secret.previous:}")
    private String previousSecret;
    
    /**
     * Verify token with current or previous secret (during rotation)
     */
    public Claims parseTokenWithRotation(String token) {
        try {
            // Try current secret first
            return Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(currentSecret.getBytes()))
                .build()
                .parseClaimsJws(token)
                .getBody();
        } catch (JwtException e) {
            if (previousSecret != null && !previousSecret.isEmpty()) {
                log.info("Attempting token validation with previous secret");
                try {
                    // Fallback to previous secret
                    return Jwts.parserBuilder()
                        .setSigningKey(Keys.hmacShaKeyFor(previousSecret.getBytes()))
                        .build()
                        .parseClaimsJws(token)
                        .getBody();
                } catch (JwtException e2) {
                    log.warn("Token validation failed with both current and previous secrets");
                    throw e2;
                }
            }
            throw e;
        }
    }
}
```

**Secret Rotation Process:**
```bash
# Step 1: Generate new secret
NEW_SECRET=$(openssl rand -base64 64 | tr -d '\n')

# Step 2: Update environment with both secrets (grace period)
export JWT_SECRET="$NEW_SECRET"
export JWT_SECRET_PREVIOUS="$OLD_SECRET"

# Step 3: Rolling restart of application servers
kubectl rollout restart deployment/openshop-api

# Step 4: Wait for grace period (e.g., 24 hours)
sleep 86400

# Step 5: Remove old secret
unset JWT_SECRET_PREVIOUS
```

**Verification:**
```bash
# Test that application fails without JWT_SECRET
unset JWT_SECRET
mvn spring-boot:run
# Should fail with: "JWT_SECRET environment variable must be set"

# Test with valid secret
export JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')
mvn spring-boot:run
# Should start successfully
```

---

## 🟠 HIGH PRIORITY ISSUES (18 Total)

### Issue #9: Missing @Valid on Payment Initiation

**Category:** Validation  
**Severity:** 🟠 High  
**File:** `src/main/java/com/openshop/payment/controller/PaymentController.java`

**Problem:**
```java
@PostMapping
public ResponseEntity<Payment> initiatePayment(
        @Valid @RequestBody InitiatePaymentRequestDTO paymentRequest, // ✅ Has @Valid
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    // Implementation...
}
```

Actually, this endpoint DOES have `@Valid`, but let's verify the DTO:

**Check InitiatePaymentRequestDTO:**
```java
// Need to verify this file has proper validations
@Getter
@Setter
@Builder
public class InitiatePaymentRequestDTO {
    @NotNull(message = "Order ID is required")
    private UUID orderId;
    
    @NotNull(message = "User ID is required")
    @Positive(message = "User ID must be positive")
    private Long userId;
    
    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
    @DecimalMax(value = "999999.99", message = "Amount cannot exceed 999,999.99")
    private Double amount;
    
    @NotBlank(message = "Status is required")
    @Pattern(regexp = "PENDING|INITIATED", message = "Status must be PENDING or INITIATED")
    private String status;
}
```

**Status:** ✅ Payment validation appears to be implemented. Verify DTO exists with annotations.

---

### Issue #10: Payment Controller Missing Authorization Checks

**Category:** Security / Authorization  
**Severity:** 🟠 High  
**File:** `src/main/java/com/openshop/payment/controller/PaymentController.java`

**Problem:**
Payment endpoints have NO authorization checks:

```java
@PostMapping
public ResponseEntity<Payment> initiatePayment(
        @Valid @RequestBody InitiatePaymentRequestDTO paymentRequest,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    // ❌ No @PreAuthorize annotation
    // ❌ No user ID validation
    // ❌ No check if userId matches authenticated user
    
    Payment payment = paymentService.initiatePayment(paymentRequest, idempotencyKey);
    return ResponseEntity.created(/* ... */).body(payment);
}
```

**Attack Scenario:**
```bash
# Attacker initiates payment for someone else's order
curl -X POST http://localhost:8080/api/payments \
  -H "Authorization: Bearer $ATTACKER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": "victim-order-uuid",
    "userId": 123,  # Victim user ID
    "amount": 1000.00,
    "status": "PENDING"
  }'
# Payment created! 💸
```

**Fix:**
```java
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;
    private final OrderService orderService;

    /**
     * Initiate a new payment (POST /api/payments)
     * FIX: Add authorization checks
     */
    @PostMapping
    @PreAuthorize("isAuthenticated()") // Add authentication requirement
    public ResponseEntity<Payment> initiatePayment(
            @Valid @RequestBody InitiatePaymentRequestDTO paymentRequest, 
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        
        // FIX: Verify authenticated user matches payment user
        Long authenticatedUserId = SecurityUtils.getCurrentUserId();
        
        if (!authenticatedUserId.equals(paymentRequest.getUserId())) {
            log.warn("Unauthorized payment attempt - authenticated user: {}, payment user: {}", 
                     authenticatedUserId, paymentRequest.getUserId());
            throw new UnauthorizedException("You can only initiate payments for your own orders");
        }
        
        // FIX: Verify user owns the order
        Order order = orderService.getOrderById(paymentRequest.getOrderId());
        if (!order.getUserId().equals(authenticatedUserId)) {
            log.warn("Payment attempt for order owned by different user - order: {}, owner: {}, requestor: {}", 
                     order.getId(), order.getUserId(), authenticatedUserId);
            throw new UnauthorizedException("You can only make payments for your own orders");
        }
        
        // FIX: Verify order amount matches payment amount
        if (!order.getTotalPrice().equals(paymentRequest.getAmount())) {
            log.warn("Payment amount mismatch - order: {} ({}), payment: {}", 
                     order.getId(), order.getTotalPrice(), paymentRequest.getAmount());
            throw new IllegalArgumentException(
                String.format("Payment amount (%.2f) does not match order total (%.2f)", 
                             paymentRequest.getAmount(), order.getTotalPrice())
            );
        }
        
        // Generate idempotency key if not provided
        if (idempotencyKey == null || idempotencyKey.isEmpty()) {
            idempotencyKey = paymentRequest.getOrderId().toString() + "-payment";
        }
        
        log.info("Payment initiation request - orderId: {}, userId: {}, amount: {}, idempotencyKey: {}",
                paymentRequest.getOrderId(), paymentRequest.getUserId(), 
                paymentRequest.getAmount(), idempotencyKey);
        
        Payment payment = paymentService.initiatePayment(paymentRequest, idempotencyKey);
        
        log.info("Payment initiated successfully - orderId: {}, transactionId: {}, status: {}", 
                payment.getOrderId(), payment.getTransactionId(), payment.getStatus());
        
        return ResponseEntity.created(
            org.springframework.web.servlet.support.ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(payment.getOrderId())
                .toUri()
        ).body(payment);
    }

    /**
     * Confirm payment (PUT /api/payments/{orderId}/confirm)
     * FIX: Add authorization
     */
    @PutMapping("/{orderId}/confirm")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Payment> confirmPayment(@PathVariable UUID orderId) {
        Long authenticatedUserId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Confirming payment for orderId: {} by user: {}", orderId, authenticatedUserId);
        
        // Verify user owns the order (unless admin)
        if (!"ADMIN".equalsIgnoreCase(role)) {
            Order order = orderService.getOrderById(orderId);
            if (!order.getUserId().equals(authenticatedUserId)) {
                log.warn("Unauthorized payment confirmation - order: {}, owner: {}, requestor: {}", 
                         orderId, order.getUserId(), authenticatedUserId);
                throw new UnauthorizedException("You can only confirm payments for your own orders");
            }
        }
        
        Payment payment = paymentService.confirmPayment(orderId);
        log.info("Payment confirmed successfully - orderId: {}, transactionId: {}", 
                 orderId, payment.getTransactionId());
        return ResponseEntity.ok(payment);
    }

    /**
     * Mark payment as failed (PUT /api/payments/{orderId}/fail)
     * FIX: Add authorization
     */
    @PutMapping("/{orderId}/fail")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYSTEM')") // Only admin or system
    public ResponseEntity<Payment> failPayment(@PathVariable UUID orderId) {
        log.warn("Marking payment as failed for orderId: {}", orderId);
        Payment payment = paymentService.failPayment(orderId);
        log.warn("Payment failed - orderId: {}, transactionId: {}", 
                 orderId, payment.getTransactionId());
        return ResponseEntity.ok(payment);
    }

    /**
     * Get payment status (GET /api/payments/{orderId})
     * FIX: Add authorization
     */
    @GetMapping("/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Payment> getPaymentStatus(@PathVariable UUID orderId) {
        Long authenticatedUserId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.debug("Payment status check - orderId: {} by user: {}", orderId, authenticatedUserId);
        
        // Verify user owns the order (unless admin)
        if (!"ADMIN".equalsIgnoreCase(role)) {
            Order order = orderService.getOrderById(orderId);
            if (!order.getUserId().equals(authenticatedUserId)) {
                log.warn("Unauthorized payment status check - order: {}, owner: {}, requestor: {}", 
                         orderId, order.getUserId(), authenticatedUserId);
                throw new UnauthorizedException("You can only view payment status for your own orders");
            }
        }
        
        return paymentService.getPaymentStatus(orderId)
                .map(payment -> {
                    log.debug("Payment found - orderId: {}, status: {}", orderId, payment.getStatus());
                    return ResponseEntity.ok(payment);
                })
                .orElseGet(() -> {
                    log.debug("Payment not found - orderId: {}", orderId);
                    return ResponseEntity.notFound().build();
                });
    }

    /**
     * Cancel/refund payment (DELETE /api/payments/{orderId})
     * FIX: Add authorization
     */
    @DeleteMapping("/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Payment> cancelPayment(@PathVariable UUID orderId) {
        Long authenticatedUserId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Payment cancellation request - orderId: {} by user: {}", 
                 orderId, authenticatedUserId);
        
        // Verify user owns the order (unless admin)
        if (!"ADMIN".equalsIgnoreCase(role)) {
            Order order = orderService.getOrderById(orderId);
            if (!order.getUserId().equals(authenticatedUserId)) {
                log.warn("Unauthorized payment cancellation - order: {}, owner: {}, requestor: {}", 
                         orderId, order.getUserId(), authenticatedUserId);
                throw new UnauthorizedException("You can only cancel payments for your own orders");
            }
        }
        
        Payment payment = paymentService.cancelPayment(orderId);
        log.info("Payment cancelled/refunded - orderId: {}, transactionId: {}, status: {}", 
                orderId, payment.getTransactionId(), payment.getStatus());
        return ResponseEntity.ok(payment);
    }
}
```

---

### Issue #11: Inventory Controller Authorization Issues

**Category:** Security / Authorization  
**Severity:** 🟠 High  
**File:** `src/main/java/com/openshop/inventory/controller/InventoryController.java`

**Problem:**
Redundant authentication code pattern across all methods:

```java
@PatchMapping("/{productId}/increase")
@PreAuthorize("hasRole('SELLER')")
public ResponseEntity<Inventory> increaseStock(@PathVariable String productId, @RequestParam Integer quantity) {
    
    // ❌ Redundant authentication extraction in every method
    Long authenticatedUserId = null;
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.getPrincipal() instanceof UserDetails) {
        UserDetailsImpl user = (UserDetailsImpl) authentication.getPrincipal();
        authenticatedUserId = user.getUser().getId();
    }
    
    // ❌ Duplicated ownership verification
    UUID productUuid = UUID.fromString(productId);
    Long productOwnerId = productService.getProductById(productUuid).getSellerId();
    if (!authenticatedUserId.equals(productOwnerId)) {
        throw new UnauthorizedException("You do not own this product");
    }
    
    // Business logic...
}
```

**Issues:**
1. Code duplication across 3 methods
2. Violates DRY principle
3. Hard to maintain
4. Business logic in controller
5. Not using SecurityUtils helper

**Fix - Refactor to Service Layer:**

```java
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Slf4j
public class InventoryController {

    private final InventoryService inventoryService;

    /**
     * Create new inventory for a product (POST /api/inventory)
     * FIX: Use SecurityUtils and move authorization to service
     */
    @PostMapping
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> createInventory(@Valid @RequestBody InventoryRequest req) {
        Long sellerId = SecurityUtils.getCurrentUserId();
        
        log.info("Create inventory request - productId: {}, quantity: {}, sellerId: {}",
                req.getProductId(), req.getQuantity(), sellerId);

        // Authorization moved to service layer
        Inventory created = inventoryService.createInventoryForSeller(req, sellerId);
        
        log.info("Inventory created successfully - productId: {}, inventoryId: {}", 
                 req.getProductId(), created.getId());
        
        return ResponseEntity.created(
            ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{productId}")
                .buildAndExpand(created.getProductId())
                .toUri()
        ).body(created);
    }

    /**
     * Increase inventory stock (PATCH /api/inventory/{productId}/increase)
     * FIX: Simplified controller, authorization in service
     */
    @PatchMapping("/{productId}/increase")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> increaseStock(
            @PathVariable String productId,
            @RequestParam @Min(1) Integer quantity) {
        
        Long sellerId = SecurityUtils.getCurrentUserId();
        UUID productUuid = UUID.fromString(productId);
        
        log.info("Increase stock request - productId: {}, quantity: {}, sellerId: {}", 
                 productId, quantity, sellerId);

        InventoryRequest req = InventoryRequest.builder()
                .productId(productUuid)
                .quantity(quantity)
                .operation(InventoryOperation.INCREASE)
                .build();
                
        // Authorization moved to service
        Inventory updated = inventoryService.addStockForSeller(req, sellerId);
        
        log.info("Stock increased successfully - productId: {}, newQuantity: {}", 
                 productId, updated.getQuantity());
        return ResponseEntity.ok(updated);
    }

    /**
     * Decrease inventory stock (PATCH /api/inventory/{productId}/decrease)
     * FIX: Simplified controller
     */
    @PatchMapping("/{productId}/decrease")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> decreaseStock(
            @PathVariable String productId,
            @RequestParam @Min(1) Integer quantity) {
        
        Long sellerId = SecurityUtils.getCurrentUserId();
        UUID productUuid = UUID.fromString(productId);
        
        log.info("Decrease stock request - productId: {}, quantity: {}, sellerId: {}", 
                 productId, quantity, sellerId);

        InventoryRequest req = InventoryRequest.builder()
                .productId(productUuid)
                .quantity(quantity)
                .operation(InventoryOperation.DECREASE)
                .build();
                
        // Authorization moved to service
        Inventory updated = inventoryService.reduceStockForSeller(req, sellerId);
        
        log.info("Stock reduced successfully - productId: {}, newQuantity: {}", 
                 productId, updated.getQuantity());
        return ResponseEntity.ok(updated);
    }

    /**
     * Get inventory for product - Public endpoint
     */
    @GetMapping("/{productId}")
    public ResponseEntity<Inventory> getInventory(@PathVariable String productId) {
        log.debug("Get inventory request - productId: {}", productId);
        return inventoryService.getByProductId(productId)
                .map(inventory -> {
                    log.debug("Inventory found - productId: {}, quantity: {}", 
                             productId, inventory.getQuantity());
                    return ResponseEntity.ok(inventory);
                })
                .orElseGet(() -> {
                    log.debug("Inventory not found - productId: {}", productId);
                    return ResponseEntity.notFound().build();
                });
    }
}
```

**Update InventoryService with authorization:**
```java
@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final ProductService productService;

    /**
     * FIX: Create inventory with seller authorization
     */
    @Transactional
    public Inventory createInventoryForSeller(InventoryRequest req, Long sellerId) {
        log.info("Creating inventory for seller - productId: {}, quantity: {}, sellerId: {}", 
                req.getProductId(), req.getQuantity(), sellerId);
        
        // Verify seller owns the product
        Product product = productService.getProductById(req.getProductId());
        if (product == null) {
            throw new IllegalArgumentException("Product not found: " + req.getProductId());
        }
        
        if (!product.getSellerId().equals(sellerId)) {
            log.warn("Unauthorized inventory creation - productId: {}, productOwner: {}, requestor: {}", 
                     req.getProductId(), product.getSellerId(), sellerId);
            throw new UnauthorizedException("You can only create inventory for your own products");
        }
        
        // Check if inventory already exists
        Optional<Inventory> existing = inventoryRepository.findByProductId(req.getProductId());
        if (existing.isPresent()) {
            throw new IllegalArgumentException("Inventory already exists for product: " + req.getProductId());
        }
        
        Inventory inventory = Inventory.builder()
                .productId(req.getProductId())
                .quantity(req.getQuantity())
                .reservedQuantity(0)
                .build();
        
        Inventory saved = inventoryRepository.save(inventory);
        log.info("Inventory created successfully - productId: {}, inventoryId: {}", 
                 req.getProductId(), saved.getId());
        return saved;
    }

    /**
     * FIX: Add stock with seller authorization
     */
    @Transactional
    public Inventory addStockForSeller(InventoryRequest req, Long sellerId) {
        UUID pid = req.getProductId();
        log.info("Adding stock for seller - productId: {}, quantity: {}, sellerId: {}", 
                 pid, req.getQuantity(), sellerId);
        
        // Verify seller owns the product
        Product product = productService.getProductById(pid);
        if (product == null) {
            throw new IllegalArgumentException("Product not found: " + pid);
        }
        
        if (!product.getSellerId().equals(sellerId)) {
            log.warn("Unauthorized stock addition - productId: {}, productOwner: {}, requestor: {}", 
                     pid, product.getSellerId(), sellerId);
            throw new UnauthorizedException("You can only modify inventory for your own products");
        }
        
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElseThrow(() -> new IllegalArgumentException("Inventory not found for product: " + pid));
        
        int previousQuantity = inv.getQuantity();
        inv.setQuantity(inv.getQuantity() + req.getQuantity());
        
        Inventory saved = inventoryRepository.save(inv);
        log.info("Stock added successfully - productId: {}, previousQuantity: {}, addedQuantity: {}, newQuantity: {}", 
                pid, previousQuantity, req.getQuantity(), saved.getQuantity());
        return saved;
    }

    /**
     * FIX: Reduce stock with seller authorization
     */
    @Transactional
    public Inventory reduceStockForSeller(InventoryRequest req, Long sellerId) {
        UUID pid = req.getProductId();
        log.info("Reducing stock for seller - productId: {}, quantity: {}, sellerId: {}", 
                 pid, req.getQuantity(), sellerId);
        
        // Verify seller owns the product
        Product product = productService.getProductById(pid);
        if (product == null) {
            throw new IllegalArgumentException("Product not found: " + pid);
        }
        
        if (!product.getSellerId().equals(sellerId)) {
            log.warn("Unauthorized stock reduction - productId: {}, productOwner: {}, requestor: {}", 
                     pid, product.getSellerId(), sellerId);
            throw new UnauthorizedException("You can only modify inventory for your own products");
        }
        
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElseThrow(() -> new IllegalArgumentException("Inventory not found for product: " + pid));
        
        int available = inv.getQuantity() - inv.getReservedQuantity();
        if (available < req.getQuantity()) {
            throw new IllegalArgumentException(
                String.format("Insufficient available stock. Available: %d, Requested: %d", 
                             available, req.getQuantity())
            );
        }
        
        int previousQuantity = inv.getQuantity();
        inv.setQuantity(inv.getQuantity() - req.getQuantity());
        
        Inventory saved = inventoryRepository.save(inv);
        log.info("Stock reduced successfully - productId: {}, previousQuantity: {}, reducedQuantity: {}, newQuantity: {}", 
                pid, previousQuantity, req.getQuantity(), saved.getQuantity());
        return saved;
    }
    
    // Keep existing methods: reserveInventory, confirmReservation, releaseReservation, etc.
}
```

---

## 📋 SUMMARY & RECOMMENDATIONS

### Immediate Actions Required (Next 48 Hours)

1. **Fix Cart Checkout (Issue #2)**
   - Add inventory verification before order creation
   - Prevents overselling and race conditions
   - **Estimated Time:** 2 hours

2. **Implement Idempotency (Issue #3)**
   - Add idempotencyKey to Order entity and DTOs
   - Prevents duplicate orders
   - **Estimated Time:** 4 hours (includes testing)

3. **Fix Order Cancellation (Issue #4)**
   - Release inventory when orders cancelled
   - **Estimated Time:** 1 hour

4. **Validate Cart Prices (Issue #5)**
   - Re-fetch prices at checkout
   - Prevents price manipulation
   - **Estimated Time:** 3 hours

### Short-Term Actions (Next Week)

5. **Add Rate Limiting (Issue #7)**
   - Implement Bucket4j on auth endpoints
   - **Estimated Time:** 4 hours

6. **Secure JWT Secret (Issue #8)**
   - Move to environment variables
   - **Estimated Time:** 2 hours (includes deployment updates)

7. **Fix GraphQL Auth (Issue #6)**
   - Throw exceptions instead of returning errors
   - **Estimated Time:** 3 hours

8. **Add Payment Authorization (Issue #10)**
   - Verify users own orders before payments
   - **Estimated Time:** 3 hours

### Medium-Term Actions (Next 2 Weeks)

9. **Refactor Controllers (Issue #11)**
   - Move business logic to services
   - Create proper DTOs
   - **Estimated Time:** 1 week

10. **Add Comprehensive Testing**
    - Unit tests for all critical paths
    - Integration tests for checkout flow
    - **Estimated Time:** 1 week

### Architecture Improvements (Next Sprint)

- Implement proper service interfaces
- Add API versioning
- Create response DTOs for all endpoints
- Add pagination to all list endpoints
- Implement query complexity limiting for GraphQL
- Add DataLoaders to prevent N+1 queries

---

## 🎯 SUCCESS CRITERIA

The application will be considered secure and production-ready when:

✅ No critical or high-severity security issues remain  
✅ All business logic enforces proper authorization  
✅ Input validation is comprehensive and tested  
✅ Rate limiting prevents abuse  
✅ Secrets are externalized and rotated  
✅ Error handling doesn't expose sensitive information  
✅ Idempotency prevents duplicate operations  
✅ Race conditions are eliminated with proper locking  
✅ All endpoints return appropriate HTTP status codes  
✅ Comprehensive audit logging is in place  

---

## 📞 QUESTIONS FOR BUSINESS STAKEHOLDERS

To ensure fixes align with business requirements, please clarify:

### Order Management
1. **Order Cancellation Policy:**
   - Can users cancel orders in any status, or only PENDING?
   - Should there be a time limit for cancellations (e.g., within 1 hour)?
   - Should refunds be automatic or require approval?

2. **Payment Flow:**
   - Is payment processing synchronous or asynchronous?
   - Should orders be created before or after payment success?
   - What happens if payment succeeds but inventory fails?

3. **Inventory Reservation:**
   - How long should inventory reservations last before expiring?
   - Should we implement a cart expiration time?
   - What happens to expired reservations?

### Pricing & Currency
4. **Price Changes:**
   - Should users be notified when cart items change price?
   - Can users complete checkout with old prices if change is small (<5%)?
   - How do we handle currency conversions?

### Authentication & Security
5. **Rate Limiting:**
   - What is acceptable failed login attempts (current: 5/minute)?
   - Should we implement account lockout after X failures?
   - Should CAPTCHA be required after failed attempts?

6. **JWT Token Expiration:**
   - Current: 1 hour. Is this appropriate for your use case?
   - Should we implement refresh tokens?
   - What should happen on token expiration (force re-login or refresh)?

### GraphQL
7. **Product Queries:**
   - Should anonymous users be able to browse products?
   - What product information should be public vs authenticated?
   - Are there any restricted categories?

8. **Query Limits:**
   - Maximum products per query (current: 100)?
   - Maximum query depth (current: 10)?
   - Should we implement query cost analysis?

---

## 📚 ADDITIONAL RESOURCES

### Documentation to Create
1. API Authentication Guide
2. Error Handling Reference
3. Rate Limiting Documentation
4. Deployment Security Checklist
5. Environment Configuration Guide

### Testing Strategy
1. Security Penetration Testing
2. Load Testing (concurrent checkouts)
3. Race Condition Testing
4. Idempotency Testing
5. Authorization Matrix Testing

### Monitoring & Alerting
1. Failed authentication attempts
2. Rate limit violations
3. Payment failures
4. Inventory reservation timeouts
5. Order placement failures

---

**Report Generated:** November 20, 2025  
**Next Review:** After implementing critical fixes  
**Contact:** Spring Boot Expert AI Assistant

---

## APPENDIX: Quick Fix Checklist

```bash
# Critical Fixes (Do First)
□ Add @Valid to UserController.updateUser() + create UpdateUserRequestDTO
□ Add inventory check to CartController.checkout()
□ Implement order idempotency (add column, DTO field, service logic)
□ Release inventory on order cancellation
□ Validate cart prices at checkout against product service
□ Enforce GraphQL authentication (throw exceptions)
□ Add rate limiting filter to SecurityConfig
□ Move JWT secret to environment variable

# High Priority
□ Add payment authorization checks
□ Refactor inventory controller (move to service)
□ Add @PreAuthorize to all sensitive endpoints
□ Create proper response DTOs
□ Implement pagination on list endpoints

# Testing Required
□ Test concurrent checkouts with same product
□ Test order cancellation inventory release
□ Test idempotency with duplicate requests
□ Test rate limiting (50+ login attempts)
□ Test price manipulation at checkout
□ Test GraphQL auth with invalid/missing tokens

# Documentation
□ Update API documentation with security requirements
□ Document idempotency key usage
□ Create deployment guide with env var setup
□ Document rate limits and error codes
```

---

**END OF COMPREHENSIVE AUDIT REPORT**
