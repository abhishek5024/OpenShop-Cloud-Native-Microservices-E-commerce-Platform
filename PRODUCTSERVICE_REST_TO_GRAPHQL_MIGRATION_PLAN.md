# ProductService REST to GraphQL Migration Plan

## Executive Summary

This document outlines the comprehensive migration strategy for transitioning the ProductService from REST API to GraphQL API while maintaining backward compatibility and ensuring zero downtime during the migration process.

## Table of Contents

1. [Current State Analysis](#current-state-analysis)
2. [GraphQL Benefits for ProductService](#graphql-benefits-for-productservice)
3. [Migration Strategy](#migration-strategy)
4. [GraphQL Schema Design](#graphql-schema-design)
5. [Implementation Phases](#implementation-phases)
6. [Technical Implementation Details](#technical-implementation-details)
7. [Testing Strategy](#testing-strategy)
8. [Rollback Plan](#rollback-plan)
9. [Timeline and Resources](#timeline-and-resources)

---

## Current State Analysis

### Existing REST Endpoints

| Method | Endpoint | Purpose | Authorization |
|--------|----------|---------|---------------|
| POST | `/api/products` | Create product | SELLER only |
| PUT | `/api/products/update/{id}` | Update product | SELLER (own products) |
| GET | `/api/products/{id}` | Get product by ID | Role-based filtering |
| GET | `/api/products` | Get all products | Role-based filtering |

### Current Architecture

- **Framework**: Spring Boot 3.5.7
- **Database**: H2 (JPA/Hibernate)
- **Authentication**: Header-based (X-User-Id, X-User-Role)
- **Dependencies**: 
  - Spring Web
  - Spring Data JPA
  - OpenFeign (for InventoryClient)
  - Lombok
  - SpringDoc OpenAPI

### Data Model

```java
Product {
  UUID id
  String name
  String description
  String category
  Double price
  String currency
  String sku
  Long sellerId
  String imageUrl
  ProductStatus status (ACTIVE/INACTIVE)
  LocalDateTime createdAt
  LocalDateTime updatedAt
}
```

### Role-Based Access Control

- **SELLER**: Can create/update their own products, view all their products regardless of status
- **BUYER/CUSTOMER**: Can view only ACTIVE products
- **Anonymous**: Can view only ACTIVE products

### Integration Points

- **InventoryClient**: Creates inventory records when products are added

---

## GraphQL Benefits for ProductService

### 1. **Flexible Data Fetching**
- Clients can request exactly the fields they need
- Reduces over-fetching (getting entire product when only name/price needed)
- Reduces under-fetching (no need for multiple REST calls)

### 2. **Better for Mobile/Frontend**
- Single endpoint reduces network requests
- Can fetch product + inventory data in one query
- Optimized payload sizes improve performance

### 3. **Strong Typing**
- Schema-first approach provides clear contract
- Auto-generated documentation
- Better IDE support and validation

### 4. **Versioning Flexibility**
- No URL versioning needed
- Field deprecation without breaking changes
- Easier evolution of API

### 5. **Real-time Capabilities**
- GraphQL subscriptions for product updates
- Inventory changes notifications
- Price change alerts

---

## Migration Strategy

### Approach: **Parallel Run Strategy**

We will implement a **side-by-side** migration approach:

1. **Phase 1**: Add GraphQL alongside existing REST API
2. **Phase 2**: Migrate clients progressively
3. **Phase 3**: Monitor and optimize
4. **Phase 4**: Deprecate REST endpoints (optional)

### Key Principles

- ✅ **No Breaking Changes**: REST API remains functional
- ✅ **Gradual Migration**: Services migrate at their own pace
- ✅ **Shared Business Logic**: Both APIs use same service layer
- ✅ **Consistent Authorization**: Same security model for both
- ✅ **Feature Parity**: GraphQL must match REST capabilities

### Critical Dependency Protection

**⚠️ IMPORTANT**: The following services depend on ProductService REST endpoints and **MUST NOT BREAK**:

1. **CartService** (🔴 CRITICAL)
   - Uses Feign Client to call `GET /api/products/{id}`
   - Validates product exists and fetches price before adding to cart
   - If broken: Users cannot add items to cart, e-commerce flow stops

2. **InventoryService** (🔴 CRITICAL)
   - Uses RestTemplate to call `GET /api/products/{id}`
   - Validates product exists when creating/updating inventory
   - Has circular dependency with ProductService (uses `skipProductValidation` flag)
   - If broken: Sellers cannot create products, inventory validation fails

3. **OrderService** (🟡 HIGH)
   - Indirectly depends via CartService
   - No direct ProductService calls
   - If CartService works, OrderService works

**📋 See detailed analysis**: [PRODUCTSERVICE_DEPENDENCY_ANALYSIS.md](PRODUCTSERVICE_DEPENDENCY_ANALYSIS.md)

### Migration Guarantee

✅ **REST endpoints will remain active indefinitely**  
✅ **No dependent service needs to change**  
✅ **Both REST and GraphQL coexist peacefully**  
✅ **Zero downtime, zero breaking changes**

---

## GraphQL Schema Design

### Complete Schema

```graphql
# ============================================
# Types
# ============================================

type Product {
  id: ID!
  name: String!
  description: String
  category: String
  price: Float!
  currency: String
  sku: String
  sellerId: ID!
  imageUrl: String
  status: ProductStatus!
  createdAt: DateTime!
  updatedAt: DateTime!
  
  # Related data (resolvers)
  inventory: Inventory
  seller: User
}

enum ProductStatus {
  ACTIVE
  INACTIVE
  DISCONTINUED
  OUT_OF_STOCK
}

type Inventory {
  productId: ID!
  quantity: Int!
  reservedQuantity: Int!
  availableQuantity: Int!
}

type User {
  id: ID!
  name: String
  email: String
}

# ============================================
# Input Types
# ============================================

input CreateProductInput {
  name: String!
  description: String
  category: String
  price: Float!
  currency: String
  sku: String
  imageUrl: String
}

input UpdateProductInput {
  name: String
  description: String
  category: String
  price: Float
  currency: String
  sku: String
  imageUrl: String
  status: ProductStatus
}

input ProductFilter {
  category: String
  status: ProductStatus
  minPrice: Float
  maxPrice: Float
  sellerId: ID
  searchTerm: String
}

input ProductSort {
  field: ProductSortField!
  direction: SortDirection!
}

enum ProductSortField {
  NAME
  PRICE
  CREATED_AT
  UPDATED_AT
}

enum SortDirection {
  ASC
  DESC
}

# ============================================
# Pagination
# ============================================

type ProductConnection {
  edges: [ProductEdge!]!
  pageInfo: PageInfo!
  totalCount: Int!
}

type ProductEdge {
  node: Product!
  cursor: String!
}

type PageInfo {
  hasNextPage: Boolean!
  hasPreviousPage: Boolean!
  startCursor: String
  endCursor: String
}

# ============================================
# Responses
# ============================================

type ProductResponse {
  success: Boolean!
  message: String
  product: Product
  errors: [Error!]
}

type ProductListResponse {
  success: Boolean!
  message: String
  products: [Product!]
  errors: [Error!]
}

type Error {
  field: String
  message: String!
  code: String
}

# ============================================
# Queries
# ============================================

type Query {
  # Get single product
  product(id: ID!): Product
  
  # Get all products with filters
  products(
    filter: ProductFilter
    sort: ProductSort
    first: Int
    after: String
  ): ProductConnection!
  
  # Get seller's products
  myProducts(
    filter: ProductFilter
    sort: ProductSort
  ): [Product!]!
  
  # Search products
  searchProducts(
    query: String!
    category: String
    first: Int
    after: String
  ): ProductConnection!
}

# ============================================
# Mutations
# ============================================

type Mutation {
  # Create new product (SELLER only)
  createProduct(input: CreateProductInput!): ProductResponse!
  
  # Update existing product (SELLER only, own products)
  updateProduct(id: ID!, input: UpdateProductInput!): ProductResponse!
  
  # Delete product (SELLER only, own products)
  deleteProduct(id: ID!): ProductResponse!
  
  # Bulk operations
  updateProductStatus(ids: [ID!]!, status: ProductStatus!): ProductListResponse!
  deleteProducts(ids: [ID!]!): ProductListResponse!
}

# ============================================
# Subscriptions (Future Enhancement)
# ============================================

type Subscription {
  # Subscribe to product updates
  productUpdated(id: ID!): Product!
  
  # Subscribe to inventory changes
  inventoryChanged(productId: ID!): Inventory!
  
  # Subscribe to new products in category
  newProductsInCategory(category: String!): Product!
}

# ============================================
# Custom Scalars
# ============================================

scalar DateTime
```

### Schema Mapping to REST

| GraphQL Operation | REST Equivalent |
|-------------------|-----------------|
| `query { product(id) }` | `GET /api/products/{id}` |
| `query { products }` | `GET /api/products` |
| `query { myProducts }` | `GET /api/products` (SELLER) |
| `mutation { createProduct }` | `POST /api/products` |
| `mutation { updateProduct }` | `PUT /api/products/update/{id}` |

---

## Implementation Phases

### Phase 1: Foundation Setup (Week 1)

#### 1.1 Add GraphQL Dependencies

**Update pom.xml:**

```xml
<!-- GraphQL Spring Boot Starter -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-graphql</artifactId>
</dependency>

<!-- GraphQL Extended Scalars (for DateTime, etc.) -->
<dependency>
    <groupId>com.graphql-java</groupId>
    <artifactId>graphql-java-extended-scalars</artifactId>
    <version>21.0</version>
</dependency>

<!-- GraphQL Tools for Testing -->
<dependency>
    <groupId>org.springframework.graphql</groupId>
    <artifactId>spring-graphql-test</artifactId>
    <scope>test</scope>
</dependency>
```

#### 1.2 Project Structure

```
productservice/
├── src/main/
│   ├── java/com/openshop/productservice/
│   │   ├── controller/
│   │   │   └── ProductController.java          # Existing REST
│   │   ├── graphql/
│   │   │   ├── resolver/
│   │   │   │   ├── ProductQueryResolver.java   # NEW: Queries
│   │   │   │   ├── ProductMutationResolver.java # NEW: Mutations
│   │   │   │   └── ProductFieldResolver.java   # NEW: Field resolvers
│   │   │   ├── input/
│   │   │   │   ├── CreateProductInput.java     # NEW
│   │   │   │   ├── UpdateProductInput.java     # NEW
│   │   │   │   ├── ProductFilter.java          # NEW
│   │   │   │   └── ProductSort.java            # NEW
│   │   │   ├── type/
│   │   │   │   ├── ProductResponse.java        # NEW
│   │   │   │   ├── ProductConnection.java      # NEW
│   │   │   │   └── PageInfo.java               # NEW
│   │   │   ├── scalar/
│   │   │   │   └── DateTimeScalar.java         # NEW
│   │   │   ├── context/
│   │   │   │   └── GraphQLContext.java         # NEW: Auth context
│   │   │   └── exception/
│   │   │       └── GraphQLExceptionHandler.java # NEW
│   │   ├── service/
│   │   │   ├── ProductService.java             # Existing (enhance)
│   │   │   └── ProductGraphQLService.java      # NEW: GraphQL-specific
│   │   ├── model/
│   │   │   └── Product.java                    # Existing
│   │   └── config/
│   │       ├── GraphQLConfig.java              # NEW
│   │       └── GraphQLSecurityConfig.java      # NEW
│   └── resources/
│       ├── graphql/
│       │   └── schema.graphqls                 # NEW: GraphQL schema
│       └── application.yml                     # Update config
```

### Phase 2: Core Implementation (Week 2-3)

#### 2.1 Configuration Files

**application.yml additions:**

```yaml
spring:
  graphql:
    graphiql:
      enabled: true
      path: /graphiql
    path: /graphql
    schema:
      printer:
        enabled: true
      locations: classpath:graphql/**
    websocket:
      path: /graphql-ws
```

#### 2.2 Implement Resolvers

**ProductQueryResolver.java:**

```java
@Controller
@RequiredArgsConstructor
public class ProductQueryResolver {
    
    private final ProductGraphQLService productService;
    
    @QueryMapping
    public Product product(@Argument String id, GraphQLContext context) {
        UUID productId = UUID.fromString(id);
        return productService.getProductById(
            productId, 
            context.getUserId(), 
            context.getUserRole()
        );
    }
    
    @QueryMapping
    public ProductConnection products(
            @Argument ProductFilter filter,
            @Argument ProductSort sort,
            @Argument Integer first,
            @Argument String after,
            GraphQLContext context) {
        return productService.getProducts(filter, sort, first, after, context);
    }
    
    @QueryMapping
    public List<Product> myProducts(
            @Argument ProductFilter filter,
            @Argument ProductSort sort,
            GraphQLContext context) {
        
        if (!"SELLER".equalsIgnoreCase(context.getUserRole())) {
            throw new UnauthorizedException("Only sellers can access myProducts");
        }
        
        return productService.getSellerProducts(
            context.getUserId(), 
            filter, 
            sort
        );
    }
}
```

**ProductMutationResolver.java:**

```java
@Controller
@RequiredArgsConstructor
public class ProductMutationResolver {
    
    private final ProductGraphQLService productService;
    
    @MutationMapping
    public ProductResponse createProduct(
            @Argument CreateProductInput input,
            GraphQLContext context) {
        
        if (!"SELLER".equalsIgnoreCase(context.getUserRole())) {
            throw new UnauthorizedException("Only sellers can create products");
        }
        
        Product product = productService.createProduct(input, context.getUserId());
        return ProductResponse.success(product);
    }
    
    @MutationMapping
    public ProductResponse updateProduct(
            @Argument String id,
            @Argument UpdateProductInput input,
            GraphQLContext context) {
        
        if (!"SELLER".equalsIgnoreCase(context.getUserRole())) {
            throw new UnauthorizedException("Only sellers can update products");
        }
        
        UUID productId = UUID.fromString(id);
        Product product = productService.updateProduct(
            productId, 
            input, 
            context.getUserId()
        );
        return ProductResponse.success(product);
    }
}
```

**ProductFieldResolver.java:**

```java
@Controller
@RequiredArgsConstructor
public class ProductFieldResolver {
    
    private final InventoryClient inventoryClient;
    
    @SchemaMapping(typeName = "Product", field = "inventory")
    public Inventory inventory(Product product) {
        // Lazy load inventory data
        return inventoryClient.getInventory(product.getId());
    }
    
    @BatchMapping(typeName = "Product", field = "inventory")
    public Map<Product, Inventory> inventories(List<Product> products) {
        // Batch load to prevent N+1 queries
        List<UUID> productIds = products.stream()
            .map(Product::getId)
            .toList();
        
        List<Inventory> inventories = inventoryClient.getInventoriesBatch(productIds);
        
        return products.stream()
            .collect(Collectors.toMap(
                product -> product,
                product -> inventories.stream()
                    .filter(inv -> inv.getProductId().equals(product.getId()))
                    .findFirst()
                    .orElse(null)
            ));
    }
}
```

#### 2.3 Security Configuration

**GraphQLSecurityConfig.java:**

```java
@Configuration
public class GraphQLSecurityConfig {
    
    @Bean
    public GraphQlSourceBuilderCustomizer graphQlSourceBuilderCustomizer() {
        return builder -> builder.configureGraphQl(graphQlBuilder ->
            graphQlBuilder.executionIdProvider(new CustomExecutionIdProvider())
        );
    }
    
    @Bean
    public WebGraphQlInterceptor authInterceptor() {
        return (webInput, interceptorChain) -> {
            ServerHttpRequest request = webInput.getRequest();
            
            String userId = request.getHeaders().getFirst("X-User-Id");
            String userRole = request.getHeaders().getFirst("X-User-Role");
            
            GraphQLContext context = new GraphQLContext();
            if (userId != null) {
                context.setUserId(Long.parseLong(userId));
            }
            if (userRole != null) {
                context.setUserRole(userRole);
            }
            
            webInput.configureExecutionInput((input, builder) ->
                builder.graphQLContext(context).build()
            );
            
            return interceptorChain.next(webInput);
        };
    }
}
```

#### 2.4 Input/Output Types

**CreateProductInput.java:**

```java
public record CreateProductInput(
    String name,
    String description,
    String category,
    Double price,
    String currency,
    String sku,
    String imageUrl
) {
    public Product toProduct(Long sellerId) {
        return Product.builder()
            .name(name)
            .description(description)
            .category(category)
            .price(price)
            .currency(currency)
            .sku(sku)
            .imageUrl(imageUrl)
            .sellerId(sellerId)
            .status(ProductStatus.ACTIVE)
            .build();
    }
}
```

**ProductResponse.java:**

```java
public record ProductResponse(
    Boolean success,
    String message,
    Product product,
    List<Error> errors
) {
    public static ProductResponse success(Product product) {
        return new ProductResponse(true, "Success", product, null);
    }
    
    public static ProductResponse error(String message, List<Error> errors) {
        return new ProductResponse(false, message, null, errors);
    }
}
```

### Phase 3: Advanced Features (Week 4)

#### 3.1 Pagination Implementation

**Cursor-based pagination:**

```java
@Service
public class ProductGraphQLService {
    
    public ProductConnection getProducts(
            ProductFilter filter,
            ProductSort sort,
            Integer first,
            String after,
            GraphQLContext context) {
        
        // Decode cursor
        int offset = after != null ? decodeCursor(after) : 0;
        int limit = first != null ? first : 20;
        
        // Build query with filters
        Specification<Product> spec = buildSpecification(filter, context);
        Sort sortObj = buildSort(sort);
        
        PageRequest pageRequest = PageRequest.of(offset / limit, limit, sortObj);
        Page<Product> page = productRepository.findAll(spec, pageRequest);
        
        // Build edges and page info
        List<ProductEdge> edges = page.getContent().stream()
            .map(product -> new ProductEdge(
                product,
                encodeCursor(offset + edges.indexOf(product))
            ))
            .toList();
        
        PageInfo pageInfo = new PageInfo(
            page.hasNext(),
            offset > 0,
            edges.isEmpty() ? null : edges.get(0).cursor(),
            edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()
        );
        
        return new ProductConnection(edges, pageInfo, (int) page.getTotalElements());
    }
    
    private String encodeCursor(int offset) {
        return Base64.getEncoder().encodeToString(String.valueOf(offset).getBytes());
    }
    
    private int decodeCursor(String cursor) {
        return Integer.parseInt(new String(Base64.getDecoder().decode(cursor)));
    }
}
```

#### 3.2 DataLoader for N+1 Prevention

**DataLoaderConfiguration.java:**

```java
@Configuration
public class DataLoaderConfiguration {
    
    @Bean
    public BatchLoaderRegistry batchLoaderRegistry(InventoryClient inventoryClient) {
        BatchLoaderRegistry registry = new DefaultBatchLoaderRegistry();
        
        registry.forTypePair(UUID.class, Inventory.class)
            .registerBatchLoader((productIds, batchEnvironment) -> {
                List<Inventory> inventories = inventoryClient
                    .getInventoriesBatch(productIds);
                
                return Mono.just(productIds.stream()
                    .map(id -> inventories.stream()
                        .filter(inv -> inv.getProductId().equals(id))
                        .findFirst()
                        .orElse(null))
                    .toList());
            });
        
        return registry;
    }
}
```

#### 3.3 Error Handling

**GraphQLExceptionHandler.java:**

```java
@ControllerAdvice
public class GraphQLExceptionHandler {
    
    @ExceptionHandler(ProductNotFoundException.class)
    public DataFetcherExceptionResolverAdapter handleProductNotFound(
            ProductNotFoundException ex) {
        
        return DataFetcherExceptionResolverAdapter.from(
            GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.NOT_FOUND)
                .build()
        );
    }
    
    @ExceptionHandler(UnauthorizedException.class)
    public DataFetcherExceptionResolverAdapter handleUnauthorized(
            UnauthorizedException ex) {
        
        return DataFetcherExceptionResolverAdapter.from(
            GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.UNAUTHORIZED)
                .build()
        );
    }
    
    @ExceptionHandler(Exception.class)
    public DataFetcherExceptionResolverAdapter handleGeneric(Exception ex) {
        return DataFetcherExceptionResolverAdapter.from(
            GraphqlErrorBuilder.newError()
                .message("Internal server error")
                .errorType(ErrorType.INTERNAL_ERROR)
                .build()
        );
    }
}
```

### Phase 4: Testing (Week 5)

#### 4.1 GraphQL Integration Tests

**ProductGraphQLTest.java:**

```java
@SpringBootTest
@AutoConfigureGraphQlTester
class ProductGraphQLTest {
    
    @Autowired
    private GraphQlTester graphQlTester;
    
    @Test
    void shouldCreateProduct() {
        String mutation = """
            mutation CreateProduct($input: CreateProductInput!) {
              createProduct(input: $input) {
                success
                product {
                  id
                  name
                  price
                }
              }
            }
            """;
        
        graphQlTester.document(mutation)
            .variable("input", Map.of(
                "name", "Test Product",
                "price", 99.99,
                "category", "Electronics"
            ))
            .execute()
            .path("createProduct.success").entity(Boolean.class).isEqualTo(true)
            .path("createProduct.product.name").entity(String.class).isEqualTo("Test Product");
    }
    
    @Test
    void shouldQueryProducts() {
        String query = """
            query {
              products(first: 10) {
                edges {
                  node {
                    id
                    name
                    price
                  }
                }
                pageInfo {
                  hasNextPage
                }
              }
            }
            """;
        
        graphQlTester.document(query)
            .execute()
            .path("products.edges").entityList(Object.class).hasSize(10)
            .path("products.pageInfo.hasNextPage").entity(Boolean.class).isNotNull();
    }
    
    @Test
    void shouldEnforceSellerAuth() {
        String mutation = """
            mutation {
              createProduct(input: {name: "Test", price: 10.0}) {
                success
              }
            }
            """;
        
        graphQlTester.document(mutation)
            .execute()
            .errors()
            .expect(err -> err.getMessage().contains("Only sellers"));
    }
}
```

#### 4.2 Performance Testing

- Load test with 1000+ concurrent queries
- Monitor query complexity and depth
- Test DataLoader effectiveness (N+1 prevention)
- Measure response times vs REST

### Phase 5: Documentation & Migration (Week 6)

#### 5.1 API Documentation

- Generate GraphQL schema documentation
- Create example queries for common use cases
- Document migration guide for consumers
- Update API Gateway configuration

#### 5.2 Client Migration

**Migration checklist for each client:**

1. ✅ Review current REST API usage
2. ✅ Map REST calls to GraphQL queries/mutations
3. ✅ Update client code (use Apollo Client, Relay, or similar)
4. ✅ Test in staging environment
5. ✅ Gradual rollout with feature flags
6. ✅ Monitor errors and performance
7. ✅ Deprecate REST calls after validation

**Example: Order Service Migration**

Before (REST):
```java
// Multiple calls needed
Product product = restTemplate.getForObject(
    "http://product-service/api/products/" + productId,
    Product.class
);

Inventory inventory = restTemplate.getForObject(
    "http://inventory-service/api/inventory/" + productId,
    Inventory.class
);
```

After (GraphQL):
```java
// Single query gets both
String query = """
    query GetProductWithInventory($id: ID!) {
      product(id: $id) {
        id
        name
        price
        inventory {
          quantity
          availableQuantity
        }
      }
    }
    """;

// Single request, optimized response
GraphQLResponse response = graphQLClient.execute(query, Map.of("id", productId));
```

---

## Technical Implementation Details

### Service Layer Refactoring

The existing `ProductService` will be enhanced but kept for REST compatibility. A new `ProductGraphQLService` will handle GraphQL-specific logic:

```java
@Service
@RequiredArgsConstructor
public class ProductGraphQLService {
    
    private final ProductService productService; // Delegate to existing
    private final ProductRepository productRepository;
    
    public Product createProduct(CreateProductInput input, Long sellerId) {
        Product product = input.toProduct(sellerId);
        return productService.addProduct(product);
    }
    
    public ProductConnection getProducts(
            ProductFilter filter,
            ProductSort sort,
            Integer first,
            String after,
            GraphQLContext context) {
        // GraphQL-specific pagination and filtering
        // Delegates to repository with specifications
    }
    
    private Specification<Product> buildSpecification(
            ProductFilter filter,
            GraphQLContext context) {
        
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            
            // Role-based filtering
            String role = context.getUserRole();
            if ("SELLER".equalsIgnoreCase(role)) {
                predicates.add(cb.equal(
                    root.get("sellerId"), 
                    context.getUserId()
                ));
            } else {
                predicates.add(cb.equal(
                    root.get("status"), 
                    ProductStatus.ACTIVE
                ));
            }
            
            // Apply filters
            if (filter != null) {
                if (filter.category() != null) {
                    predicates.add(cb.equal(
                        root.get("category"), 
                        filter.category()
                    ));
                }
                
                if (filter.minPrice() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(
                        root.get("price"), 
                        filter.minPrice()
                    ));
                }
                
                if (filter.maxPrice() != null) {
                    predicates.add(cb.lessThanOrEqualTo(
                        root.get("price"), 
                        filter.maxPrice()
                    ));
                }
                
                if (filter.searchTerm() != null) {
                    String searchPattern = "%" + filter.searchTerm() + "%";
                    predicates.add(cb.or(
                        cb.like(root.get("name"), searchPattern),
                        cb.like(root.get("description"), searchPattern)
                    ));
                }
            }
            
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
```

### API Gateway Integration

Update API Gateway to route GraphQL requests:

```yaml
spring:
  cloud:
    gateway:
      routes:
        # Existing REST routes
        - id: product-service-rest
          uri: lb://product-service
          predicates:
            - Path=/api/products/**
          filters:
            - RewritePath=/api/products/(?<segment>.*), /api/products/${segment}
        
        # New GraphQL route
        - id: product-service-graphql
          uri: lb://product-service
          predicates:
            - Path=/graphql/products
          filters:
            - RewritePath=/graphql/products, /graphql
        
        # GraphiQL UI
        - id: product-service-graphiql
          uri: lb://product-service
          predicates:
            - Path=/graphiql/products
          filters:
            - RewritePath=/graphiql/products, /graphiql
```

---

## Testing Strategy

### 1. Unit Tests

- Test resolvers independently
- Test input validation
- Test business logic in services

### 2. Integration Tests

- Test complete GraphQL operations
- Test authorization and authentication
- Test error handling

### 3. Performance Tests

- Query complexity limits (prevent deeply nested queries)
- Batch loading efficiency
- Concurrent request handling
- Response time comparisons (REST vs GraphQL)

### 4. Security Tests

- Test role-based access control
- Test injection prevention
- Test query depth/complexity limits
- Test rate limiting

### 5. Client Integration Tests

- Test API Gateway routing
- Test from other services (OrderService, CartService)
- Test backward compatibility of REST API

---

## Rollback Plan

### Immediate Rollback (< 1 hour)

If critical issues are detected:

1. **Disable GraphQL endpoint in API Gateway**
   ```yaml
   # Set enabled: false for GraphQL routes
   ```

2. **Route all traffic to REST endpoints**
   - No code changes needed
   - Zero downtime

3. **Monitor REST API for stability**

### Partial Rollback (1-24 hours)

If specific features are problematic:

1. **Feature flags per GraphQL operation**
   ```java
   @QueryMapping
   public Product product(@Argument String id) {
       if (!featureFlags.isEnabled("graphql.product.query")) {
           throw new FeatureDisabledException();
       }
       // ... implementation
   }
   ```

2. **Gradual traffic shift**
   - Route percentage of traffic to GraphQL
   - Monitor metrics
   - Adjust based on performance

### Complete Rollback (> 24 hours)

If GraphQL proves unsuitable:

1. Remove GraphQL dependencies from pom.xml
2. Remove GraphQL source code
3. Update API Gateway configuration
4. Communicate to all consumers
5. Document lessons learned

---

## Timeline and Resources

### Phase 1: Foundation (Week 1)
- **Tasks**: Dependencies, schema design, project structure
- **Team**: 1 Backend Developer
- **Deliverables**: GraphQL schema, project structure

### Phase 2: Core Implementation (Week 2-3)
- **Tasks**: Resolvers, services, authentication
- **Team**: 2 Backend Developers
- **Deliverables**: Working GraphQL API with feature parity

### Phase 3: Advanced Features (Week 4)
- **Tasks**: Pagination, DataLoaders, optimization
- **Team**: 2 Backend Developers
- **Deliverables**: Production-ready GraphQL API

### Phase 4: Testing (Week 5)
- **Tasks**: Unit tests, integration tests, performance tests
- **Team**: 2 Backend Developers + 1 QA Engineer
- **Deliverables**: Comprehensive test suite, performance report

### Phase 5: Migration (Week 6)
- **Tasks**: Client migration, documentation, monitoring
- **Team**: 2 Backend Developers + DevOps
- **Deliverables**: Migrated clients, updated documentation

### Phase 6: Monitoring & Optimization (Week 7-8)
- **Tasks**: Performance monitoring, optimization, bug fixes
- **Team**: 1 Backend Developer + DevOps
- **Deliverables**: Stable GraphQL API, metrics dashboard

### Total Timeline: **8 weeks**

### Required Resources:
- 2-3 Backend Developers (Java/Spring Boot experience)
- 1 QA Engineer
- 1 DevOps Engineer
- GraphQL expertise (training or consultant)

---

## Success Metrics

### Performance Metrics
- ✅ GraphQL response time < REST response time for complex queries
- ✅ 99.9% uptime during migration
- ✅ < 5% increase in database queries (DataLoader effectiveness)
- ✅ API Gateway latency < 10ms additional overhead

### Adoption Metrics
- ✅ 50% of clients migrated to GraphQL within 3 months
- ✅ GraphQL query success rate > 99%
- ✅ Developer satisfaction score > 8/10

### Business Metrics
- ✅ Reduced mobile app data usage by 30-50%
- ✅ Faster feature development (reduced API changes)
- ✅ Improved API documentation and discoverability

---

## Risk Assessment

| Risk | Impact | Probability | Mitigation |
|------|--------|-------------|------------|
| Performance degradation | High | Medium | Extensive testing, DataLoaders, query limits |
| Security vulnerabilities | High | Low | Security audit, query complexity limits |
| Client adoption resistance | Medium | Medium | Clear documentation, migration support |
| N+1 query problems | Medium | High | DataLoader implementation, monitoring |
| Breaking changes during migration | High | Low | Parallel run strategy, versioning |
| Team learning curve | Medium | High | Training, GraphQL expertise, documentation |

---

## Conclusion

This migration plan provides a comprehensive, low-risk approach to transitioning ProductService from REST to GraphQL. The **parallel run strategy** ensures:

- ✅ **Zero downtime** during migration
- ✅ **Backward compatibility** maintained
- ✅ **Gradual adoption** by clients
- ✅ **Easy rollback** if issues arise
- ✅ **Improved API** with flexible queries

The migration will take approximately **8 weeks** with a small team and can significantly improve the developer experience and application performance, especially for mobile clients and complex data fetching scenarios.

### Next Steps

1. **Review and approve** this migration plan
2. **Allocate resources** (developers, QA, DevOps)
3. **Set up development environment** with GraphQL dependencies
4. **Create proof-of-concept** with simple query/mutation
5. **Proceed with Phase 1** implementation

---

## Appendix

### A. Example GraphQL Queries

**Query: Get all active products with pagination**
```graphql
query GetProducts {
  products(
    filter: { status: ACTIVE }
    sort: { field: PRICE, direction: ASC }
    first: 20
  ) {
    edges {
      node {
        id
        name
        price
        currency
        inventory {
          availableQuantity
        }
      }
    }
    pageInfo {
      hasNextPage
      endCursor
    }
    totalCount
  }
}
```

**Query: Get seller's products**
```graphql
query GetMyProducts {
  myProducts(filter: { status: ACTIVE }) {
    id
    name
    price
    status
    inventory {
      quantity
      reservedQuantity
    }
  }
}
```

**Mutation: Create product**
```graphql
mutation CreateProduct {
  createProduct(input: {
    name: "MacBook Pro"
    description: "16-inch, M3 chip"
    category: "Electronics"
    price: 2499.99
    currency: "USD"
    sku: "MBP-16-M3"
    imageUrl: "https://example.com/image.jpg"
  }) {
    success
    message
    product {
      id
      name
      price
    }
  }
}
```

**Mutation: Update product**
```graphql
mutation UpdateProduct {
  updateProduct(
    id: "123e4567-e89b-12d3-a456-426614174000"
    input: {
      price: 2399.99
      status: ACTIVE
    }
  ) {
    success
    product {
      id
      price
      status
      updatedAt
    }
  }
}
```

### B. Comparison: REST vs GraphQL

**Scenario: Get product with inventory**

REST (2 requests):
```bash
# Request 1
GET /api/products/123
Response: 2.5KB

# Request 2
GET /api/inventory/123
Response: 1.2KB

Total: 2 requests, 3.7KB
```

GraphQL (1 request):
```graphql
query {
  product(id: "123") {
    name
    price
    inventory {
      availableQuantity
    }
  }
}

Response: 0.8KB
Total: 1 request, 0.8KB (78% reduction)
```

### C. Tools and Libraries

- **Spring Boot GraphQL**: Official Spring support
- **GraphQL Java**: Core GraphQL implementation
- **DataLoader**: Batch loading and caching
- **GraphiQL**: Interactive GraphQL IDE
- **Apollo Studio**: GraphQL monitoring and analytics
- **GraphQL Playground**: Alternative IDE

### D. References

- [Spring for GraphQL Documentation](https://spring.io/projects/spring-graphql)
- [GraphQL Best Practices](https://graphql.org/learn/best-practices/)
- [DataLoader Pattern](https://github.com/graphql/dataloader)
- [GraphQL Security Best Practices](https://cheatsheetseries.owasp.org/cheatsheets/GraphQL_Cheat_Sheet.html)

---

**Document Version**: 1.0  
**Last Updated**: November 11, 2025  
**Author**: Migration Planning Team  
**Status**: Ready for Review
