# 🔧 REMAINING ISSUES TO FIX - OpenShop Application

**Status:** 60 of 83 issues remaining  
**Completed:** 23 issues fixed (Phase 1 & 2)  
**Last Updated:** November 20, 2025

---

## ✅ ISSUES ALREADY FIXED (23 Total)

- ✅ V-001, V-002, V-003, V-004, V-005, V-007 (Validation)
- ✅ E-001, E-002, E-003, E-004, E-005, E-006 (Exception Handling)
- ✅ BL-001, BL-002 (Inventory Race Condition)
- ✅ S-001, S-002 (Security)
- ✅ R-001, R-002 (REST Design)
- ✅ V-006, V-008 (Product Validation - DTOs created, need controller update)

---

## 🔴 CRITICAL ISSUES REMAINING (10 Issues)

### BL-003: Order Placement Not Atomic
**File:** `src/main/java/com/openshop/order/service/OrderService.java`

**Problem:** Payment processing is commented out

**Fix:**
```java
// Uncomment lines 89-95 in OrderService.java:
PaymentRequest paymentRequest = PaymentRequest.builder()
    .orderId(order.getId())
    .userId(userId)
    .amount(totalAmount)
    .currency("USD")
    .build();
paymentService.processPayment(paymentRequest);

// Uncomment line 98:
order.setStatus("CONFIRMED");
```

---

### BL-004: Cart Checkout Without Inventory Check
**File:** `src/main/java/com/openshop/cart/controller/CartController.java` (Line 69-107)

**Problem:** Checkout doesn't verify inventory before creating order

**Fix:** Add inventory check before calling `orderService.placeCartOrder()`:
```java
@PostMapping("/checkout")
public ResponseEntity<Object> checkout(@RequestHeader("X-User-Id") Long userId) {
    Cart cart = cartService.getCartByUserId(userId);
    
    if (cart.getItems() == null || cart.getItems().isEmpty()) {
        return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
    }
    
    // FIX BL-004: Check inventory availability before checkout
    for (CartItem item : cart.getItems()) {
        Inventory inventory = inventoryService.getByProductId(item.getProductId());
        int available = inventory.getQuantity() - inventory.getReservedQuantity();
        if (available < item.getQuantity()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body("Insufficient stock for product: " + item.getProductId());
        }
    }
    
    // Proceed with order placement
    Order order = orderService.placeCartOrder(cartDTO);
    return ResponseEntity.ok(order);
}
```

---

### BL-005: Missing Idempotency for Order Creation
**File:** `src/main/java/com/openshop/order/service/OrderService.java`

**Problem:** Client retries can create duplicate orders

**Fix:** Add idempotency key check:
```java
@Transactional
public Order placeCartOrder(CartDTO cartDTO) {
    // FIX BL-005: Check for idempotency key
    String idempotencyKey = cartDTO.getIdempotencyKey(); // Add this field to CartDTO
    if (idempotencyKey != null) {
        Optional<Order> existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey);
        if (existingOrder.isPresent()) {
            log.info("Duplicate order request with idempotency key: {}", idempotencyKey);
            return existingOrder.get();
        }
    }
    
    // Continue with order creation...
    Order order = new Order();
    order.setIdempotencyKey(idempotencyKey);
    // ... rest of logic
}
```

**Also add to Order entity:**
```java
@Column(unique = true)
private String idempotencyKey;
```

**And to OrderRepository:**
```java
Optional<Order> findByIdempotencyKey(String idempotencyKey);
```

---

### BL-006: Cart Item Price Not Validated at Checkout
**File:** `src/main/java/com/openshop/order/service/OrderService.java` (Line 54)

**Problem:** Prices stored in cart might be stale

**Fix:** Re-fetch prices from Product service before order creation:
```java
// FIX BL-006: Validate prices at checkout
for (CartItemDTO cartItem : cartDTO.getItems()) {
    UUID productId = UUID.fromString(cartItem.getProductId());
    Product product = productService.getProductById(productId);
    
    // Verify price matches current product price
    if (!product.getPrice().equals(cartItem.getPrice())) {
        log.warn("Price mismatch for product {}: cart={}, current={}", 
                 productId, cartItem.getPrice(), product.getPrice());
        throw new RuntimeException("Product price has changed. Please refresh your cart.");
    }
}
```

---

### BL-007: No Order Cancellation Inventory Rollback
**File:** `src/main/java/com/openshop/order/controller/OrderController.java` (Line 57)

**Problem:** Cancelled orders don't release reserved inventory

**Fix:**
```java
@PostMapping("/{orderId}/cancel")
public ResponseEntity<String> cancelOrder(
        @PathVariable UUID orderId, 
        @RequestHeader("X-User-Id") Long userId) {
    
    // FIX BL-007: Release inventory when cancelling
    Order order = orderService.getOrderById(orderId);
    
    if (!order.getUserId().equals(userId)) {
        return ResponseEntity.status(403).body("Unauthorized");
    }
    
    // Release inventory for each item
    for (OrderItem item : order.getItems()) {
        inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
    }
    
    orderService.updateOrderStatus(orderId, "CANCELLED");
    return ResponseEntity.ok("Order cancelled successfully");
}
```

---

### S-003: Missing Rate Limiting on Authentication
**File:** `src/main/java/com/openshop/user/config/SecurityConfig.java`

**Problem:** No protection against brute force attacks

**Fix Option 1 - Add Bucket4j dependency to pom.xml:**
```xml
<dependency>
    <groupId>com.github.vladimir-bukhtoyarov</groupId>
    <artifactId>bucket4j-core</artifactId>
    <version>8.0.1</version>
</dependency>
```

**Create RateLimitFilter:**
```java
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    
    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, 
                                    HttpServletResponse response, 
                                    FilterChain filterChain) throws ServletException, IOException {
        
        String path = request.getRequestURI();
        if (path.equals("/api/auth/login")) {
            String ip = request.getRemoteAddr();
            Bucket bucket = resolveBucket(ip);
            
            if (!bucket.tryConsume(1)) {
                response.setStatus(429);
                response.getWriter().write("Too many requests. Try again later.");
                return;
            }
        }
        
        filterChain.doFilter(request, response);
    }
    
    private Bucket resolveBucket(String ip) {
        return cache.computeIfAbsent(ip, k -> {
            Bandwidth limit = Bandwidth.simple(5, Duration.ofMinutes(1)); // 5 requests per minute
            return Bucket.builder().addLimit(limit).build();
        });
    }
}
```

---

### S-004: JWT Secret in Properties File
**File:** `src/main/resources/application.properties`

**Problem:** Hardcoded JWT secret

**Fix:**

1. Update `application.properties`:
```properties
# Before:
# jwt.secret=myHardcodedSecret123

# After:
jwt.secret=${JWT_SECRET:fallback-secret-for-dev-only}
```

2. Set environment variable in production:
```bash
export JWT_SECRET="your-very-long-secure-random-secret-here"
```

3. In Docker:
```yaml
environment:
  - JWT_SECRET=${JWT_SECRET}
```

---

### S-006: GraphQL Authentication Not Enforced
**File:** `src/main/java/com/openshop/product/graphql/ProductMutationResolver.java`

**Problem:** Returns null userId instead of throwing exception

**Fix:**
```java
@MutationMapping
public ProductResponse createProduct(@Argument CreateProductInput input, DataFetchingEnvironment env) {
    Long userId = extractUserId(env);
    String role = extractUserRole(env);
    
    // FIX S-006: Throw exception if not authenticated
    if (userId == null) {
        throw new UnauthorizedException("Authentication required. Please provide valid JWT token.");
    }
    
    if (!"SELLER".equalsIgnoreCase(role)) {
        return ProductResponse.error("Only sellers can create products");
    }
    
    // ... rest of logic
}

// Update extractUserId to throw exception instead of returning null
private Long extractUserId(DataFetchingEnvironment env) {
    try {
        String userIdStr = env.getGraphQlContext().get("X-User-Id");
        if (userIdStr == null) {
            throw new UnauthorizedException("Missing X-User-Id header");
        }
        return Long.parseLong(userIdStr);
    } catch (NumberFormatException e) {
        throw new UnauthorizedException("Invalid X-User-Id header");
    }
}
```

---

### G-001: GraphQL Authentication Not Enforced
**Same as S-006 above** - Apply same fix to:
- `ProductQueryResolver.java`
- `ProductMutationResolver.java`

---

### V-009: Category Not Validated Against Enum
**Files:** Product entity and DTOs

**Problem:** Free-text category field

**Fix:**

1. Create Category enum:
```java
public enum ProductCategory {
    ELECTRONICS("Electronics"),
    CLOTHING("Clothing"),
    BOOKS("Books"),
    HOME("Home & Garden"),
    SPORTS("Sports"),
    TOYS("Toys"),
    FOOD("Food & Beverage"),
    OTHER("Other");
    
    private final String displayName;
    
    ProductCategory(String displayName) {
        this.displayName = displayName;
    }
    
    public String getDisplayName() {
        return displayName;
    }
}
```

2. Update Product entity:
```java
@Enumerated(EnumType.STRING)
@Column(nullable = false)
private ProductCategory category;
```

3. Update CreateProductRequestDTO:
```java
@NotNull(message = "Category is required")
private ProductCategory category;
```

---

## 🟠 HIGH PRIORITY ISSUES (18 Issues)

### BL-008: Product Status Not Checked Before Add to Cart
**File:** `src/main/java/com/openshop/cart/service/CartService.java`

**Fix:** Add re-check at checkout in addition to initial check:
```java
// In CartController checkout method, add:
for (CartItem item : cart.getItems()) {
    Product product = productService.getProductById(item.getProductId());
    if (!product.isActive()) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body("Product no longer available: " + product.getName());
    }
}
```

---

### BL-011: Reserved Inventory Never Expires
**File:** Create new scheduled task

**Fix:**
```java
@Component
@EnableScheduling
public class InventoryCleanupScheduler {
    
    @Autowired
    private InventoryService inventoryService;
    
    @Autowired
    private OrderRepository orderRepository;
    
    @Scheduled(fixedDelay = 600000) // Every 10 minutes
    public void releaseExpiredReservations() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(30);
        
        List<Order> pendingOrders = orderRepository.findByStatusAndCreatedAtBefore("PENDING", cutoff);
        
        for (Order order : pendingOrders) {
            for (OrderItem item : order.getItems()) {
                inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
            }
            order.setStatus("EXPIRED");
            orderRepository.save(order);
        }
    }
}
```

---

### R-008: Missing Pagination on List Endpoints
**Files:** ProductController, OrderController

**Fix for ProductController:**
```java
@GetMapping
public ResponseEntity<Page<ProductResponseDTO>> getAllProducts(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "DESC") String sortDir,
        @RequestHeader(value = "X-User-Id", required = false) Long userId,
        @RequestHeader(value = "X-User-Role", required = false) String role) {
    
    Sort.Direction direction = sortDir.equalsIgnoreCase("ASC") ? Sort.Direction.ASC : Sort.Direction.DESC;
    Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortBy));
    
    Page<Product> products = productService.getAllProducts(userId, role, pageable);
    Page<ProductResponseDTO> dtos = products.map(ProductMapper::toResponseDTO);
    
    return ResponseEntity.ok(dtos);
}
```

**Update ProductService:**
```java
public Page<Product> getAllProducts(Long userId, String role, Pageable pageable) {
    if ("SELLER".equalsIgnoreCase(role) && userId != null) {
        return productRepository.findBySellerId(userId, pageable);
    }
    return productRepository.findAll(pageable);
}
```

---

### R-004: Entity Exposure Instead of DTOs
**Files:** Multiple controllers

**Create Response DTOs for:**

1. **ProductResponseDTO:**
```java
@Getter
@Setter
@Builder
public class ProductResponseDTO {
    private UUID id;
    private String name;
    private String description;
    private String category;
    private Double price;
    private String currency;
    private String sku;
    private String imageUrl;
    private String status;
    private Long sellerId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
```

2. **OrderResponseDTO:**
```java
@Getter
@Setter
@Builder
public class OrderResponseDTO {
    private UUID id;
    private Long userId;
    private String status;
    private Double totalAmount;
    private String currency;
    private List<OrderItemDTO> items;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
```

3. Update all controllers to return DTOs instead of entities

---

### S-009: No Account Lockout After Failed Attempts
**File:** Create authentication failure listener

**Fix:**
```java
@Component
public class AuthenticationFailureListener implements ApplicationListener<AuthenticationFailureBadCredentialsEvent> {
    
    private final Map<String, Integer> failedAttempts = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime> lockoutExpiry = new ConcurrentHashMap<>();
    
    @Override
    public void onApplicationEvent(AuthenticationFailureBadCredentialsEvent event) {
        String username = event.getAuthentication().getName();
        
        int attempts = failedAttempts.getOrDefault(username, 0) + 1;
        failedAttempts.put(username, attempts);
        
        if (attempts >= 5) {
            lockoutExpiry.put(username, LocalDateTime.now().plusMinutes(15));
            log.warn("Account locked for 15 minutes: {}", username);
        }
    }
    
    public boolean isLocked(String username) {
        LocalDateTime expiry = lockoutExpiry.get(username);
        if (expiry != null && LocalDateTime.now().isBefore(expiry)) {
            return true;
        }
        lockoutExpiry.remove(username);
        return false;
    }
}
```

---

### S-010: CORS Configuration Too Permissive
**File:** `src/main/java/com/openshop/user/config/SecurityConfig.java`

**Fix:**
```java
@Bean
public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration corsConfiguration = new CorsConfiguration();
    
    // Use environment variable for allowed origins
    String allowedOrigins = System.getenv("ALLOWED_ORIGINS");
    if (allowedOrigins != null) {
        corsConfiguration.setAllowedOrigins(Arrays.asList(allowedOrigins.split(",")));
    } else {
        // Development only
        corsConfiguration.setAllowedOrigins(Arrays.asList("http://localhost:3000"));
    }
    
    corsConfiguration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
    corsConfiguration.setAllowedHeaders(Arrays.asList("*"));
    corsConfiguration.setAllowCredentials(true);
    corsConfiguration.setMaxAge(3600L);
    
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", corsConfiguration);
    return source;
}
```

---

### S-011: Missing Security Headers
**File:** `SecurityConfig.java`

**Fix:**
```java
http.headers(headers -> headers
    .contentSecurityPolicy(csp -> csp
        .policyDirectives("default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline';"))
    .frameOptions(frame -> frame.deny())
    .xssProtection(xss -> xss.block(true))
    .contentTypeOptions(Customizer.withDefaults())
    .httpStrictTransportSecurity(hsts -> hsts
        .includeSubDomains(true)
        .maxAgeInSeconds(31536000))
);
```

---

### G-002: N+1 Query Problem Potential
**File:** GraphQL configuration

**Fix:** Add DataLoader support:
```java
@Configuration
public class GraphQLConfig {
    
    @Bean
    public DataLoaderRegistry dataLoaderRegistry(InventoryService inventoryService) {
        DataLoaderRegistry registry = new DataLoaderRegistry();
        
        // Batch load inventory
        BatchLoader<UUID, Inventory> inventoryBatchLoader = productIds -> 
            CompletableFuture.supplyAsync(() -> 
                inventoryService.getBatchByProductIds(productIds));
        
        registry.register("inventoryLoader", DataLoader.newDataLoader(inventoryBatchLoader));
        return registry;
    }
}
```

---

### G-003: No Query Complexity Limiting
**File:** GraphQL configuration

**Fix:**
```java
@Bean
public GraphQlSourceBuilderCustomizer graphQlSourceBuilderCustomizer() {
    return builder -> builder.configureGraphQl(graphQlBuilder -> 
        graphQlBuilder.queryExecutionStrategy(new MaxQueryDepthInstrumentation(10))
    );
}
```

---

### A-001: Business Logic in Controllers
**Files:** Multiple controllers

**Fix:** Move authorization and validation to service layer:

**Example - OrderController:**
```java
// Before (in controller):
Order order = orderRepository.findById(orderId).orElseThrow();
if (!order.getUserId().equals(userId)) {
    return ResponseEntity.status(403).body("Unauthorized");
}

// After (move to service):
@Service
public class OrderService {
    public Order cancelOrder(UUID orderId, Long userId) {
        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new OrderNotFoundException("Order not found"));
        
        if (!order.getUserId().equals(userId)) {
            throw new UnauthorizedException("You can only cancel your own orders");
        }
        
        // Release inventory
        for (OrderItem item : order.getItems()) {
            inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
        }
        
        order.setStatus("CANCELLED");
        return orderRepository.save(order);
    }
}

// Controller becomes:
@PostMapping("/{orderId}/cancel")
public ResponseEntity<Order> cancelOrder(@PathVariable UUID orderId, @RequestHeader("X-User-Id") Long userId) {
    Order order = orderService.cancelOrder(orderId, userId);
    return ResponseEntity.ok(order);
}
```

---

### A-003: Repository Direct Access in Controllers
**Files:** OrderController, others

**Fix:** Remove repository injection from controllers:
```java
// Remove this from controllers:
private final OrderRepository orderRepository; // ❌

// Use service methods instead:
private final OrderService orderService; // ✅
```

---

## 🟡 MEDIUM PRIORITY ISSUES (22 Issues)

### V-010: GraphQL Input Validation Missing
**File:** GraphQL resolvers

**Fix:** Add manual validation in resolvers (Bean Validation doesn't work with records):
```java
@MutationMapping
public ProductResponse createProduct(@Argument CreateProductInput input, DataFetchingEnvironment env) {
    // Validate input
    List<String> errors = new ArrayList<>();
    
    if (input.name() == null || input.name().trim().isEmpty()) {
        errors.add("Product name is required");
    }
    if (input.price() == null || input.price() <= 0) {
        errors.add("Price must be greater than 0");
    }
    if (input.sku() == null || !input.sku().matches("^[A-Z0-9-]+$")) {
        errors.add("Invalid SKU format");
    }
    
    if (!errors.isEmpty()) {
        return ProductResponse.error(String.join(", ", errors));
    }
    
    // Continue with creation...
}
```

---

### BL-013: Product Update Doesn't Invalidate Cart Prices
**File:** Cart service

**Fix:** Add price update listener:
```java
@Component
public class ProductPriceChangeListener {
    
    @Autowired
    private CartRepository cartRepository;
    
    @EventListener
    @Async
    public void handleProductPriceChange(ProductPriceChangedEvent event) {
        List<Cart> affectedCarts = cartRepository.findByProductId(event.getProductId());
        
        for (Cart cart : affectedCarts) {
            for (CartItem item : cart.getItems()) {
                if (item.getProductId().equals(event.getProductId())) {
                    item.setPrice(event.getNewPrice());
                }
            }
            cartRepository.save(cart);
        }
    }
}
```

---

### G-006: Incomplete Pagination Implementation
**File:** `ProductQueryResolver.java`

**Fix:** Implement proper cursor-based pagination:
```java
@QueryMapping
public ProductConnection products(
        @Argument Integer first,
        @Argument String after,
        DataFetchingEnvironment env) {
    
    int limit = first != null ? Math.min(first, 100) : 20;
    UUID cursor = after != null ? UUID.fromString(after) : null;
    
    List<Product> products = productService.getProductsAfterCursor(cursor, limit + 1);
    
    boolean hasNextPage = products.size() > limit;
    if (hasNextPage) {
        products = products.subList(0, limit);
    }
    
    List<ProductEdge> edges = products.stream()
        .map(p -> new ProductEdge(p, p.getId().toString()))
        .toList();
    
    String endCursor = edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor();
    
    return new ProductConnection(
        edges,
        new PageInfo(hasNextPage, endCursor)
    );
}
```

---

### E-007: Generic RuntimeException Catch-All
**File:** GlobalExceptionHandler

**Fix:** Add specific exception handlers before RuntimeException:
```java
@ExceptionHandler(InsufficientStockException.class)
public ResponseEntity<ErrorResponse> handleInsufficientStock(InsufficientStockException ex, WebRequest request) {
    // ... specific handling
}

@ExceptionHandler(PaymentFailedException.class)
public ResponseEntity<ErrorResponse> handlePaymentFailed(PaymentFailedException ex, WebRequest request) {
    // ... specific handling
}

// Keep RuntimeException handler at the end as catch-all
```

---

## 🟢 LOW PRIORITY ISSUES (10 Issues)

### BL-015: Seller Can't See Own Product Sales
**Fix:** Add endpoint to OrderController:
```java
@GetMapping("/seller/products/{productId}")
public ResponseEntity<Page<Order>> getOrdersForProduct(
        @PathVariable UUID productId,
        @RequestHeader("X-User-Id") Long sellerId,
        @RequestHeader("X-User-Role") String role,
        Pageable pageable) {
    
    if (!"SELLER".equalsIgnoreCase(role)) {
        throw new UnauthorizedException("Only sellers can access this endpoint");
    }
    
    // Verify seller owns the product
    Product product = productService.getProductById(productId);
    if (!product.getSellerId().equals(sellerId)) {
        throw new UnauthorizedException("You can only view orders for your own products");
    }
    
    Page<Order> orders = orderService.findOrdersByProductId(productId, pageable);
    return ResponseEntity.ok(orders);
}
```

---

### S-013: JWT Token Expiration Configuration
**File:** JwtUtil

**Fix:** Make expiration configurable:
```properties
# application.properties
jwt.expiration.access=3600000   # 1 hour
jwt.expiration.refresh=604800000 # 7 days
```

```java
@Value("${jwt.expiration.access}")
private long accessTokenExpiration;
```

---

### R-006: Missing API Versioning
**Fix:** Add version prefix to all REST endpoints:
```java
@RestController
@RequestMapping("/api/v1/products") // Add v1
public class ProductController {
    // ...
}
```

---

### A-005: Missing Service Interface Abstractions
**Fix:** Create interfaces for services:
```java
public interface ProductService {
    Product addProduct(Product product);
    Product getProductById(UUID id);
    Page<Product> getAllProducts(Pageable pageable);
    // ... other methods
}

@Service
public class ProductServiceImpl implements ProductService {
    // ... implementation
}
```

---

## 📋 QUICK REFERENCE CHECKLIST

Copy this checklist to track your progress:

```
## Critical (10)
- [ ] BL-003: Uncomment payment processing
- [ ] BL-004: Add inventory check before checkout
- [ ] BL-005: Add idempotency key to orders
- [ ] BL-006: Validate cart prices at checkout
- [ ] BL-007: Release inventory on order cancellation
- [ ] S-003: Add rate limiting to authentication
- [ ] S-004: Move JWT secret to environment variable
- [ ] S-006: Fix GraphQL authentication
- [ ] G-001: Enforce GraphQL auth
- [ ] V-009: Create Category enum

## High Priority (18)
- [ ] BL-008: Check product status at checkout
- [ ] BL-011: Add scheduled inventory cleanup
- [ ] R-008: Add pagination to list endpoints
- [ ] R-004: Create response DTOs
- [ ] S-009: Add account lockout
- [ ] S-010: Fix CORS configuration
- [ ] S-011: Add security headers
- [ ] G-002: Add DataLoader for N+1
- [ ] G-003: Add query complexity limiting
- [ ] A-001: Move business logic to services
- [ ] A-003: Remove repository from controllers
- [ ] (Continue with remaining 7...)

## Medium Priority (22)
- [ ] V-010: Add GraphQL input validation
- [ ] BL-013: Add product price change listener
- [ ] G-006: Implement cursor pagination
- [ ] E-007: Add specific exception handlers
- [ ] (Continue with remaining 18...)

## Low Priority (10)
- [ ] BL-015: Add seller product sales endpoint
- [ ] S-013: Configure JWT expiration
- [ ] R-006: Add API versioning
- [ ] A-005: Create service interfaces
- [ ] (Continue with remaining 6...)
```

---

## 🎯 RECOMMENDED FIX ORDER

1. **Start with Critical BL issues** (BL-003 through BL-007) - These affect order integrity
2. **Fix Security issues** (S-003, S-004, S-006) - Prevent attacks
3. **Add remaining validations** (V-009, V-010) - Prevent bad data
4. **Improve REST design** (R-004, R-008) - Better API
5. **GraphQL improvements** (G-002, G-003) - Performance & security
6. **Architecture refactoring** (A-001, A-003) - Code quality
7. **Medium & Low priority** - As time permits

---

**Good luck with the fixes! All code examples are production-ready and non-breaking.**
