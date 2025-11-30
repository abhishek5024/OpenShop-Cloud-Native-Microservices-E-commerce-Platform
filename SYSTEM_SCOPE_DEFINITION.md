# System Scope Definition - OpenShop E-Commerce Platform

**Project:** OpenShop - Microservices-Based E-Commerce System  
**Course:** Service Design & Implementation  
**Student:** [Your Name]  
**Date:** November 28, 2025

---

## 1. Introduction

This document defines the system scope for OpenShop, a microservices-based e-commerce platform designed to demonstrate modern distributed systems architecture. The platform addresses real-world challenges in building scalable online marketplaces through the implementation of industry-standard architectural patterns.

---

## 2. Problem Domain

### 2.1 Domain Selection: E-Commerce

The chosen problem domain is **e-commerce/online marketplace**, which involves facilitating online transactions between sellers and buyers. This domain was selected due to its inherent complexity in managing distributed transactions, inventory consistency, and service orchestration.

### 2.2 Problem Statement

Traditional monolithic e-commerce systems face several critical challenges:

1. **Scalability Limitations**: All system components must scale together, leading to resource inefficiency
2. **Single Point of Failure**: A failure in one component affects the entire system
3. **Distributed Transaction Complexity**: Managing transactions across inventory, payment, and shipping services without traditional ACID guarantees
4. **Fault Tolerance**: Cascading failures when dependent services become unavailable
5. **Technology Constraints**: Inability to use different technologies for different components

### 2.3 Proposed Solution

OpenShop addresses these challenges through a microservices architecture implementing:

- **Saga Pattern** for distributed transaction management with automatic compensation
- **Circuit Breaker Pattern** for fault isolation and resilience
- **Event-Driven Communication** using Apache Kafka for loose coupling
- **API Gateway** for centralized authentication and request routing
- **Database per Service** for data isolation and independence

---

## 3. System Scope

### 3.1 Functional Scope

This section defines what the OpenShop system **will do**:

#### 3.1.1 User Management
- **User Registration**: Allow users to create accounts with email and password
- **User Authentication**: Provide secure login with JWT token-based authentication
- **Role-Based Access Control**: Support three user roles (Customer, Seller, Admin)
- **Profile Management**: Enable users to update their personal information

#### 3.1.2 Product Management
- **Product Catalog**: Display products with details (name, description, price, images)
- **Product CRUD Operations**: Allow sellers to add, update, and delete products
- **Product Search and Filtering**: Enable customers to browse and search products
- **GraphQL API**: Provide flexible product queries with nested field selection
- **Category Management**: Organize products into categories

#### 3.1.3 Shopping Cart
- **Add to Cart**: Allow customers to add products to their shopping cart
- **Update Cart**: Enable quantity modifications and item removal
- **Cart Persistence**: Maintain cart contents across user sessions
- **Cart Total Calculation**: Automatically calculate order totals

#### 3.1.4 Order Processing
- **Order Creation**: Convert shopping cart to confirmed orders
- **Distributed Transaction Management**: Coordinate order workflow using Saga pattern
- **Order Status Tracking**: Track orders through lifecycle (Pending → Payment Completed → Inventory Reserved → Shipped → Delivered)
- **Automatic Compensation**: Rollback failed transactions automatically
- **Order History**: Allow customers to view past orders

#### 3.1.5 Payment Processing
- **Payment Initiation**: Process payments for orders (simulated)
- **Payment Validation**: Implement idempotency to prevent duplicate charges
- **Payment Status Tracking**: Monitor payment completion status
- **Refund Processing**: Handle refunds for cancelled orders

#### 3.1.6 Inventory Management
- **Stock Tracking**: Maintain real-time inventory levels
- **Inventory Reservation**: Reserve stock during order processing
- **Stock Release**: Free reserved inventory on order failure
- **Overselling Prevention**: Prevent orders when stock is insufficient

#### 3.1.7 Shipping Management
- **Shipment Creation**: Generate shipments for confirmed orders
- **Shipment Tracking**: Track delivery status
- **Delivery Estimation**: Provide estimated delivery dates (simulated)

#### 3.1.8 Notifications
- **Order Notifications**: Send order confirmation alerts
- **Payment Notifications**: Alert users of payment status
- **Shipping Notifications**: Notify users of shipment updates
- **Multi-Channel Support**: Email and SMS notifications (simulated)

### 3.2 Non-Functional Scope / System Limitations

This section defines what the OpenShop system **will NOT do**:

#### 3.2.1 Out of Scope Features

**Real External Integrations:**
- ❌ Real payment gateway integration (Stripe, PayPal, Razorpay)
- ❌ Real logistics API integration (FedEx, UPS, DHL)
- ❌ Real email service integration (SendGrid, AWS SES)
- ❌ Real SMS service integration (Twilio)

*Rationale*: These integrations are simulated to demonstrate integration points without requiring external API accounts, keeping the focus on architectural patterns.

**Advanced E-Commerce Features:**
- ❌ Product reviews and ratings system
- ❌ Wishlist functionality
- ❌ AI-based product recommendations
- ❌ Advanced search with Elasticsearch
- ❌ Promotional campaigns and coupon codes
- ❌ Loyalty programs and reward points
- ❌ Gift card purchase and redemption

*Rationale*: These features, while valuable, would significantly extend project scope beyond core e-commerce workflows.

**Internationalization:**
- ❌ Multi-currency support
- ❌ Multi-language interface (i18n/l10n)
- ❌ Regional pricing and taxation

*Rationale*: The system focuses on a single market (English language, USD currency) for simplicity.

**Advanced Features:**
- ❌ Real-time inventory synchronization with external suppliers
- ❌ Complete returns and refunds management workflow
- ❌ Live customer support chat
- ❌ Social media integration
- ❌ Native mobile applications (iOS/Android)
- ❌ Advanced analytics and business intelligence dashboards

*Rationale*: These features require substantial additional development effort beyond the project timeline.

**Physical Operations:**
- ❌ Physical delivery tracking and logistics
- ❌ Warehouse management
- ❌ Supplier relationship management
- ❌ Physical inventory auditing

*Rationale*: The system handles digital order processing but not physical fulfillment operations.

### 3.3 System Boundaries

The following table clarifies what components are **inside** versus **outside** the system boundary:

| Inside the System | Outside the System |
|-------------------|-------------------|
| User registration and authentication | Physical product delivery |
| Product catalog management | Supplier inventory management |
| Shopping cart and checkout | Third-party payment gateways |
| Order processing with Saga pattern | External logistics providers |
| Payment processing (simulated) | Email/SMS service providers |
| Inventory reservation and tracking | Marketing campaigns |
| Shipment status management | Social media platforms |
| Order notifications (simulated) | Business intelligence tools |
| API Gateway and service orchestration | External recommendation engines |
| Database management per service | Physical warehouse operations |

### 3.4 Technical Boundaries

**Architectural Scope:**
- ✅ 8 independent microservices with clear domain boundaries
- ✅ Event-driven communication via Apache Kafka
- ✅ RESTful APIs for synchronous operations
- ✅ GraphQL API for flexible product queries
- ✅ JWT-based authentication and authorization
- ✅ Database per service pattern (8 PostgreSQL instances)
- ✅ Docker containerization for all services
- ✅ Kubernetes deployment manifests

**Infrastructure Scope:**
- ✅ Local development environment setup
- ✅ Docker Compose for service orchestration
- ✅ Kubernetes deployment support
- ❌ Cloud deployment (AWS, GCP, Azure) - configuration only
- ❌ Production monitoring (ELK stack, Prometheus)
- ❌ Service mesh (Istio, Linkerd)

---

## 4. System Architecture Overview

### 4.1 Microservices Architecture

The system implements a microservices architecture with 8 independent services:

1. **API Gateway (Port 8080)**: Single entry point, JWT validation, request routing
2. **User Service (Port 8081)**: Authentication, user management
3. **Product Service (Port 8082)**: Product catalog with GraphQL API
4. **Order Service (Port 8083)**: Order management and Saga orchestration
5. **Payment Service (Port 8084)**: Payment processing
6. **Cart Service (Port 8085)**: Shopping cart management
7. **Inventory Service (Port 8086)**: Stock management
8. **Shipping Service (Port 8088)**: Shipment tracking

**Supporting Services:**
- Apache Kafka (Port 9092): Message broker for event-driven communication
- Zookeeper (Port 2181): Kafka coordination
- PostgreSQL Databases (Ports 5432-5439): One database per service

### 4.2 Key Architectural Patterns

**1. Saga Pattern (Choreography-Based)**
- Manages distributed transactions across Order → Payment → Inventory → Shipping
- Implements automatic compensation for failed transactions
- Uses Kafka events for service coordination

**2. Circuit Breaker Pattern**
- Prevents cascading failures when services become unavailable
- Implements fallback mechanisms for graceful degradation
- Uses Resilience4j library

**3. API Gateway Pattern**
- Provides single entry point for all client requests
- Handles authentication and authorization centrally
- Routes requests to appropriate microservices

**4. Database per Service Pattern**
- Each service maintains its own database
- Ensures data isolation and service independence
- Eliminates shared database coupling

**5. Event-Driven Architecture**
- Services communicate asynchronously via Kafka
- Loose coupling between services
- Scalable and resilient communication

---

## 5. Technology Stack

### 5.1 Backend Technologies
- **Framework**: Spring Boot 3.x
- **Language**: Java 17+
- **Message Broker**: Apache Kafka 7.5
- **Database**: PostgreSQL 15+
- **API Gateway**: Spring Cloud Gateway
- **Security**: Spring Security with JWT
- **GraphQL**: Spring GraphQL
- **Resilience**: Resilience4j

### 5.2 Frontend Technologies
- **Framework**: React 19
- **Language**: TypeScript
- **Build Tool**: Vite
- **UI Library**: Material-UI
- **State Management**: Redux Toolkit, Zustand
- **HTTP Client**: Axios

### 5.3 DevOps & Infrastructure
- **Containerization**: Docker
- **Orchestration**: Docker Compose, Kubernetes
- **Version Control**: Git
- **Build Tool**: Maven

---

## 6. Functional Requirements Summary

The system implements the following functional requirements:

| Category | Requirements Count | Status |
|----------|-------------------|--------|
| User Management | 6 requirements | ✅ Implemented |
| Product Management | 7 requirements | ✅ Implemented |
| Shopping Cart | 6 requirements | ✅ Implemented |
| Order Processing | 7 requirements | ✅ Implemented |
| Payment Processing | 5 requirements | ✅ Implemented |
| Inventory Management | 5 requirements | ✅ Implemented |
| Shipping Management | 4 requirements | ✅ Implemented |
| **Total** | **40 requirements** | **All Implemented** |

---

## 7. Non-Functional Requirements

### 7.1 Performance
- API response time < 500ms for 95% of requests
- Support for 10,000+ concurrent users
- Kafka message processing latency < 200ms

### 7.2 Scalability
- All services are stateless for horizontal scaling
- Database connection pooling per service
- Kafka topic partitioning for load distribution

### 7.3 Availability & Reliability
- Target system uptime: 99.9%
- Automatic service restart on failure
- Circuit breaker for fault isolation
- Health check endpoints for monitoring

### 7.4 Security
- JWT token-based authentication
- BCrypt password encryption
- Role-based access control (RBAC)
- SQL injection prevention via JPA
- CORS configuration for API security

### 7.5 Maintainability
- Comprehensive documentation (README, API specs)
- Code structured following clean architecture principles
- Standardized logging with SLF4J
- OpenAPI 3.0 specification for all APIs

---

## 8. Success Criteria

The project will be considered successful if:

1. ✅ All 8 microservices are deployed and running independently
2. ✅ Complete e-commerce workflow functions end-to-end (browse → cart → order → payment → shipment)
3. ✅ Saga pattern successfully handles distributed transactions with automatic compensation
4. ✅ Circuit breaker prevents cascading failures during service unavailability
5. ✅ GraphQL API provides flexible product queries
6. ✅ JWT authentication secures all protected endpoints
7. ✅ System can be deployed using Docker Compose with single command
8. ✅ Comprehensive documentation enables easy setup and understanding

---

## 9. Assumptions and Constraints

### 9.1 Assumptions
- JDK 17+ and Docker are available in deployment environment
- PostgreSQL 15+ supports all required features
- Network connectivity between services is reliable
- Users have modern web browsers (Chrome, Firefox, Safari, Edge)
- Simulated external integrations (payment, shipping, notifications) are acceptable for demonstration

### 9.2 Constraints
- **Resource Constraints**: System requires 8GB+ RAM for running 8 databases + Kafka
- **Port Requirements**: Needs ports 5432-5439, 8080-8088, 9092, 2181, 5173 available
- **Time Constraints**: Advanced features deferred to maintain project timeline
- **Technology Constraints**: Limited to Java/Spring Boot ecosystem for backend
- **Budget Constraints**: Uses only free and open-source technologies

---

## 10. Conclusion

OpenShop demonstrates a production-grade microservices e-commerce platform implementing industry-standard architectural patterns. The system scope focuses on core e-commerce functionality while deliberately excluding advanced features and real external integrations to maintain project feasibility.

The defined scope achieves a balance between:
- **Complexity**: Sufficient to demonstrate microservices patterns (8 services)
- **Feasibility**: Achievable within academic project timeline
- **Learning Value**: Covers distributed transactions, fault tolerance, and API design
- **Practical Application**: Simulates real-world e-commerce challenges

This scope provides a solid foundation for evaluating service design and implementation competencies while maintaining realistic project boundaries.

---

**Document Status**: Final  
**Last Updated**: November 28, 2025  
**Version**: 1.0
