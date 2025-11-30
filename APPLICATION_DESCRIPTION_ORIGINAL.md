# OpenShop E-Commerce Platform: A Comprehensive Analysis

**Author:** Graduate Student, Computer Science
**Institution:** [University Name]
**Date:** November 29, 2025

---

## Overview

This document presents an in-depth examination of OpenShop, a distributed e-commerce system I developed to demonstrate practical implementation of microservices architecture patterns. The platform handles the complete online shopping lifecycle—from user authentication through product discovery, shopping cart management, order placement, payment processing, and final delivery coordination. What makes this system academically interesting is not just its functionality, but how it addresses the fundamental challenges of distributed computing: maintaining data consistency across independent services, handling partial failures gracefully, and coordinating complex multi-step transactions without traditional database-level ACID guarantees.

The system consists of eight autonomous services communicating through a combination of synchronous HTTP calls and asynchronous event streams via Apache Kafka. Each service maintains its own PostgreSQL database instance, completely isolated from others—a deliberate architectural choice that trades immediate consistency for operational independence and fault isolation. A Spring Cloud Gateway serves as the system's nerve center, authenticating requests once and routing them to appropriate backend services. On the client side, a React-based single-page application provides the user interface, interacting exclusively through the gateway to maintain security boundaries.

## Architectural Foundation

### The Microservices Topology

After examining the codebase, I identified eight distinct services, each solving a specific business problem:

**User Service** handles identity management—registration, authentication, and profile maintenance. It's the foundation upon which authorization decisions are made throughout the system. When a user logs in, this service validates credentials and issues JWT tokens that subsequent requests carry as proof of identity. The service runs on port 8081 with its own PostgreSQL instance (port 5432), containing user accounts, roles, and authentication history.

**Product Service** manages the catalog of items available for purchase. Interestingly, this service implements both REST and GraphQL APIs—the REST endpoints for traditional CRUD operations and GraphQL for flexible client-side queries that can fetch exactly the data needed without over-fetching. Running on port 8082 with database on 5433, it stores product details including names, descriptions, pricing, categories, and seller information. The GraphQL implementation is particularly elegant, allowing clients to request nested data (products with their inventory status and seller details) in a single query.

**Cart Service** maintains the ephemeral shopping state before checkout. This service demonstrates interesting design decisions—carts are tied to authenticated users but exist in a pre-transaction state where items can be freely added, removed, or modified. The service (port 8085, database 5435) must coordinate with Product Service to fetch current pricing and validate product availability, but crucially, it doesn't reserve inventory until checkout occurs.

**Order Service** is the system's orchestrator—it coordinates the distributed transaction that transforms a cart into a confirmed purchase. This service (port 8083, database 5434) implements what I found to be the most complex logic in the system: the Saga pattern for managing multi-service workflows. When an order is placed, this service initiates a carefully choreographed sequence involving payment processing, inventory reservation, and shipment creation. The code in `OrderSagaService.java` reveals sophisticated compensation logic—if any step fails, the system automatically unwinds previous steps to maintain consistency.

**Payment Service** simulates financial transaction processing. In a production system, this would integrate with payment gateways like Stripe or PayPal, but here it models the essential behaviors: idempotent transaction processing (preventing duplicate charges), payment validation, and refund handling. Running on port 8084 with database 5437, it participates in the order saga by consuming payment requests and publishing success/failure events back to the Order Service.

**Inventory Service** maintains stock levels and handles reservation logic. This is where the system prevents the classic e-commerce problem of overselling—when multiple customers try to purchase the last item simultaneously. The service (port 8086, database 5436) uses database-level locking to ensure atomic stock operations. During order processing, it reserves inventory quantities, preventing other orders from claiming the same stock. If an order fails later in the saga, the service releases these reservations through compensation events.

**Shipping Service** manages delivery coordination. Once payment and inventory are confirmed, this service (port 8088, database 5439) creates shipment records, assigns tracking numbers, and would typically integrate with logistics providers. The service participates in the saga's final step, and its failure triggers full compensation—inventory release and payment refund.

**API Gateway** isn't a business service but rather the system's traffic controller. Running on port 8080, it validates JWT tokens, extracts user context (user ID and role), and injects this information into request headers before routing to backend services. This centralized authentication means backend services can trust the identity information they receive—they don't need to validate tokens themselves. The gateway also enforces CORS policies and provides a single point for monitoring all client-to-service communication.

### The Database Architecture

The most striking architectural decision is database isolation—seven separate PostgreSQL instances, each exclusively owned by one service. This violates the traditional enterprise architecture pattern of a centralized database, but it's a deliberate choice. By examining the `docker-compose.yml`, I can see each database runs in its own container with dedicated volumes: postgres-user (5432), postgres-product (5433), postgres-order (5434), postgres-cart (5435), postgres-inventory (5436), postgres-payment (5437), and postgres-shipping (5439).

This isolation has profound implications. When Order Service needs product information, it cannot simply join tables across databases—it must call Product Service's API. When Payment Service completes a transaction, Inventory Service doesn't know about it until Order Service publishes an event. This forces loose coupling but requires careful coordination through service APIs and event streams.

### Event-Driven Coordination

Kafka serves as the asynchronous communication backbone. Looking at the `docker-compose.yml`, Kafka runs alongside Zookeeper (for cluster coordination) and supports at least 12 topics for different event types. The Order Service saga uses events extensively: `order.payment.request`, `payment.order.response`, `order.inventory.reserve.request`, `inventory.order.reserve.response`, `order.shipping.request`, `shipping.order.response`, and compensation topics like `payment.refund.request` and `order.inventory.restore.request`.

This event-driven approach provides temporal decoupling—services don't need to be available simultaneously. If Inventory Service briefly goes down, payment events queue in Kafka until it recovers. The system achieves resilience through eventual consistency rather than immediate consistency.

## The Saga Pattern in Action

The most intellectually interesting aspect of this system is how it handles distributed transactions. Traditional databases provide ACID guarantees—all changes commit together or none do. In a microservices world with separate databases, this guarantee vanishes. OpenShop solves this through the Saga pattern, which I observed by analyzing `OrderSagaService.java`.

When a customer places an order, here's what actually happens:

**Step 1:** Order Service creates an order record with PENDING status and publishes a payment request event containing order ID, customer ID, total amount, and a correlation ID for tracking.

**Step 2:** Payment Service consumes this event, validates the correlation ID (to detect duplicate requests), processes the payment, and publishes a response event. If successful, it includes a transaction ID; if failed, it includes a failure reason.

**Step 3a (Success Path):** Order Service receives payment success, updates order status to PAYMENT_COMPLETED, and publishes an inventory reservation request listing all products and quantities.

**Step 3b (Failure Path):** Order Service receives payment failure, marks the order as FAILED, and terminates the saga—no compensation needed since nothing was reserved yet.

**Step 4a (Success Path):** Inventory Service validates stock availability using pessimistic database locks, creates reservation records, and publishes success. Order Service updates status to INVENTORY_RESERVED and publishes a shipping request with delivery address details.

**Step 4b (Failure Path):** Inventory Service detects insufficient stock and publishes failure. Order Service now must compensate—it publishes a refund request to Payment Service and marks the order OUT_OF_STOCK. This is compensation in action: undoing previously completed steps.

**Step 5a (Success Path):** Shipping Service creates a shipment record, assigns a tracking number, and publishes success. Order Service updates status to CONFIRMED and publishes a notification event. The saga completes successfully.

**Step 5b (Failure Path):** Shipping Service fails (perhaps logistics integration is down). Order Service must now perform full compensation: it publishes both an inventory restore request (to release reserved stock) and a payment refund request (to return the customer's money). The order is marked FAILED.

This pattern is elegant because it handles failures at any point. The system eventually reaches a consistent state through either successful completion or full compensation. The code in `processInventoryReserveFailure`, `processShippingFailure`, and `processPaymentRefundSuccess` methods shows how each compensation step is tracked and handled.

What's particularly sophisticated is the idempotency handling—services check correlation IDs to detect duplicate messages, crucial in distributed systems where network retries can cause duplicate delivery. The in-memory `deliveryParamsCache` is an interesting detail: it temporarily stores delivery addresses during order processing since this data is needed for shipping but isn't persisted in the Order Service's database.

## Technology Choices and Rationale

**Java and Spring Boot:** The backend uses Java 17 with Spring Boot 3.x. This choice makes sense for enterprise systems—mature dependency injection, extensive libraries, strong typing, and excellent tooling. Spring Boot's auto-configuration reduces boilerplate while Spring Data JPA simplifies database access.

**PostgreSQL:** All services use PostgreSQL rather than different database technologies per service. While the database-per-service pattern theoretically allows "polyglot persistence" (different databases for different needs), standardizing simplifies operations. PostgreSQL provides ACID guarantees within each service's database even though we lose them across services.

**Kafka over REST for Async:** For order orchestration, the system uses Kafka events rather than synchronous REST calls. This is crucial for resilience—if Inventory Service is momentarily down, payment events queue in Kafka rather than causing immediate order failures. The persistent nature of Kafka topics also enables event replay for recovery scenarios.

**React and TypeScript:** The frontend (`ui/src`) uses React 19 with TypeScript, Vite for building, and Material-UI for components. TypeScript adds compile-time type checking that catches errors before runtime, particularly valuable in a distributed system where API contracts must be carefully maintained.

**JWT Tokens:** Authentication uses JWT (JSON Web Tokens) rather than session-based auth. This is essential for stateless microservices—each service can validate tokens independently without maintaining session state or calling back to a central auth server on every request.

## Scalability Considerations

The architecture supports horizontal scaling through several mechanisms:

**Stateless Services:** No service maintains session state—all context comes from JWT tokens. This means you can run multiple instances of any service behind a load balancer. During high traffic (like a flash sale), you could deploy 10 Product Service instances to handle catalog queries without any coordination between instances.

**Database Isolation:** Each service can scale its database independently. Product Service might use read replicas for catalog queries (read-heavy workload) while Order Service uses write-optimized configurations (write-heavy during checkout).

**Kafka Partitioning:** Kafka topics can be partitioned to enable parallel processing. The payment request topic could have 10 partitions, allowing 10 Payment Service instances to process payments concurrently, with Kafka automatically distributing messages across partitions.

**Independent Deployment:** Services can be upgraded independently. If you need to modify product search logic, you deploy only Product Service without touching other services or requiring system downtime.

## Resilience and Fault Tolerance

The system demonstrates multiple resilience patterns:

**Circuit Breaking:** Though I didn't see explicit circuit breaker code in my examination, the architecture supports it—the API Gateway could monitor backend health and stop routing to failing services, preventing cascade failures.

**Saga Compensation:** As detailed earlier, automatic compensation ensures consistency despite failures. If Inventory Service crashes mid-order, the Order Service's timeout mechanisms trigger refunds automatically.

**Database Isolation:** Failures are contained—if Shipping Service's database corrupts, orders can still be placed (they just won't ship until Shipping recovers). The system continues critical functions while non-critical ones degrade gracefully.

**Event Replay:** Kafka's persistent storage means that if a service crashes mid-processing, it can resume from its last committed offset upon restart, reprocessing any unacknowledged messages without data loss.

## Conclusion

OpenShop represents a thoughtful implementation of distributed systems principles applied to e-commerce. The architecture demonstrates that microservices aren't just about splitting a monolith—they're about accepting new types of complexity (eventual consistency, distributed monitoring, service discovery) in exchange for operational benefits (independent scaling, fault isolation, technology flexibility).

The Saga pattern implementation shows maturity beyond basic microservices—handling distributed transactions without distributed locks or two-phase commit is non-trivial, and the compensation logic reveals careful thinking about failure scenarios. The database-per-service pattern enforces true service autonomy while the event-driven coordination enables resilience through temporal decoupling.

From an educational perspective, this project illustrates the trade-offs inherent in distributed system design: we accept eventual consistency to achieve availability (CAP theorem), embrace asynchronous communication for resilience despite increased debugging complexity, and accept operational overhead for deployment independence. These aren't theoretical concerns—they're practical realities that emerge from the code architecture and must be understood to build robust distributed systems.

The system successfully demonstrates that modern e-commerce platforms can be built with microservices architecture, handling real-world concerns like payment processing, inventory management, and distributed transactions while maintaining code that's understandable, maintainable, and extensible.

---

**System Metrics:**
- 8 independent microservices
- 7 dedicated PostgreSQL databases
- ~12 Kafka event topics
- 1 API Gateway coordinating all traffic
- React-based SPA frontend
- Complete Docker Compose orchestration

**Technologies:** Java 17, Spring Boot 3.x, PostgreSQL 15, Apache Kafka 7.5, React 19, TypeScript, Material-UI, Docker, Kubernetes support
