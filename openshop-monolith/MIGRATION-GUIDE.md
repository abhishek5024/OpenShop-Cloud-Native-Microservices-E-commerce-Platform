# OpenShop Microservices to Monolithic Migration Guide

## Overview
This document describes the migration from a microservices architecture to a monolithic architecture for the OpenShop application.

## Architecture Changes

### Before (Microservices)
- **9 Services**: User, Product, Order, Payment, Cart, Inventory, Notification, Shipping + API Gateway
- **8 Databases**: Separate PostgreSQL database per service
- **Apache Camel**: For orchestration in Order Service
- **Saga Pattern**: Distributed transaction handling
- **API Gateway**: Spring Cloud Gateway for routing
- **Inter-service Communication**: HTTP/REST via Feign clients

### After (Monolithic)
- **1 Application**: All services consolidated into `openshop-monolith`
- **1 Database**: Single PostgreSQL database `openshopdb`
- **No Camel/Saga**: Replaced with Spring `@Transactional`
- **No Gateway**: Direct REST endpoints
- **Direct Method Calls**: In-process method invocation

---

## What Has Been Done

### 1. Created Monolithic Application Structure
```
openshop-monolith/
├── pom.xml                          # Consolidated dependencies
├── src/main/java/com/openshop/
│   ├── OpenshopMonolithApplication.java  # Main application
│   ├── user/                        # User Service (copied)
│   ├── product/                     # Product Service (copied)
│   ├── cart/                        # Cart Service (copied)
│   ├── inventory/                   # Inventory Service (copied)
│   ├── payment/                     # Payment Service (copied)
│   ├── notification/                # Notification Service (copied)
│   ├── shipping/                    # Shipping Service (copied)
│   └── order/                       # Order Service (Saga/Camel removed)
└── src/main/resources/
    └── application.properties       # Single configuration
```

### 2. Removed Microservice-Specific Components
- ✅ **API Gateway** - Removed (no longer needed)
- ✅ **Apache Camel Dependencies** - Excluded from Order Service
- ✅ **Saga Pattern Classes** - Not copied from Order Service:
  - `OrderSagaRoute.java`
  - `OrderSagaOrchestrator.java`
  - All Saga processors (compensation, inventory, payment)
  - `SagaExecution` and `SagaStep` models
  - `SagaExecutionRepository`
  - `CamelSagaConfig.java`
- ✅ **Feign Clients** - Will be replaced with direct method calls
- ✅ **Service Application Classes** - Removed duplicate main classes

### 3. Consolidated Dependencies (pom.xml)
**Removed:**
- `camel-spring-boot-starter`
- `camel-saga`
- `camel-http`
- `spring-cloud-gateway`
- `spring-cloud-starter-openfeign`
- `spring-cloud-starter-circuitbreaker-resilience4j`

**Kept:**
- Spring Boot Web, JPA, Security
- JWT dependencies
- PostgreSQL driver
- GraphQL support
- Lombok, Actuator
- Swagger/OpenAPI

### 4. Created Single Database Configuration
- Database: `openshopdb` (PostgreSQL)
- Port: 5432
- Single datasource replacing 8 separate databases

---

## What Still Needs to Be Done

### Phase 1: Code Refactoring (CRITICAL)

#### 1.1 Update Package Names
All service code still has old package names. Need to update:

**Example for User Service:**
```java
// OLD: package com.openshop.userservice.controller;
// NEW: package com.openshop.user.controller;
```

Apply to all services:
- `com.openshop.userservice.*` → `com.openshop.user.*`
- `com.openshop.productservice.*` → `com.openshop.product.*`
- `com.openshop.cartservice.*` → `com.openshop.cart.*`
- `com.openshop.orderservice.*` → `com.openshop.order.*`
- `com.openshop.paymentservice.*` → `com.openshop.payment.*`
- `com.openshop.inventoryservice.*` → `com.openshop.inventory.*`
- `com.openshop.notificationservice.*` → `com.openshop.notification.*`
- `com.openshop.shippingservice.*` → `com.openshop.shipping.*`

#### 1.2 Remove Inter-Service HTTP Calls

**Cart Service** - Replace Feign clients:
```java
// OLD: @FeignClient(name = "product-service")
// NEW: Direct injection
@Autowired
private ProductService productService;
```

**Order Service** - Replace RestTemplate calls:
```java
// OLD: restTemplate.postForObject("http://payment-service:8084/api/payments", ...)
// NEW: Direct method call
@Autowired
private PaymentService paymentService;
paymentService.processPayment(request);
```

Services with inter-service calls to refactor:
- Cart → Product, Order
- Order → Payment, Inventory
- Product → Inventory

#### 1.3 Consolidate Security Configuration
Currently each service has its own `SecurityConfig.java`. Need to:
1. Keep User Service's SecurityConfig as the main one
2. Merge JWT configurations
3. Remove duplicate SecurityConfig from other services
4. Update JWT filter to work across all modules

#### 1.4 Rewrite Order Service Logic
The Order Service currently uses Saga pattern. Must rewrite to use `@Transactional`:

```java
@Service
@Transactional
public class OrderService {
    
    @Autowired
    private PaymentService paymentService;
    
    @Autowired
    private InventoryService inventoryService;
    
    @Autowired
    private NotificationService notificationService;
    
    public Order createOrder(OrderRequest request) {
        try {
            // 1. Create order
            Order order = orderRepository.save(new Order(request));
            
            // 2. Reserve inventory (direct call)
            inventoryService.reserveInventory(request.getItems());
            
            // 3. Process payment (direct call)
            Payment payment = paymentService.processPayment(
                new PaymentRequest(order.getId(), order.getTotalAmount())
            );
            
            // 4. Send notification (direct call)
            notificationService.sendOrderConfirmation(order);
            
            return order;
        } catch (Exception e) {
            // Spring will auto-rollback on exception
            throw new OrderCreationException("Order failed", e);
        }
    }
}
```

#### 1.5 Consolidate Exception Handlers
Multiple services have `GlobalExceptionHandler`. Need to:
1. Create single global exception handler in root package
2. Remove duplicate exception handlers
3. Merge all custom exceptions

### Phase 2: Database Migration

#### 2.1 Create Database Schema Migration Script
```sql
-- Create unified database
CREATE DATABASE openshopdb;

-- Create all tables with proper prefixes
-- User tables
CREATE TABLE users (...);
CREATE TABLE roles (...);

-- Product tables  
CREATE TABLE products (...);
CREATE TABLE categories (...);

-- Order tables
CREATE TABLE orders (...);
CREATE TABLE order_items (...);

-- Cart tables
CREATE TABLE carts (...);
CREATE TABLE cart_items (...);

-- Inventory tables
CREATE TABLE inventory (...);

-- Payment tables
CREATE TABLE payments (...);
CREATE TABLE transactions (...);

-- Notification tables
CREATE TABLE notifications (...);

-- Shipping tables
CREATE TABLE shipments (...);
```

#### 2.2 Data Migration Script
```sql
-- Migrate data from 8 databases to 1
INSERT INTO openshopdb.users SELECT * FROM userdb.users;
INSERT INTO openshopdb.products SELECT * FROM productdb.products;
INSERT INTO openshopdb.orders SELECT * FROM orderdb.orders;
-- ... etc for all tables
```

### Phase 3: Configuration & Deployment

#### 3.1 Create Docker Setup
```yaml
# docker-compose-monolith.yml
version: '3.8'

services:
  postgres:
    image: postgres:15-alpine
    environment:
      POSTGRES_DB: openshopdb
      POSTGRES_USER: openshop
      POSTGRES_PASSWORD: openshop123
    ports:
      - "5432:5432"
    volumes:
      - openshop-data:/var/lib/postgresql/data

  openshop-app:
    build: ./openshop-monolith
    ports:
      - "8080:8080"
    environment:
      - SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/openshopdb
      - SPRING_DATASOURCE_USERNAME=openshop
      - SPRING_DATASOURCE_PASSWORD=openshop123
    depends_on:
      - postgres

volumes:
  openshop-data:
```

#### 3.2 Create Dockerfile
```dockerfile
FROM eclipse-temurin:25-jdk-alpine
WORKDIR /app
COPY target/openshop-monolith-1.0.0.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

#### 3.3 Update Build Scripts
```bash
#!/bin/bash
# build-monolith.sh
cd openshop-monolith
mvn clean package -DskipTests
docker build -t openshop-monolith:latest .
```

### Phase 4: Testing

#### 4.1 Integration Tests
- Test all endpoints work on single port (8080)
- Verify database transactions work correctly
- Test JWT authentication across all modules
- Verify GraphQL endpoint works

#### 4.2 Performance Testing
- Compare response times with microservices
- Check database connection pool sizing
- Monitor memory usage

### Phase 5: Cleanup

#### 5.1 Remove Old Microservices
```bash
rm -rf apigateway/
rm -rf userservice/
rm -rf productservice/
rm -rf orderservice/
rm -rf cartservice/
rm -rf inventoryservice/
rm -rf paymentservice/
rm -rf notificationservice/
rm -rf shippingservice/
```

#### 5.2 Update Documentation
- Update README.md
- Update API documentation
- Update deployment guides

---

## API Endpoints (After Migration)

All endpoints accessible at `http://localhost:8080`:

### Authentication
- POST `/api/auth/register` - User registration
- POST `/api/auth/login` - User login

### Users
- GET `/api/users/{id}` - Get user details
- PUT `/api/users/{id}` - Update user

### Products
- GET `/api/products` - List products
- GET `/api/products/{id}` - Get product
- POST `/api/products` - Create product (seller)
- PUT `/api/products/{id}` - Update product
- POST `/graphql` - GraphQL endpoint
- GET `/graphiql` - GraphQL UI

### Cart
- GET `/api/cart` - Get cart
- POST `/api/cart/items` - Add item
- DELETE `/api/cart/items/{id}` - Remove item
- DELETE `/api/cart` - Clear cart

### Orders
- POST `/api/orders` - Create order
- GET `/api/orders` - List orders
- GET `/api/orders/{id}` - Get order

### Inventory
- GET `/api/inventory/{productId}` - Get inventory
- PUT `/api/inventory/{productId}` - Update inventory

### Payments
- POST `/api/payments` - Process payment
- GET `/api/payments/{orderId}` - Get payment status

### Shipping
- POST `/api/shipping` - Create shipment
- GET `/api/shipping/{orderId}` - Track shipment

### Notifications
- GET `/api/notifications` - List notifications

---

## Benefits Achieved

1. **Simplified Deployment**: Single JAR file instead of 9 services
2. **Reduced Latency**: Direct method calls vs HTTP
3. **ACID Transactions**: Native database transactions
4. **Easier Debugging**: Single log file, single codebase
5. **Lower Infrastructure Cost**: One database, one app server
6. **Simplified Security**: Single authentication layer

## Trade-offs

1. **Scalability**: Cannot scale individual components
2. **Technology Lock-in**: All code must use same framework
3. **Deployment Risk**: Single point of failure
4. **Build Time**: Longer build times for entire application

---

## Next Steps Priority

1. ✅ **COMPLETED**: Copy all service code
2. 🔴 **CRITICAL**: Update package names in all files
3. 🔴 **CRITICAL**: Remove Feign/RestTemplate inter-service calls
4. 🔴 **CRITICAL**: Rewrite Order Service without Saga
5. 🟡 **HIGH**: Consolidate Security Configuration
6. 🟡 **HIGH**: Create database migration scripts
7. 🟡 **HIGH**: Test application builds successfully
8. 🟢 **MEDIUM**: Create Docker setup
9. 🟢 **MEDIUM**: Remove old microservices
10. 🟢 **LOW**: Update documentation

---

## Build Command
```bash
cd openshop-monolith
mvn clean install
```

## Run Command
```bash
cd openshop-monolith
mvn spring-boot:run
```

## Access Application
- Application: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html
- GraphiQL: http://localhost:8080/graphiql
- Actuator: http://localhost:8080/actuator/health
