# OpenShop - Microservices E-commerce Platform

OpenShop is a comprehensive microservices-based e-commerce platform built with Spring Boot, featuring Apache Camel Saga pattern for distributed transactions, Spring Cloud Gateway for API routing, and support for both local development and Kubernetes deployment.

## 🏗️ Architecture

### Microservices
- **API Gateway** (Port 8080) - Spring Cloud Gateway with JWT authentication
- **User Service** (Port 8081) - User authentication and management
- **Product Service** (Port 8082) - Product catalog management
- **Order Service** (Port 8083) - Order processing with Apache Camel Saga
- **Cart Service** (Port 8085) - Shopping cart management
- **Inventory Service** (Port 8086) - Inventory tracking
- **Payment Service** (Port 8086) - Payment processing
- **Notification Service** (Port 8087) - User notifications
- **Shipping Service** (Port 8088) - Shipping management

### Key Technologies
- **Spring Boot 3.x** - Microservices framework
- **Spring Cloud Gateway** - API Gateway and routing
- **Apache Camel Saga** - Distributed transaction coordination
- **Spring Cloud OpenFeign** - Declarative REST clients
- **JWT Authentication** - Secure API access
- **H2 Database** - In-memory database (development)
- **Docker & Kubernetes** - Container orchestration
- **Maven** - Build automation

### Design Patterns
- **Saga Pattern** - Distributed transaction management
- **API Gateway Pattern** - Single entry point for all requests
- **Service Discovery** - Dynamic service resolution
- **Circuit Breaker** - Fault tolerance
- **Microservices Architecture** - Independent, scalable services

## 🚀 Quick Start

Choose one of the following deployment options:

### Option 1: Local Development (Recommended for Development)

Perfect for active development with full control over each service.

```bash
# Build all services
./build-all.sh

# Start all services locally
./start-local.sh
```

This will open multiple terminal windows, one for each service. See [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md) for detailed instructions.

### Option 2: Docker Compose (Quick Start)

Fastest way to get the entire stack running.

```bash
# Build services
./build-all.sh

# Create Dockerfiles
./create-dockerfiles.sh

# Build and start with Docker Compose
docker-compose build
docker-compose up -d

# View logs
docker-compose logs -f api-gateway
```

### Option 3: Kubernetes/Minikube (Production-like)

For production-ready deployment with orchestration.

```bash
# Start Minikube
minikube start --cpus=4 --memory=8192

# Build and deploy
cd k8s
# Follow instructions in k8s/README.md
```

See [k8s/README.md](k8s/README.md) for complete Kubernetes deployment guide.

## 📚 Documentation

- **[Local Development Guide](LOCAL_DEVELOPMENT.md)** - Comprehensive guide for running locally
- **[Kubernetes Deployment Guide](k8s/README.md)** - Complete K8s deployment instructions
- **[Apache Camel Saga Migration](APACHE_CAMEL_SAGA_MIGRATION.md)** - Saga pattern implementation
- **[Service Analysis](SERVICE_ANALYSIS_AND_IMPROVEMENTS.md)** - Architecture and improvements

## 🔧 Prerequisites

### For Local Development
- Java 17 or higher
- Maven 3.6+
- Git

### For Docker Deployment
- Docker Desktop
- Docker Compose

### For Kubernetes Deployment
- Minikube or Kubernetes cluster
- kubectl
- Docker

Check your installations:
```bash
java -version
mvn -version
docker --version
kubectl version
```

## 📖 Usage

### 1. Register a User

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "john",
    "password": "password123",
    "email": "john@example.com",
    "role": "CUSTOMER"
  }'
```

### 2. Login

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "username": "john",
    "password": "password123"
  }'
```

Save the JWT token from the response.

### 3. Create a Product

```bash
curl -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "name": "Laptop",
    "description": "High-performance laptop",
    "price": 999.99,
    "category": "Electronics"
  }'
```

### 4. Add to Cart

```bash
curl -X POST http://localhost:8080/api/cart/add \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "productId": 1,
    "quantity": 1
  }'
```

### 5. Checkout

```bash
curl -X POST http://localhost:8080/api/cart/checkout \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

## 🔐 Security

- **JWT Authentication** - All API endpoints (except auth) require JWT tokens
- **Role-Based Access Control** - Different permissions for CUSTOMER, SELLER, ADMIN
- **User Context Propagation** - User information flows through all services via X-User-Id header

## 🎯 Features

### Order Management with Saga Pattern
- Distributed transaction coordination
- Automatic compensation on failure
- Payment and inventory reservation
- Consistent state across services

### Service Communication
- **Synchronous**: OpenFeign for REST calls
- **Orchestrated**: Apache Camel for Saga orchestration
- **Gateway Routing**: All external requests through API Gateway

### Scalability
- Independent service scaling
- Horizontal pod autoscaling (Kubernetes)
- Load balancing
- Service discovery

## 🛠️ Development

### Build a Specific Service

```bash
cd <service-name>
mvn clean install
```

### Run Tests

```bash
mvn test
```

### Debug a Service

```bash
cd <service-name>
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005"
```

Then attach your IDE debugger to port 5005.

### Hot Reload

Spring Boot DevTools is included for automatic restart on code changes.

## 📊 Service Ports

| Service            | Port | Health Check                              |
|--------------------|------|-------------------------------------------|
| API Gateway        | 8080 | http://localhost:8080/actuator/health    |
| User Service       | 8081 | http://localhost:8081/actuator/health    |
| Product Service    | 8082 | http://localhost:8082/actuator/health    |
| Order Service      | 8083 | http://localhost:8083/actuator/health    |
| Cart Service       | 8085 | http://localhost:8085/actuator/health    |
| Inventory Service  | 8086 | http://localhost:8086/actuator/health    |
| Payment Service    | 8086 | http://localhost:8086/actuator/health    |
| Notification Service | 8087 | http://localhost:8087/actuator/health  |
| Shipping Service   | 8088 | http://localhost:8088/actuator/health    |

## 🐛 Troubleshooting

### Port Already in Use

```bash
# Find and kill process using port 8080
lsof -i :8080
kill -9 <PID>
```

### Service Won't Start

1. Check Java version: `java -version` (should be 17+)
2. Verify Maven: `mvn -version`
3. Rebuild: `mvn clean install`
4. Check logs in the service terminal

### Inter-Service Communication Issues

1. Verify all dependent services are running
2. Check service URLs in application.properties
3. Verify environment variables are set correctly

### Docker Issues

```bash
# Restart Docker daemon
# Remove all containers
docker-compose down
docker system prune -a

# Rebuild
docker-compose build --no-cache
docker-compose up -d
```

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Write tests
5. Submit a pull request

## 📝 API Documentation

API documentation is available via Bruno collections in the project:
- `OpenShop Buyer APIs/` - Customer-facing endpoints
- `OpenShop Product Service/` - Product management
- `OpenShop User Service/` - User management

## 🔄 Migration Notes

This project has been enhanced with:
- Apache Camel Saga pattern for distributed transactions
- Spring Cloud OpenFeign for service-to-service communication
- Environment variable configuration for flexibility
- Kubernetes-ready deployment manifests
- Docker Compose for local container orchestration

See individual migration documents for details:
- [APACHE_CAMEL_SAGA_MIGRATION.md](APACHE_CAMEL_SAGA_MIGRATION.md)
- [KUBERNETES_MIGRATION_SUMMARY.md](KUBERNETES_MIGRATION_SUMMARY.md)
- [SERVICE_REFACTORING_SUMMARY.md](SERVICE_REFACTORING_SUMMARY.md)

## 📦 Project Structure

```
openshop/
├── apigateway/           # Spring Cloud Gateway
├── userservice/          # User management
├── productservice/       # Product catalog
├── orderservice/         # Order processing (Saga)
├── cartservice/          # Shopping cart
├── inventoryservice/     # Inventory tracking
├── paymentservice/       # Payment processing
├── notificationservice/  # Notifications
├── shippingservice/      # Shipping management
├── k8s/                  # Kubernetes manifests
├── docker-compose.yml    # Docker Compose config
├── build-all.sh          # Build script
├── start-local.sh        # Local startup script
├── create-dockerfiles.sh # Dockerfile generator
└── LOCAL_DEVELOPMENT.md  # Development guide
```

## 📄 License

This project is provided as-is for educational and development purposes.

## 🙏 Acknowledgments

Built with Spring Boot, Apache Camel, and modern microservices patterns.

---

**Need Help?**
- Local development: See [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md)
- Kubernetes deployment: See [k8s/README.md](k8s/README.md)
- Architecture details: See [SERVICE_ANALYSIS_AND_IMPROVEMENTS.md](SERVICE_ANALYSIS_AND_IMPROVEMENTS.md)
