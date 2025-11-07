# OpenShop Local Development Guide

This guide provides multiple options for running OpenShop locally on your machine.

## Table of Contents
1. [Prerequisites](#prerequisites)
2. [Option 1: Run All Services Locally (Recommended for Development)](#option-1-run-all-services-locally-recommended-for-development)
3. [Option 2: Use Docker Compose (Quick Start)](#option-2-use-docker-compose-quick-start)
4. [Option 3: Hybrid Approach](#option-3-hybrid-approach)
5. [Testing the Application](#testing-the-application)
6. [Troubleshooting](#troubleshooting)

---

## Prerequisites

- **Java 17 or higher** installed
- **Maven 3.6+** installed
- **Git** installed
- **Docker** (optional, for Docker Compose setup)
- At least **4GB RAM** available

Check your installations:
```bash
java -version
mvn -version
git --version
```

---

## Option 1: Run All Services Locally (Recommended for Development)

This option gives you the most control and is best for active development.

### Step 1: Create Local Configuration

Create a file named `.env.local` in the project root:

```bash
# Service URLs for Local Development
export USER_SERVICE_URL=http://localhost:8081
export PRODUCT_SERVICE_URL=http://localhost:8082
export ORDER_SERVICE_URL=http://localhost:8083
export CART_SERVICE_URL=http://localhost:8085
export INVENTORY_SERVICE_URL=http://localhost:8086
export PAYMENT_SERVICE_URL=http://localhost:8086
export NOTIFICATION_SERVICE_URL=http://localhost:8087
export SHIPPING_SERVICE_URL=http://localhost:8088
```

### Step 2: Build All Services

```bash
# Build all services
./build-all.sh
```

Or manually:
```bash
mvn clean install -DskipTests
```

### Step 3: Start Services in Order

**Important**: Services must be started in a specific order due to dependencies.

#### Terminal 1: User Service (Port 8081)
```bash
cd userservice
mvn spring-boot:run
```

#### Terminal 2: Inventory Service (Port 8086)
```bash
cd inventoryservice
mvn spring-boot:run
```

#### Terminal 3: Product Service (Port 8082)
```bash
cd productservice
export INVENTORY_SERVICE_URL=http://localhost:8086
mvn spring-boot:run
```

#### Terminal 4: Payment Service (Port 8086)
```bash
cd paymentservice
mvn spring-boot:run
```

#### Terminal 5: Order Service (Port 8083)
```bash
cd orderservice
export PAYMENT_SERVICE_URL=http://localhost:8086
export INVENTORY_SERVICE_URL=http://localhost:8086
mvn spring-boot:run
```

#### Terminal 6: Cart Service (Port 8085)
```bash
cd cartservice
export PRODUCT_SERVICE_URL=http://localhost:8082
export ORDER_SERVICE_URL=http://localhost:8083
mvn spring-boot:run
```

#### Terminal 7: Notification Service (Port 8087)
```bash
cd notificationservice
mvn spring-boot:run
```

#### Terminal 8: Shipping Service (Port 8088)
```bash
cd shippingservice
mvn spring-boot:run
```

#### Terminal 9: API Gateway (Port 8080)
```bash
cd apigateway
export USER_SERVICE_URL=http://localhost:8081
export PRODUCT_SERVICE_URL=http://localhost:8082
export ORDER_SERVICE_URL=http://localhost:8083
export CART_SERVICE_URL=http://localhost:8085
export INVENTORY_SERVICE_URL=http://localhost:8086
export PAYMENT_SERVICE_URL=http://localhost:8086
export NOTIFICATION_SERVICE_URL=http://localhost:8087
export SHIPPING_SERVICE_URL=http://localhost:8088
mvn spring-boot:run
```

### Step 4: Verify All Services

Check that all services are running:
```bash
curl http://localhost:8081/actuator/health  # User Service
curl http://localhost:8082/actuator/health  # Product Service
curl http://localhost:8083/actuator/health  # Order Service
curl http://localhost:8085/actuator/health  # Cart Service
curl http://localhost:8086/actuator/health  # Inventory/Payment Service
curl http://localhost:8087/actuator/health  # Notification Service
curl http://localhost:8088/actuator/health  # Shipping Service
curl http://localhost:8080/actuator/health  # API Gateway
```

---

## Option 2: Use Docker Compose (Quick Start)

This option is fastest for getting the entire stack up and running.

### Step 1: Build Docker Images

```bash
./build-docker-images.sh
```

### Step 2: Start with Docker Compose

```bash
docker-compose up -d
```

### Step 3: View Logs

```bash
# All services
docker-compose logs -f

# Specific service
docker-compose logs -f api-gateway
```

### Step 4: Stop Services

```bash
docker-compose down
```

---

## Option 3: Hybrid Approach

Run some services in Docker and others locally (useful when debugging specific services).

### Example: Run infrastructure in Docker, develop one service locally

```bash
# Start all services except the one you're developing
docker-compose up -d user-service product-service inventory-service payment-service notification-service shipping-service

# Run your service locally
cd orderservice
export PAYMENT_SERVICE_URL=http://localhost:8086
export INVENTORY_SERVICE_URL=http://localhost:8086
mvn spring-boot:run
```

---

## Testing the Application

### Access the API Gateway
The API Gateway is your entry point: **http://localhost:8080**

### 1. Register a User
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "testuser",
    "password": "password123",
    "email": "test@example.com",
    "role": "CUSTOMER"
  }'
```

### 2. Login
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "username": "testuser",
    "password": "password123"
  }'
```

Save the JWT token from the response.

### 3. Create a Product (requires seller role)
```bash
curl -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "name": "Test Product",
    "description": "A test product",
    "price": 29.99,
    "category": "Electronics"
  }'
```

### 4. View Products
```bash
curl http://localhost:8080/api/products \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### 5. Add to Cart
```bash
curl -X POST http://localhost:8080/api/cart/add \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "productId": 1,
    "quantity": 2
  }'
```

### 6. Place Order
```bash
curl -X POST http://localhost:8080/api/cart/checkout \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

## Service Ports Reference

| Service            | Port | URL                          |
|--------------------|------|------------------------------|
| API Gateway        | 8080 | http://localhost:8080        |
| User Service       | 8081 | http://localhost:8081        |
| Product Service    | 8082 | http://localhost:8082        |
| Order Service      | 8083 | http://localhost:8083        |
| Cart Service       | 8085 | http://localhost:8085        |
| Inventory Service  | 8086 | http://localhost:8086        |
| Payment Service    | 8086 | http://localhost:8086        |
| Notification Service | 8087 | http://localhost:8087      |
| Shipping Service   | 8088 | http://localhost:8088        |

---

## Troubleshooting

### Port Already in Use
```bash
# Find process using a port (e.g., 8080)
lsof -i :8080

# Kill the process
kill -9 <PID>
```

### Service Won't Start
1. Check if Java is installed: `java -version`
2. Check if Maven is installed: `mvn -version`
3. Check logs in the terminal
4. Ensure dependencies are built: `mvn clean install`

### Inter-Service Communication Errors
1. Verify all dependent services are running
2. Check environment variables are set correctly
3. Verify service URLs in application properties

### Database Issues
All services use H2 in-memory database by default. Data is lost on restart.

To persist data, configure MySQL/PostgreSQL in application.properties:
```properties
spring.datasource.url=jdbc:mysql://localhost:3306/openshop
spring.datasource.username=root
spring.datasource.password=password
spring.jpa.hibernate.ddl-auto=update
```

### Memory Issues
If services are slow or crashing:
```bash
# Increase JVM memory when running
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Xmx1024m"
```

### Clear Maven Cache
```bash
rm -rf ~/.m2/repository
mvn clean install
```

---

## Development Tips

### Hot Reload
Spring Boot DevTools is included. Changes to Java files will auto-reload.

### Debugging
Run with debug enabled:
```bash
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005"
```

Then attach your IDE debugger to port 5005.

### IDE Setup
- **IntelliJ IDEA**: Import as Maven project
- **Eclipse**: Import as Existing Maven Project
- **VS Code**: Install Java Extension Pack

### Running Tests
```bash
# All tests
mvn test

# Specific service
cd userservice
mvn test

# Skip tests during build
mvn clean install -DskipTests
```

---

## Architecture Notes

### Apache Camel Saga Pattern
The Order Service uses Apache Camel's Saga pattern for distributed transactions:
- **Payment Processing**: Coordinated via Saga
- **Inventory Reservation**: Coordinated via Saga
- **Automatic Compensation**: On failure, rollback is automatic

### Service Communication
- **OpenFeign**: Product → Inventory, Cart → Product/Order
- **RestTemplate**: Camel Saga orchestration (Order → Payment/Inventory)
- **API Gateway**: Routes all external requests

### Security
- JWT-based authentication
- Tokens issued by User Service
- API Gateway validates tokens
- User context propagated via X-User-Id header

---

## Next Steps

1. **Local Development**: Use Option 1 for active development
2. **Quick Testing**: Use Option 2 (Docker Compose)
3. **Production Deployment**: See [k8s/README.md](k8s/README.md) for Kubernetes/Minikube deployment

For Kubernetes deployment, refer to the [Kubernetes Deployment Guide](k8s/README.md).
