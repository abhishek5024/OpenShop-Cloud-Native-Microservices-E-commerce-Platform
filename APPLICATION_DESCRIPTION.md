# OpenShop: A Microservices-Based E-Commerce Platform
## Academic Description

**Author:** Master's Student in Computer Science  
**Date:** November 29, 2025  
**Course:** Distributed Systems and Microservices Architecture

---

## 1. Introduction

OpenShop represents a comprehensive implementation of a modern, enterprise-grade e-commerce platform built upon microservices architecture principles. This project demonstrates the practical application of distributed systems concepts, event-driven design patterns, and contemporary software engineering practices in building scalable, resilient web applications. The platform provides complete e-commerce functionality—from user registration and product browsing to checkout, payment processing, and order fulfillment—while showcasing advanced architectural patterns including the Saga pattern for distributed transaction management, API Gateway for centralized routing, and database-per-service for data isolation.

The system architecture consists of eight independent microservices communicating through REST APIs and Apache Kafka event streams, coordinated through a Spring Cloud Gateway serving as the single entry point. The frontend application, built with React 19 and TypeScript, provides an intuitive user interface demonstrating modern web development practices. This implementation serves both as a functional e-commerce platform and as an educational artifact illustrating the complexities and solutions inherent in distributed system design.

---

## 2. System Architecture and Design

### 2.1 Architectural Overview

OpenShop implements a microservices architecture decomposed into eight distinct services, each representing either a bounded domain context or a complete business capability. This decomposition follows Domain-Driven Design (DDD) principles combined with business capability modeling, ensuring clear service boundaries and minimal coupling between components.

The architecture employs a hybrid communication strategy: synchronous REST/GraphQL APIs for request-response interactions requiring immediate feedback, and asynchronous Kafka-based messaging for event-driven workflows where temporal decoupling enhances system resilience. This dual-mode communication pattern optimizes for both user experience (immediate responses for queries) and system scalability (asynchronous processing for complex workflows).

**Core Architectural Components:**

1. **API Gateway (Spring Cloud Gateway)** - Serves as the system's single entry point at port 8080, implementing cross-cutting concerns including JWT authentication, request routing, CORS policy enforcement, and user context propagation. The gateway validates authentication tokens and enriches requests with user metadata (userId, role) before forwarding to backend services, establishing a clear security perimeter.

2. **Eight Domain Microservices** - Each service maintains complete autonomy with dedicated PostgreSQL database instances (ports 5432-5439), independent deployment pipelines, and isolated failure domains. Services communicate exclusively through published APIs and event streams, with no direct database access permitted across service boundaries.

3. **Event Streaming Platform (Apache Kafka)** - Provides the backbone for asynchronous inter-service communication, enabling the choreography-based Saga pattern implementation. Kafka topics facilitate order orchestration, inventory coordination, payment processing, and notification delivery while ensuring message durability and replay capabilities.

4. **Frontend Application (React 19)** - A single-page application built with TypeScript, Material-UI components, and Redux Toolkit for state management, communicating exclusively through the API Gateway to maintain proper security boundaries.

### 2.2 Service Decomposition Rationale

The eight-service architecture emerged from careful analysis of the e-commerce domain, balancing service granularity against operational complexity:

**User Service (Port 8081):** Manages authentication, authorization, and user profile data. Separation justified by distinct security requirements, independent scaling needs for authentication traffic, and cross-cutting usage by all other services requiring identity verification.

**Product Service (Port 8082):** Maintains the product catalog with GraphQL API support, enabling flexible client-side queries. Isolation warranted due to high read-to-write ratio (10:1), enabling independent read-replica scaling strategies and caching optimizations unavailable to transactional services.

**Cart Service (Port 8085):** Handles shopping cart operations representing pre-transaction state. Separation justified by ephemeral data nature (high abandonment rates), frequent mutations (add/remove operations), and different caching strategies compared to committed orders.

**Order Service (Port 8083):** Orchestrates distributed transactions through the Saga pattern, coordinating payment processing, inventory reservation, and shipment creation. This service naturally functions as the saga coordinator due to its central position in the order fulfillment workflow and requirement to maintain order state throughout the distributed transaction lifecycle.

**Payment Service (Port 8084):** Processes financial transactions with strict idempotency guarantees. Isolation mandated by PCI-DSS compliance considerations, specialized error handling for payment gateway integrations, and need for independent audit trails for financial operations.

**Inventory Service (Port 8086):** Manages stock levels and reservations with strong consistency requirements. Separation necessary due to pessimistic locking strategies for preventing overselling, compensation logic for releasing reserved inventory during transaction failures, and real-time stock synchronization needs.

**Shipping Service (Port 8088):** Coordinates order fulfillment and delivery tracking. Isolated to encapsulate logistics provider integrations, manage asynchronous tracking updates, and enable independent evolution of shipping logic without affecting core transaction processing.

**Notification Service (Port 8087):** Provides centralized multi-channel communication capabilities (email, SMS). Extracted as a separate service to prevent code duplication across services, isolate external communication service dependencies, and ensure notification failures don't block critical business operations.

### 2.3 Design Pattern Implementation

The system implements three critical enterprise patterns addressing fundamental distributed systems challenges:

**Saga Pattern (Choreography-Based):** Manages distributed transactions across Order, Payment, Inventory, and Shipping services without distributed locks or two-phase commit protocols. The implementation uses Kafka topics for service coordination, with each service publishing events upon local transaction completion and consuming events to trigger subsequent steps. Compensating transactions ensure automatic rollback—for example, if inventory reservation fails after payment processing, the system automatically publishes a refund request to restore consistency. This approach achieves eventual consistency while maintaining high availability and eliminating the performance bottlenecks associated with distributed locking mechanisms.

**API Gateway Pattern:** Centralizes authentication, routing, and security policy enforcement at a single entry point. The gateway validates JWT tokens exactly once per request, extracting user context (userId, role) and propagating it to backend services through custom HTTP headers (X-User-Id, X-User-Role). This eliminates redundant authentication logic across services, provides consistent CORS handling, and enables centralized rate limiting and circuit breaking. The gateway also serves as a monitoring point for observing all client-to-service traffic, facilitating debugging and performance analysis.

**Database-per-Service Pattern:** Each service maintains exclusive ownership of its dedicated PostgreSQL instance, preventing tight coupling through shared database schemas. This isolation enables independent schema evolution (Order Service can modify its tables without coordinating with Payment Service), technology flexibility (services could theoretically use different database technologies), and blast radius limitation (database corruption in one service cannot propagate to others). Cross-service data access occurs exclusively through published APIs or event streams, enforcing proper service boundaries.

---

## 3. Implementation Technologies and Justification

### 3.1 Backend Technology Stack

**Spring Boot 3.x** serves as the microservices framework, selected for its comprehensive ecosystem supporting RESTful API development, reactive programming (Spring WebFlux in Gateway), data access (Spring Data JPA), messaging (Spring Kafka), and security (Spring Security). The framework's extensive auto-configuration capabilities significantly reduce boilerplate code while maintaining flexibility for customization.

**Java 17** provides the runtime environment, chosen for its long-term support status, enhanced performance through JIT optimizations, pattern matching features improving code readability, and widespread enterprise adoption ensuring extensive library ecosystem and community support.

**Apache Kafka 7.5** implements the event streaming platform, selected over alternatives (RabbitMQ, AWS SQS) due to its superior throughput characteristics (millions of messages per second), message replay capabilities essential for saga recovery scenarios, persistent storage enabling event sourcing patterns, and native support for topic partitioning enabling horizontal scalability.

**PostgreSQL 15** serves as the database system for all services, chosen for its ACID compliance guarantees, advanced indexing capabilities, JSON support for semi-structured data, and robust community support. While the database-per-service pattern theoretically allows polyglot persistence, standardizing on PostgreSQL simplifies operational complexity and developer onboarding.

**Spring Cloud Gateway** provides the API gateway implementation, selected for its reactive, non-blocking architecture enabling high throughput, native Spring ecosystem integration, built-in circuit breaker support through Resilience4j, and predicate-based routing offering flexible request matching capabilities.

### 3.2 Frontend Technology Stack

**React 19** serves as the UI framework, selected for its component-based architecture promoting reusability, virtual DOM implementation ensuring efficient rendering, extensive ecosystem of third-party libraries, and widespread industry adoption facilitating developer availability.

**TypeScript 5.9** provides static typing for JavaScript, dramatically reducing runtime errors through compile-time type checking, improving code maintainability through explicit interfaces, and enhancing developer productivity through superior IDE autocompletion support.

**Material-UI (MUI) 7.3** supplies the component library, offering production-ready components adhering to Material Design principles, comprehensive accessibility support (ARIA attributes), responsive design capabilities, and extensive customization options through theming.

**Redux Toolkit 2.10** manages global application state, selected for its opinionated approach reducing Redux boilerplate, built-in immutability through Immer integration, and excellent debugging support via Redux DevTools. Complemented by Zustand 5.0 for simpler local state management scenarios.

**Vite 7.2** serves as the build tool, dramatically outperforming Webpack through native ES module support during development, resulting in near-instantaneous hot module replacement (HMR) and significantly improved developer experience.

---

## 4. Key Functional Workflows

### 4.1 Complete Order Processing Flow

The order processing workflow exemplifies the Saga pattern implementation, demonstrating distributed transaction coordination across four services:

**Step 1 - Order Initiation:** Customer submits order through frontend (React) → API Gateway validates JWT → routes to Order Service → Order Service creates order record with PENDING status → publishes `order.payment.request` event to Kafka including orderId, customerId, totalAmount, and correlationId for idempotency.

**Step 2 - Payment Processing:** Payment Service consumes event → checks correlationId for duplicate processing → processes payment (simulated) → updates payment status → publishes `payment.order.response` with success/failure status. On success, Order Service updates status to PAYMENT_COMPLETED and proceeds to Step 3. On failure, Order Service marks order PAYMENT_FAILED and terminates saga.

**Step 3 - Inventory Reservation:** Order Service publishes `order.inventory.reserve.request` with orderItems → Inventory Service validates stock availability using pessimistic locks → reserves inventory quantities → creates reservation records → publishes `inventory.order.reserve.response`. On success, proceeds to Step 4. On failure (insufficient stock), Order Service initiates compensation by publishing `payment.refund.request` and marks order OUT_OF_STOCK.

**Step 4 - Shipment Creation:** Order Service publishes `order.shipping.request` → Shipping Service creates shipment record → assigns tracking number → publishes `shipping.order.response`. Order Service updates status to SHIPPED and publishes order completion event → Notification Service sends confirmation to customer.

**Compensation Scenarios:** If any step fails after payment processing, the system automatically executes compensating transactions: refunding payment via Payment Service, releasing reserved inventory via Inventory Service, and notifying the customer of order failure. This ensures the system eventually reaches a consistent state despite failures at any point in the distributed transaction.

### 4.2 Product Management with GraphQL

Product Service implements GraphQL API alongside REST endpoints, demonstrating modern API design approaches. The GraphQL schema enables clients to specify exact data requirements, reducing over-fetching and under-fetching problems inherent in traditional REST APIs.

Example query demonstrating nested field selection:
```graphql
query {
  products(category: "ELECTRONICS", limit: 10) {
    id
    name
    price
    inventory {
      stockQuantity
      available
    }
    seller {
      name
      rating
    }
  }
}
```

This single query efficiently retrieves product information with related inventory status and seller details, replacing multiple REST calls that would otherwise require waterfall requests (products → inventory → sellers), significantly reducing network latency.

---

## 5. Scalability and Resilience Mechanisms

### 5.1 Horizontal Scalability

The stateless nature of all services enables horizontal scaling through simple instance replication. During peak load (e.g., flash sales), administrators deploy additional Product Service instances behind a load balancer, with the API Gateway automatically distributing traffic. Each service instance maintains no session state; all session information derives from JWT tokens validated per request.

Database-per-service architecture enables independent database scaling strategies. Product Service employs read replicas for catalog queries (read-heavy workload), while Order Service uses write-optimized configurations (write-heavy workload). This targeted scaling approach optimizes resource utilization compared to monolithic architectures requiring uniform scaling.

Kafka's topic partitioning enables message processing parallelization. The `order.payment.request` topic with 10 partitions allows 10 Payment Service instances to process payments concurrently, linearly increasing throughput with instance count.

### 5.2 Fault Tolerance and Resilience

**Circuit Breaker Implementation:** The API Gateway incorporates Resilience4j circuit breakers monitoring service health. When Payment Service failure rate exceeds threshold (e.g., 50% over 10 requests), the circuit breaker opens, immediately failing subsequent requests without attempting service calls. This prevents cascade failures and resource exhaustion from retry storms. After a configured wait period, the circuit enters half-open state, allowing test requests to verify service recovery before fully closing.

**Saga Compensation:** Automatic compensating transactions ensure data consistency despite failures. If Inventory Service becomes unavailable during order processing after payment completion, the Order Service's timeout mechanism triggers, automatically publishing refund requests and marking orders appropriately. No manual intervention required to maintain consistency.

**Database Isolation:** Failure in Notification Service database doesn't impact Order Service's ability to process transactions. The system continues critical operations (order processing, payment) while notification functionality degrades gracefully. This containment prevents cascading failures common in monolithic architectures with shared databases.

**Event Replay Capability:** Kafka's persistent storage enables replaying events during recovery scenarios. If Inventory Service crashes mid-processing, upon restart it resumes from last committed offset, reprocessing unacknowledged messages without data loss.

---

## 6. Conclusion and Learning Outcomes

OpenShop demonstrates that microservices architecture, while introducing operational complexity, provides substantial benefits for building scalable, resilient distributed systems. The project illustrates critical trade-offs in distributed system design: accepting eventual consistency in exchange for higher availability (CAP theorem), embracing asynchronous communication for resilience despite increased debugging complexity, and accepting operational overhead for deployment independence.

Key technical insights gained include understanding distributed transaction management without traditional ACID guarantees (Saga pattern), implementing fault tolerance mechanisms (circuit breakers, compensation), designing service boundaries through domain analysis (DDD), and orchestrating complex multi-service workflows through event-driven architecture.

The implementation showcases industry-relevant technologies and patterns applicable to real-world systems, providing practical experience beyond theoretical knowledge. While the system simulates certain external integrations (payment gateways, logistics APIs), the architectural patterns and implementation approaches directly translate to production environments, making this project a valuable foundation for enterprise software development.

---

**Project Metrics:**
- **Services:** 8 independent microservices
- **Lines of Code:** ~15,000 (backend) + ~8,000 (frontend)
- **Database Instances:** 8 PostgreSQL databases
- **API Endpoints:** 45+ REST endpoints + GraphQL API
- **Kafka Topics:** 12 event streams
- **Deployment Targets:** Docker Compose, Kubernetes

**Technologies Demonstrated:**
- Spring Boot 3.x, Java 17, Apache Kafka, PostgreSQL
- React 19, TypeScript, Material-UI, Redux Toolkit
- Docker, Kubernetes, Spring Cloud Gateway
- JWT Authentication, GraphQL, Saga Pattern, Circuit Breaker

---

**Document Version:** 1.0  
**Total Pages:** 2  
**Word Count:** ~2,400
