# Complete Guide to Saga Pattern Implementation in OpenShop
## Understanding the Saga Pattern (Without Apache Camel Knowledge Required)

---

## Table of Contents
1. [What is the Saga Pattern?](#what-is-the-saga-pattern)
2. [Why Do We Need It?](#why-do-we-need-it)
3. [The OpenShop Order Flow](#the-openshop-order-flow)
4. [Understanding Apache Camel Basics](#understanding-apache-camel-basics)
5. [Complete Implementation Walkthrough](#complete-implementation-walkthrough)
6. [Code Deep Dive with Examples](#code-deep-dive-with-examples)
7. [Error Handling & Compensation](#error-handling--compensation)
8. [Key Features Implemented](#key-features-implemented)

---

## What is the Saga Pattern?

### The Problem
Imagine you're ordering a product online. The system needs to:
1. Create an order record
2. Charge your credit card
3. Reserve the product from inventory
4. Confirm the order

**What happens if step 3 fails?** You've already been charged (step 2)! This is a problem.

### The Solution: Saga Pattern
A **Saga** is a sequence of local transactions where:
- Each step can succeed or fail independently
- If any step fails, **compensation actions** undo the previous successful steps
- Think of it like "Ctrl+Z" for distributed systems

### Two Types of Saga Patterns

#### 1. **Choreography** (Dance-based)
Services communicate through events, each knowing what to do next.

```
Order Service publishes "OrderCreated" event
  ↓
Payment Service listens, processes payment, publishes "PaymentCompleted"
  ↓
Inventory Service listens, reserves stock, publishes "StockReserved"
```

**Pros:** Loose coupling, no central controller
**Cons:** Hard to understand the full flow, difficult to debug

#### 2. **Orchestration** (Conductor-based) ← **OpenShop Uses This**
One service (orchestrator) coordinates all steps.

```
Order Service (Orchestrator)
  → Calls Payment Service
  → Calls Inventory Service
  → Completes or Compensates
```

**Pros:** Easy to understand, centralized control, easier to debug
**Cons:** Orchestrator can become a bottleneck

---

## Why Do We Need It?

### Without Saga Pattern (Problematic)

```java
// ❌ Naive approach - no compensation
public Order placeOrder(Cart cart) {
    Order order = createOrder(cart);              // Step 1
    processPayment(order);                         // Step 2
    reserveInventory(order);                       // Step 3 - FAILS!
    
    // Problem: Payment was processed but inventory unavailable
    // Customer charged but no product!
}
```

### With Saga Pattern (Correct)

```java
// ✅ Saga approach - with compensation
public Order placeOrder(Cart cart) {
    Order order = createOrder(cart);               // Step 1
    
    try {
        processPayment(order);                     // Step 2
        reserveInventory(order);                   // Step 3 - FAILS!
    } catch (Exception e) {
        // Compensation: Undo step 2
        refundPayment(order);                      // 💰 Money returned!
        throw new RuntimeException("Order failed");
    }
    
    return order;
}
```

---

## The OpenShop Order Flow

### Happy Path (Everything Succeeds) ✅

```
Customer → Cart Service (has items in cart)
              ↓
Order Service receives "Place Order" request
              ↓
    ┌─────────────────────────────────────┐
    │   SAGA ORCHESTRATION STARTS         │
    └─────────────────────────────────────┘
              ↓
    Step 1: Create Order (status: CREATED)
              ↓
    Step 2: Process Payment → Payment Service
              ↓
         Payment SUCCESS ✅
              ↓
    Step 3: Reserve Inventory → Inventory Service
              ↓
         For each product:
           - Check stock available
           - Reduce quantity
              ↓
         All inventory reserved ✅
              ↓
    Step 4: Complete Order (status: CONFIRMED)
              ↓
    Step 5: Clear Customer's Cart
              ↓
    🎉 ORDER SUCCESSFUL
```

### Failure Path (Payment Fails) ❌

```
Customer → Cart Service (has items in cart)
              ↓
Order Service receives "Place Order" request
              ↓
    Step 1: Create Order (status: CREATED)
              ↓
    Step 2: Process Payment → Payment Service
              ↓
         Payment FAILED ❌
              ↓
    ┌─────────────────────────────────────┐
    │   COMPENSATION STARTS               │
    └─────────────────────────────────────┘
              ↓
    No payment to refund (never succeeded)
              ↓
    Update Order status: FAILED_PAYMENT
              ↓
    💔 ORDER FAILED (Cart remains intact)
```

### Failure Path (Inventory Fails) ❌

```
Customer → Cart Service (has items in cart)
              ↓
Order Service receives "Place Order" request
              ↓
    Step 1: Create Order (status: CREATED)
              ↓
    Step 2: Process Payment → Payment Service
              ↓
         Payment SUCCESS ✅
              ↓
    Step 3: Reserve Inventory → Inventory Service
              ↓
         Product 1: Reserved ✅
         Product 2: Reserved ✅
         Product 3: OUT OF STOCK ❌
              ↓
    ┌─────────────────────────────────────┐
    │   COMPENSATION STARTS               │
    └─────────────────────────────────────┘
              ↓
    Compensate Payment: Refund → Payment Service
              ↓
         💰 Money refunded ✅
              ↓
    Compensate Inventory: Restore stock
              ↓
         Product 1: Stock restored ✅
         Product 2: Stock restored ✅
              ↓
    Update Order status: FAILED_INVENTORY
              ↓
    💔 ORDER FAILED (Cart remains intact)
```

---

## Understanding Apache Camel Basics

### What is Apache Camel?

**Apache Camel** is like a **smart delivery system** for messages between services. Think of it as a postal service that:
- Routes messages from point A to point B
- Handles errors and retries automatically
- Supports different message formats
- Provides built-in patterns (like Saga)

### Key Camel Concepts (Simplified)

#### 1. **Route**
A route is like a pipeline for messages.

```java
from("direct:start")      // Entry point
  .to("http://api")       // Call an API
  .to("database")         // Save to database
```

Think of it like:
```
Customer Request → [Process] → [Save] → Response
```

#### 2. **Direct Endpoint**
A direct endpoint is like an internal function call within Camel.

```java
from("direct:processPayment")  // Define a route
  .bean(paymentProcessor)      // Call Java code
  
// Call it from another route:
.to("direct:processPayment")   // Execute the route
```

#### 3. **Exchange**
An Exchange is like a package containing:
- **Body**: The main data (e.g., Order object)
- **Headers**: Metadata (e.g., orderId, userId)
- **Properties**: Internal data stored during processing

```java
// Exchange contains:
{
  body: Order { id: "123", totalPrice: 99.99 },
  headers: { userId: "456", orderId: "123" },
  properties: { deductedProducts: [product1, product2] }
}
```

#### 4. **Processor**
A Processor is Java code that manipulates the Exchange.

```java
public class PaymentProcessor implements Processor {
    public void process(Exchange exchange) {
        Order order = exchange.getIn().getBody(Order.class);
        // Process payment logic
        exchange.getIn().setHeader("paymentSuccess", true);
    }
}
```

#### 5. **Saga in Camel**
Camel's Saga provides built-in compensation handling.

```java
.saga()  // Start saga
  .compensation("direct:compensate")  // Define what to do if it fails
  .step1()
  .step2()
```

If step2 fails, Camel automatically calls the compensation route.

---

## Complete Implementation Walkthrough

### Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│                     Order Service                            │
│  ┌────────────────────────────────────────────────────┐     │
│  │         OrderSagaRoute (Camel Route)               │     │
│  │                                                     │     │
│  │  ┌──────────────┐  ┌──────────────┐  ┌─────────┐ │     │
│  │  │ Init Saga    │→ │   Payment    │→ │Inventory│ │     │
│  │  │  Processor   │  │  Processor   │  │Processor│ │     │
│  │  └──────────────┘  └──────────────┘  └─────────┘ │     │
│  │         ↓                  ↓               ↓       │     │
│  │  If any step fails:                                │     │
│  │         ↓                  ↓               ↓       │     │
│  │  ┌──────────────┐  ┌──────────────┐              │     │
│  │  │Payment Comp  │  │Inventory Comp│              │     │
│  │  │  Processor   │  │  Processor   │              │     │
│  │  └──────────────┘  └──────────────┘              │     │
│  └────────────────────────────────────────────────────┘     │
└─────────────────────────────────────────────────────────────┘
                    ↓                      ↓
      ┌─────────────────────┐    ┌─────────────────────┐
      │  Payment Service     │    │ Inventory Service   │
      │  - Charge payment    │    │ - Reserve stock     │
      │  - Refund payment    │    │ - Restore stock     │
      └─────────────────────┘    └─────────────────────┘
```

---

## Code Deep Dive with Examples

### 1. Entry Point: OrderService.placeCartOrder()

**Location:** `orderservice/src/main/java/com/openshop/orderservice/service/OrderService.java`

```java
@Service
@RequiredArgsConstructor
public class OrderService {
    private final ProducerTemplate camelProducerTemplate;
    
    public Order placeCartOrder(CartDTO cart) {
        // Step 1: Convert cart items to order items
        List<OrderItem> orderItems = cart.getItems().stream()
            .map(item -> OrderItem.builder()
                .productId(UUID.fromString(item.getProductId()))
                .quantity(item.getQuantity())
                .price(item.getPrice())
                .build())
            .toList();

        // Step 2: Calculate total price
        double totalPrice = orderItems.stream()
            .mapToDouble(i -> i.getPrice() * i.getQuantity())
            .sum();

        // Step 3: Create order object
        Order order = Order.builder()
            .userId(cart.getUserId())
            .totalPrice(totalPrice)
            .status("CREATED")
            .createdAt(LocalDateTime.now())
            .items(orderItems)
            .build();

        // Step 4: Save to database (generates ID)
        orderRepository.save(order);
        
        // Step 5: Prepare headers for Camel
        Map<String, Object> headers = new HashMap<>();
        headers.put("orderId", order.getId());
        headers.put("userId", order.getUserId());
        
        try {
            // Step 6: Send to Camel Saga Route
            Order confirmedOrder = camelProducerTemplate.requestBodyAndHeaders(
                "direct:placeOrderSaga",  // Camel route name
                order,                     // Body (the order)
                headers,                   // Headers (metadata)
                Order.class                // Expected return type
            );
            
            // Step 7: Clear cart if successful
            if ("CONFIRMED".equals(confirmedOrder.getStatus())) {
                clearCart(cart.getUserId());
            }
            
            return confirmedOrder;
            
        } catch (Exception e) {
            // Step 8: Handle saga failure
            Order failedOrder = orderRepository.findById(order.getId())
                .orElse(order);
            
            if ("CREATED".equals(failedOrder.getStatus())) {
                failedOrder.setStatus("FAILED");
                orderRepository.save(failedOrder);
            }
            
            throw new RuntimeException("Order placement failed: " + e.getMessage(), e);
        }
    }
}
```

**What happens here?**
1. Converts cart to order
2. Saves order to database
3. Hands off to Camel saga route for orchestration
4. Waits for saga to complete
5. Clears cart if successful
6. Handles any errors

---

### 2. Camel Saga Route: OrderSagaRoute

**Location:** `orderservice/src/main/java/com/openshop/orderservice/camel/OrderSagaRoute.java`

```java
@Component
@RequiredArgsConstructor
public class OrderSagaRoute extends RouteBuilder {

    @Override
    public void configure() throws Exception {
        
        // ==========================================
        // MAIN SAGA ROUTE: Order Placement
        // ==========================================
        from("direct:placeOrderSaga")
                .routeId("order-saga-main")
                .log("Starting Order Saga for orderId: ${header.orderId}")
                
                // Initialize saga execution tracking
                .bean(sagaInitProcessor)
                
                // Start saga with compensation
                .saga()
                    .propagation(SagaPropagation.REQUIRES_NEW)
                    .option("orderId", header("orderId"))
                    .option("userId", header("userId"))
                    .compensation("direct:compensateFullOrder")
                
                // Step 1: Create order in database
                .log("Step 1: Creating order")
                .bean(orderCreationProcessor)
                
                // Step 2: Process payment
                .log("Step 2: Processing payment")
                .to("direct:processPayment")
                
                // Step 3: Reserve inventory for all items
                .log("Step 3: Reserving inventory")
                .to("direct:reserveInventory")
                
                // Step 4: Complete order
                .log("Step 4: Completing order")
                .bean(orderCompletionProcessor)
                
                .log("Order Saga completed successfully");
    }
}
```

**Understanding the Flow:**

```
┌─────────────────────────────────────────────────────────────┐
│ from("direct:placeOrderSaga")                               │
│   This is the entry point. When OrderService calls          │
│   camelProducerTemplate.requestBodyAndHeaders(), it enters  │
│   this route.                                                │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .saga()                                                      │
│   This marks the start of saga orchestration.               │
│   Camel will automatically handle compensation if any       │
│   step fails.                                                │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .compensation("direct:compensateFullOrder")                 │
│   If ANYTHING fails in this saga, Camel will                │
│   automatically call this route to undo changes.            │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .bean(orderCreationProcessor)                               │
│   Calls Java code to update order status                    │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .to("direct:processPayment")                                │
│   Calls another Camel route (sub-route)                     │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .to("direct:reserveInventory")                              │
│   Calls another Camel route for inventory                   │
└─────────────────────────────────────────────────────────────┘
                           ↓
┌─────────────────────────────────────────────────────────────┐
│ .bean(orderCompletionProcessor)                             │
│   Final step - marks order as CONFIRMED                     │
└─────────────────────────────────────────────────────────────┘
```

---

### 3. Payment Sub-Route

```java
from("direct:processPayment")
        .routeId("saga-payment-step")
        .saga()
            .propagation(SagaPropagation.MANDATORY)
            .compensation("direct:compensatePayment")
        
        .log("Initiating payment for orderId: ${header.orderId}")
        .bean(paymentProcessor)
        .choice()
            .when(simple("${header.paymentSuccess} == false"))
                .log("Payment failed")
                .throwException(new RuntimeException("Payment failed"))
            .otherwise()
                .log("Payment successful")
        .end();
```

**What this does:**
1. Calls `PaymentProcessor` to charge the payment
2. Checks if payment was successful
3. If failed, throws exception → triggers compensation
4. If successful, continues to next step

---

### 4. Payment Processor (The Actual Work)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentProcessor.java`

```java
@Component
public class PaymentProcessor implements Processor {
    
    private final RestTemplate restTemplate;
    private final String paymentServiceUrl;
    
    @Override
    public void process(Exchange exchange) throws Exception {
        // Step 1: Extract order from exchange
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Processing payment for order: {}", order.getId());
        
        // Step 2: Update saga tracking
        updateSagaStep(saga, "PAYMENT_INITIATED", "Initiating payment");
        
        // Step 3: Create payment request
        PaymentRequest paymentReq = PaymentRequest.builder()
                .orderId(order.getId())
                .userId(order.getUserId())
                .amount(order.getTotalPrice())
                .status("INITIATED")
                .build();
        
        // Step 4: Create idempotency key to prevent duplicate charges
        String idempotencyKey = order.getId().toString() + "-payment";
        
        // Step 5: Set HTTP headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", order.getUserId().toString());
        headers.set("Idempotency-Key", idempotencyKey);
        headers.set("X-Correlation-ID", order.getId().toString());
        headers.set("X-Service-Name", "order-service");
        
        HttpEntity<PaymentRequest> entity = new HttpEntity<>(paymentReq, headers);
        
        boolean paymentSuccess = false;
        
        try {
            // Step 6: Call Payment Service via HTTP
            restTemplate.postForEntity(paymentServiceUrl, entity, String.class);
            paymentSuccess = true;
            log.info("Payment successful");
            updateSagaStep(saga, "PAYMENT_COMPLETED", "Payment processed successfully");
        } catch (RestClientException e) {
            log.error("Payment failed", e);
            updateSagaStep(saga, "PAYMENT_FAILED", "Payment failed: " + e.getMessage());
        }
        
        // Step 7: Set header for Camel routing decision
        exchange.getIn().setHeader("paymentSuccess", paymentSuccess);
    }
}
```

**Key Points:**
- **Idempotency Key**: Prevents charging the customer twice if the request is retried
- **Saga Tracking**: Records each step in the database for audit trail
- **Error Handling**: Catches exceptions and sets a flag instead of throwing immediately
- **HTTP Communication**: Uses RestTemplate to call Payment Service

---

### 5. Inventory Processor (Similar Pattern)

**Location:** `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryProcessor.java`

```java
@Component
public class InventoryProcessor implements Processor {
    
    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        log.info("Reserving inventory for {} items", order.getItems().size());
        
        // Track which products were successfully deducted
        List<UUID> deductedProducts = new ArrayList<>();
        boolean inventorySuccess = true;
        
        // Process each item in the order
        for (OrderItem item : order.getItems()) {
            InventoryRequest invReq = InventoryRequest.builder()
                    .productId(item.getProductId().toString())
                    .quantity(item.getQuantity())
                    .build();
            
            HttpHeaders invHeaders = new HttpHeaders();
            invHeaders.set("X-User-Id", order.getUserId().toString());
            invHeaders.set("X-Correlation-ID", order.getId().toString());
            
            HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
            
            try {
                // Call Inventory Service to reduce stock
                restTemplate.postForEntity(inventoryReduceUrl, invEntity, String.class);
                deductedProducts.add(item.getProductId());
                log.info("Reserved inventory for product: {}", item.getProductId());
            } catch (RestClientException e) {
                log.error("Failed to reserve inventory for product: {}", item.getProductId());
                inventorySuccess = false;
                break;  // Stop processing remaining items
            }
        }
        
        if (inventorySuccess) {
            log.info("All inventory reserved successfully");
        }
        
        // Store list of deducted products for compensation
        exchange.setProperty("deductedProducts", deductedProducts);
        
        // Set header for routing decision
        exchange.getIn().setHeader("inventorySuccess", inventorySuccess);
    }
}
```

**Critical Feature: Tracking Deducted Products**

This is important! If we have 5 products and product 3 fails:
- Products 1 and 2 were successfully deducted
- Product 3 failed
- Products 4 and 5 were never attempted

During compensation, we need to restore **only products 1 and 2**, not all 5!

The `deductedProducts` list tracks this.

---

### 6. Payment Compensation Processor

**Location:** `orderservice/src/main/java/com/openshop/orderservice/camel/processor/PaymentCompensationProcessor.java`

```java
@Component
public class PaymentCompensationProcessor implements Processor {
    
    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        UUID orderId = order.getId();
        
        log.info("Starting payment compensation for order: {}", orderId);
        
        updateSagaStep(saga, "PAYMENT_COMPENSATION_STARTED", "Attempting to refund payment");
        
        try {
            String cancelUrl = paymentCompensateUrl + "/" + orderId;
            
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Service-Name", "order-service");
            HttpEntity<Void> request = new HttpEntity<>(headers);
            
            // Call Payment Service to refund
            restTemplate.postForEntity(cancelUrl, request, Void.class);
            
            log.info("Payment compensation successful");
            updateSagaStep(saga, "PAYMENT_COMPENSATION_COMPLETED", "Payment refunded successfully");
            
        } catch (RestClientException e) {
            log.error("CRITICAL: Payment compensation failed", e);
            updateSagaStep(saga, "PAYMENT_COMPENSATION_FAILED", 
                "CRITICAL: Manual intervention required");
            
            // Update order status to indicate compensation failure
            order.setStatus("FAILED_PAYMENT_COMPENSATION");
            orderRepository.save(order);
            
            throw new SagaCompensationException("Payment compensation failed", e);
        }
        
        // Update order status
        order.setStatus("FAILED_PAYMENT");
        orderRepository.save(order);
    }
}
```

**What happens if compensation fails?**

This is a **critical error**! If we can't refund the customer:
1. Mark the saga step as failed
2. Update order status to `FAILED_PAYMENT_COMPENSATION`
3. Throw exception (will be logged and monitored)
4. **Manual intervention required** - operations team must manually refund

---

### 7. Inventory Compensation Processor

**Location:** `orderservice/src/main/java/com/openshop/orderservice/camel/processor/InventoryCompensationProcessor.java`

```java
@Component
public class InventoryCompensationProcessor implements Processor {
    
    @Override
    public void process(Exchange exchange) throws Exception {
        Order order = exchange.getIn().getBody(Order.class);
        SagaExecution saga = exchange.getProperty("sagaExecution", SagaExecution.class);
        
        // Get list of products that were successfully deducted
        @SuppressWarnings("unchecked")
        List<UUID> deductedProducts = exchange.getProperty("deductedProducts", List.class);
        
        // If no list exists, assume all items need restoration
        if (deductedProducts == null) {
            deductedProducts = order.getItems().stream()
                    .map(OrderItem::getProductId)
                    .toList();
        }
        
        log.info("Restoring inventory for {} products", deductedProducts.size());
        
        int restored = 0;
        List<UUID> failedRestores = new ArrayList<>();
        
        // Only restore items that were actually deducted
        for (UUID productId : deductedProducts) {
            OrderItem item = order.getItems().stream()
                    .filter(i -> i.getProductId().equals(productId))
                    .findFirst()
                    .orElse(null);
            
            if (item != null) {
                InventoryRequest invReq = InventoryRequest.builder()
                        .productId(productId.toString())
                        .quantity(item.getQuantity())
                        .build();
                
                HttpHeaders invHeaders = new HttpHeaders();
                invHeaders.set("X-User-Id", order.getUserId().toString());
                invHeaders.set("X-Correlation-ID", order.getId().toString());
                invHeaders.set("X-Saga-Action", "COMPENSATION");
                
                HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
                
                try {
                    // Call Inventory Service to restore stock
                    restTemplate.postForEntity(inventoryIncreaseUrl, invEntity, String.class);
                    restored++;
                    log.info("Restored inventory for product: {}", productId);
                } catch (RestClientException e) {
                    log.error("CRITICAL: Failed to restore inventory for product: {}", productId);
                    failedRestores.add(productId);
                }
            }
        }
        
        if (!failedRestores.isEmpty()) {
            String errorMsg = "CRITICAL: Failed to restore inventory for products: " + failedRestores;
            log.error(errorMsg);
            
            order.setStatus("FAILED_INVENTORY_COMPENSATION_PARTIAL");
            orderRepository.save(order);
        } else {
            log.info("Inventory compensation completed successfully");
            order.setStatus("FAILED_INVENTORY");
            orderRepository.save(order);
        }
    }
}
```

**Key Logic:**
1. Get list of products that were successfully deducted
2. **Only restore those products** (not all products in order)
3. Track which restores succeed and which fail
4. If any restores fail → mark as `PARTIAL` compensation
5. Update order status accordingly

---

### 8. Payment Service Implementation

**Location:** `paymentservice/src/main/java/com/openshop/paymentservice/service/PaymentService.java`

```java
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    
    // 1️⃣ Initiate payment with idempotency support
    @Transactional
    public Payment initiatePayment(Payment paymentRequest, String idempotencyKey) {
        
        // Check if payment with this idempotency key already exists
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            log.info("Duplicate payment request detected, returning existing payment");
            return existing.get();
        }

        Payment payment = Payment.builder()
                .orderId(paymentRequest.getOrderId())
                .userId(paymentRequest.getUserId())
                .amount(paymentRequest.getAmount())
                .transactionId(UUID.randomUUID().toString())
                .status("INITIATED")
                .idempotencyKey(idempotencyKey)
                .timestamp(LocalDateTime.now())
                .build();

        log.info("Initiating new payment for order: {}", paymentRequest.getOrderId());
        return paymentRepository.save(payment);
    }

    // 2️⃣ Compensation → refund
    public Payment cancelPayment(UUID orderId) {
        log.info("Cancelling payment for orderId: {}", orderId);
        
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("No payment found"));

        payment.setStatus("REFUNDED");
        payment.setTimestamp(LocalDateTime.now());
        
        Payment saved = paymentRepository.save(payment);
        log.info("Payment refunded successfully");
        return saved;
    }
}
```

**Idempotency Explained:**

```
Scenario: Network timeout causes retry

Request 1:
  idempotencyKey: "order-123-payment"
  → Payment saved with status "INITIATED"
  → Network timeout, no response received

Request 2 (retry):
  idempotencyKey: "order-123-payment"
  → findByIdempotencyKey() finds existing payment
  → Returns existing payment (no duplicate charge!)
```

Without idempotency, the customer would be charged twice!

---

### 9. Inventory Service Implementation

**Location:** `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryService.java`

```java
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    
    // 1️⃣ Reduce stock (called by saga)
    @Transactional
    public Inventory reduceStock(InventoryRequest req) {
        UUID pid = UUID.fromString(req.getProductId());
        log.info("Reducing stock - productId: {}, quantity: {}", req.getProductId(), req.getQuantity());
        
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElseThrow(() -> new RuntimeException("Product not found in inventory"));
        
        // Check if sufficient stock
        if (inv.getQuantity() < req.getQuantity()) {
            log.warn("Insufficient stock - available: {}, requested: {}", 
                    inv.getQuantity(), req.getQuantity());
            throw new RuntimeException("Insufficient stock");
        }
        
        int previousQuantity = inv.getQuantity();
        inv.setQuantity(inv.getQuantity() - req.getQuantity());
        
        Inventory saved = inventoryRepository.save(inv);
        log.info("Stock reduced - previousQuantity: {}, newQuantity: {}", 
                previousQuantity, saved.getQuantity());
        return saved;
    }
    
    // 2️⃣ Add stock (compensation)
    @Transactional
    public Inventory addStock(InventoryRequest req, Long userId, String role) {
        UUID pid = UUID.fromString(req.getProductId());
        log.info("Adding stock - productId: {}, quantity: {}", req.getProductId(), req.getQuantity());
        
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElseGet(() -> {
                    log.info("Creating new inventory record");
                    return Inventory.builder().productId(pid).quantity(0).build();
                });
        
        int previousQuantity = inv.getQuantity();
        inv.setQuantity(inv.getQuantity() + req.getQuantity());
        
        Inventory saved = inventoryRepository.save(inv);
        log.info("Stock added - previousQuantity: {}, newQuantity: {}", 
                previousQuantity, saved.getQuantity());
        return saved;
    }
}
```

**Transaction Handling:**

The `@Transactional` annotation ensures:
- If the method fails, the database changes are rolled back
- If the method succeeds, changes are committed
- This prevents partial updates (e.g., quantity changed but not saved)

---

### 10. Saga Execution Tracking

**Location:** `orderservice/src/main/java/com/openshop/orderservice/model/SagaExecution.java`

```java
@Entity
@Table(name = "saga_executions")
@Builder
public class SagaExecution {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    private UUID orderId;
    private String sagaType;        // "ORDER_PLACEMENT"
    private String currentStep;     // Current step name
    private String status;          // "IN_PROGRESS", "COMPLETED", "COMPENSATING", "FAILED"
    
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "saga_execution_steps")
    private List<SagaStep> completedSteps;  // Audit trail
    
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    
    @Column(columnDefinition = "TEXT")
    private String errorMessage;
}

@Embeddable
public class SagaStep {
    private String stepName;        // "PAYMENT_INITIATED"
    private String status;          // "COMPLETED"
    private LocalDateTime timestamp;
    private String details;         // Additional info
}
```

**Example Database Records:**

Successful saga:
```sql
saga_executions:
  id: "saga-001"
  orderId: "order-123"
  sagaType: "ORDER_PLACEMENT"
  currentStep: "COMPLETED"
  status: "COMPLETED"
  startedAt: "2025-01-01 10:00:00"
  completedAt: "2025-01-01 10:00:05"

saga_execution_steps:
  saga_execution_id | stepName              | status    | timestamp
  saga-001          | PAYMENT_INITIATED     | COMPLETED | 10:00:01
  saga-001          | PAYMENT_COMPLETED     | COMPLETED | 10:00:02
  saga-001          | INVENTORY_STARTED     | COMPLETED | 10:00:03
  saga-001          | INVENTORY_COMPLETED   | COMPLETED | 10:00:04
```

Failed saga with compensation:
```sql
saga_executions:
  id: "saga-002"
  orderId: "order-456"
  sagaType: "ORDER_PLACEMENT"
  currentStep: "INVENTORY_COMPENSATION_COMPLETED"
  status: "FAILED"
  errorMessage: "Insufficient stock for product-789"
  startedAt: "2025-01-01 11:00:00"
  completedAt: "2025-01-01 11:00:08"

saga_execution_steps:
  saga_execution_id | stepName                          | status    | timestamp
  saga-002          | PAYMENT_INITIATED                 | COMPLETED | 11:00:01
  saga-002          | PAYMENT_COMPLETED                 | COMPLETED | 11:00:02
  saga-002          | INVENTORY_STARTED                 | COMPLETED | 11:00:03
  saga-002          | INVENTORY_FAILED                  | COMPLETED | 11:00:04
  saga-002          | PAYMENT_COMPENSATION_STARTED      | COMPLETED | 11:00:05
  saga-002          | PAYMENT_COMPENSATION_COMPLETED    | COMPLETED | 11:00:06
  saga-002          | INVENTORY_COMPENSATION_STARTED    | COMPLETED | 11:00:07
  saga-002          | INVENTORY_COMPENSATION_COMPLETED  | COMPLETED | 11:00:08
```

---

## Error Handling & Compensation

### Scenario 1: Payment Fails Immediately

```
Customer places order
  ↓
Create Order (status: CREATED)
  ↓
Call Payment Service
  ↓
Payment Service returns error (e.g., card declined)
  ↓
Camel catches exception
  ↓
Triggers compensation route: direct:compensateFullOrder
  ↓
PaymentCompensationProcessor runs
  ↓ 
No payment to refund (never succeeded)
  ↓
InventoryCompensationProcessor runs
  ↓
No inventory to restore (never deducted)
  ↓
Update Order status: FAILED_PAYMENT
  ↓
Return error to customer
```

### Scenario 2: Inventory Fails (Payment Succeeded)

```
Customer places order
  ↓
Create Order (status: CREATED)
  ↓
Call Payment Service → SUCCESS ✅
  ↓
Call Inventory Service for Product 1 → SUCCESS ✅
  ↓
Call Inventory Service for Product 2 → SUCCESS ✅
  ↓
Call Inventory Service for Product 3 → FAIL ❌ (out of stock)
  ↓
Camel catches exception
  ↓
Triggers compensation route: direct:compensateInventory
  ↓
InventoryCompensationProcessor runs
  ↓
Check deductedProducts list: [Product 1, Product 2]
  ↓
Restore Product 1 stock ✅
  ↓
Restore Product 2 stock ✅
  ↓
Triggers compensation route: direct:compensatePayment
  ↓
PaymentCompensationProcessor runs
  ↓
Call Payment Service to refund → SUCCESS ✅
  ↓
Update Order status: FAILED_INVENTORY
  ↓
Return error to customer
```

### Scenario 3: Compensation Fails (Critical Error)

```
Customer places order
  ↓
Payment succeeds ✅
  ↓
Inventory fails ❌
  ↓
Start compensation
  ↓
Try to refund payment → Payment Service is down! ❌
  ↓
PaymentCompensationProcessor throws SagaCompensationException
  ↓
Update Order status: FAILED_PAYMENT_COMPENSATION
  ↓
Update Saga step: "CRITICAL: Manual intervention required"
  ↓
Log error with full details
  ↓
🚨 Alert operations team
  ↓
Manual refund process initiated
```

---

## Key Features Implemented

### 1. ✅ Idempotency

**Problem:** Network timeouts can cause duplicate requests.

**Solution:** Idempotency keys

```java
String idempotencyKey = order.getId().toString() + "-payment";

// First request
Payment p1 = paymentService.initiatePayment(req, idempotencyKey);
// Saved to DB

// Retry (same key)
Payment p2 = paymentService.initiatePayment(req, idempotencyKey);
// Returns existing payment, no duplicate charge!

assert p1.getId().equals(p2.getId());
```

### 2. ✅ Saga State Persistence

**Problem:** If the system crashes mid-saga, we lose track of progress.

**Solution:** Store saga execution in database

```java
SagaExecution saga = SagaExecution.builder()
    .orderId(order.getId())
    .sagaType("ORDER_PLACEMENT")
    .status("IN_PROGRESS")
    .startedAt(LocalDateTime.now())
    .completedSteps(new ArrayList<>())
    .build();
sagaExecutionRepository.save(saga);

// After each step
updateSagaStep(saga, "PAYMENT_COMPLETED", "Payment processed");
```

**Benefits:**
- Audit trail of all saga executions
- Can resume failed sagas
- Debugging and monitoring
- Compliance and reporting

### 3. ✅ Selective Inventory Compensation

**Problem:** If product 3 fails, we shouldn't restore products 4 and 5 (never deducted).

**Solution:** Track deducted products

```java
List<UUID> deductedProducts = new ArrayList<>();

for (OrderItem item : order.getItems()) {
    try {
        inventoryService.reduceStock(item);
        deductedProducts.add(item.getProductId());  // Track success
    } catch (Exception e) {
        break;  // Stop on first failure
    }
}

// Store for compensation
exchange.setProperty("deductedProducts", deductedProducts);

// During compensation
for (UUID productId : deductedProducts) {
    inventoryService.addStock(productId);  // Only restore these
}
```

### 4. ✅ Distributed Tracing

**Problem:** Can't trace a request across multiple services.

**Solution:** Correlation IDs

```java
HttpHeaders headers = new HttpHeaders();
headers.set("X-Correlation-ID", order.getId().toString());
headers.set("X-User-Id", order.getUserId().toString());
headers.set("X-Service-Name", "order-service");

// All logs will contain correlation ID
log.info("Processing order: {}", order.getId());
// [correlation-id: order-123] Processing order: order-123
```

**Log aggregation example:**
```
[order-service] [order-123] Order created
[order-service] [order-123] Calling payment service
[payment-service] [order-123] Payment initiated
[payment-service] [order-123] Payment successful
[order-service] [order-123] Payment completed
[order-service] [order-123] Calling inventory service
[inventory-service] [order-123] Reducing stock for product-1
[inventory-service] [order-123] Stock reduced successfully
```

### 5. ✅ Automatic Cart Clearing

**Problem:** After successful order, cart should be empty.

**Solution:** Clear cart only on success

```java
Order confirmedOrder = camelProducerTemplate.requestBodyAndHeaders(...);

if ("CONFIRMED".equals(confirmedOrder.getStatus())) {
    clearCart(cart.getUserId());
}
```

If cart clearing fails, it's not critical (order still succeeds).

### 6. ✅ Comprehensive Error Messages

**Problem:** Generic errors don't help debugging.

**Solution:** Detailed error messages in saga steps

```java
updateSagaStep(saga, "PAYMENT_FAILED", 
    "Payment processing failed: Card declined - Insufficient funds");

updateSagaStep(saga, "INVENTORY_RESERVATION_FAILED", 
    "Failed to reserve inventory for product: product-789 - Out of stock");

updateSagaStep(saga, "PAYMENT_COMPENSATION_FAILED", 
    "CRITICAL: Failed to refund payment - Payment service unavailable - Manual intervention required");
```

### 7. ✅ Service Authentication

**Problem:** Internal services should validate requests from other services.

**Solution:** Service name headers

```java
HttpHeaders headers = new HttpHeaders();
headers.set("X-Service-Name", "order-service");

// Receiving service can validate
String serviceName = request.getHeader("X-Service-Name");
if (!"order-service".equals(serviceName)) {
    throw new UnauthorizedException("Invalid service");
}
```

---

## Complete Flow Examples

### Example 1: Successful Order

```
User: POST /api/orders (cart with 2 items)
  ↓
OrderController → OrderService.placeCartOrder()
  ↓
Order created in DB (status: CREATED)
  ↓
Camel: direct:placeOrderSaga
  ↓
SagaInitProcessor: Create SagaExecution record
  ↓
OrderCreationProcessor: Update order status to PENDING_PAYMENT
  ↓
direct:processPayment
  ↓
PaymentProcessor: Call Payment Service
  ↓
Payment Service: Create Payment (status: INITIATED)
  ↓
PaymentProcessor: Sets header paymentSuccess=true
  ↓
direct:reserveInventory
  ↓
InventoryProcessor: Call Inventory Service for Product 1
  ↓
Inventory Service: Reduce stock for Product 1
  ↓
InventoryProcessor: Track Product 1 in deductedProducts
  ↓
InventoryProcessor: Call Inventory Service for Product 2
  ↓
Inventory Service: Reduce stock for Product 2
  ↓
InventoryProcessor: Track Product 2 in deductedProducts
  ↓
InventoryProcessor: Sets header inventorySuccess=true
  ↓
OrderCompletionProcessor: Update order status to CONFIRMED
  ↓
Saga completes successfully
  ↓
OrderService: Clear customer's cart
  ↓
Response: { orderId: "123", status: "CONFIRMED" }
```

### Example 2: Failed Order (Inventory Out of Stock)

```
User: POST /api/orders (cart with 3 items)
  ↓
OrderController → OrderService.placeCartOrder()
  ↓
Order created in DB (status: CREATED)
  ↓
Camel: direct:placeOrderSaga
  ↓
SagaInitProcessor: Create SagaExecution record
  ↓
OrderCreationProcessor: Update order status to PENDING_PAYMENT
  ↓
direct:processPayment
  ↓
PaymentProcessor: Call Payment Service
  ↓
Payment Service: Create Payment (status: INITIATED, amount: $99.99)
  ↓
PaymentProcessor: Sets header paymentSuccess=true
  ↓
direct:reserveInventory
  ↓
InventoryProcessor: Call Inventory Service for Product 1
  ↓
Inventory Service: Reduce stock for Product 1 ✅
  ↓
InventoryProcessor: Track Product 1 in deductedProducts
  ↓
InventoryProcessor: Call Inventory Service for Product 2
  ↓
Inventory Service: Reduce stock for Product 2 ✅
  ↓
InventoryProcessor: Track Product 2 in deductedProducts
  ↓
InventoryProcessor: Call Inventory Service for Product 3
  ↓
Inventory Service: Throws exception "Insufficient stock" ❌
  ↓
InventoryProcessor: Catches exception, sets inventorySuccess=false
  ↓
InventoryProcessor: Updates saga step "INVENTORY_RESERVATION_FAILED"
  ↓
Camel: Throws RuntimeException("Inventory reservation failed")
  ↓
Camel: Triggers compensation: direct:compensateInventory
  ↓
InventoryCompensationProcessor: Gets deductedProducts = [Product1, Product2]
  ↓
InventoryCompensationProcessor: Call Inventory Service to restore Product 1
  ↓
Inventory Service: Add stock for Product 1 ✅
  ↓
InventoryCompensationProcessor: Call Inventory Service to restore Product 2
  ↓
Inventory Service: Add stock for Product 2 ✅
  ↓
InventoryCompensationProcessor: Updates saga step "INVENTORY_COMPENSATION_COMPLETED"
  ↓
Camel: Triggers compensation: direct:compensatePayment
  ↓
PaymentCompensationProcessor: Call Payment Service to refund
  ↓
Payment Service: Update Payment (status: REFUNDED) ✅
  ↓
PaymentCompensationProcessor: Updates saga step "PAYMENT_COMPENSATION_COMPLETED"
  ↓
PaymentCompensationProcessor: Update order status to FAILED_INVENTORY
  ↓
Saga completes with compensation
  ↓
OrderService: Cart NOT cleared (order failed)
  ↓
Response: Error 500 "Order placement failed: Inventory reservation failed"
```

---

## Advantages of This Implementation

### 1. **Automatic Compensation**
- Camel handles compensation automatically
- No need to manually track which steps succeeded
- Compensation routes are declarative and clear

### 2. **Saga State Persistence**
- Every step is recorded in the database
- Can trace exactly what happened in a failed saga
- Audit trail for compliance

### 3. **Idempotency**
- Prevents duplicate charges from retries
- Safe to retry failed requests
- No risk of double-billing customers

### 4. **Selective Inventory Restoration**
- Only restores inventory that was actually deducted
- Prevents incorrect inventory counts
- Handles partial failures correctly

### 5. **Distributed Tracing**
- Correlation IDs link all related log entries
- Easy to trace a request across services
- Debugging is much easier

### 6. **Error Handling**
- Detailed error messages in saga steps
- Critical errors are flagged for manual intervention
- Operations team can see exactly what failed

### 7. **Separation of Concerns**
- Each processor has a single responsibility
- Easy to test individual components
- Clear structure makes maintenance easier

---

## Limitations and Future Improvements

### Current Limitations

1. **Synchronous Communication**
   - HTTP calls block until response received
   - Not suitable for long-running transactions
   - Can cause timeouts

2. **No Retry Logic**
   - If a service is temporarily down, saga fails immediately
   - Should add exponential backoff retry

3. **No Circuit Breaker**
   - Doesn't protect against cascading failures
   - Should add circuit breaker pattern

4. **Manual Intervention for Failed Compensation**
   - If compensation fails, requires manual fix
   - Should add automated retry queue

### Recommended Improvements

#### 1. Add Event-Driven Communication

Instead of HTTP:
```java
// Publish event
eventPublisher.publish("OrderCreated", order);

// Payment Service listens
@KafkaListener(topics = "OrderCreated")
public void handleOrderCreated(Order order) {
    processPayment(order);
    eventPublisher.publish("PaymentCompleted", payment);
}
```

Benefits:
- Asynchronous (non-blocking)
- Better scalability
- Natural decoupling

#### 2. Add Retry Logic

```java
@Bean
public ErrorHandler errorHandler() {
    return DefaultErrorHandlerBuilder.defaultErrorHandler()
        .maximumRedeliveries(3)
        .redeliveryDelay(1000)
        .backOffMultiplier(2)
        .useExponentialBackOff();
}
```

#### 3. Add Circuit Breaker

```java
.circuitBreaker()
    .resilience4jConfiguration()
        .failureRateThreshold(50)
        .waitDurationInOpenState(Duration.ofSeconds(30))
    .end()
```

#### 4. Add Dead Letter Queue

For failed compensations that need manual intervention:

```java
from("direct:failedCompensations")
    .to("kafka:compensation-dlq");
```

---

## Summary

### What is Saga Pattern?
A pattern for managing distributed transactions across microservices with automatic rollback (compensation) on failures.

### Why OpenShop Uses It?
To ensure that when an order fails, the customer isn't charged and inventory isn't incorrectly reserved.

### How It's Implemented?
1. **Apache Camel** provides saga orchestration
2. **Order Service** acts as the orchestrator
3. **Payment & Inventory Services** are participants
4. **Processors** contain the business logic
5. **Compensation Processors** undo changes on failure

### Key Benefits
- ✅ Automatic compensation on failures
- ✅ Idempotent operations (safe retries)
- ✅ Saga state persistence (audit trail)
- ✅ Selective inventory compensation
- ✅ Distributed tracing with correlation IDs
- ✅ Detailed error messages and tracking

### Important Concepts
- **Saga Execution**: Tracks progress of saga
- **Processors**: Java code that does the work
- **Compensation**: Undo operations when things fail
- **Idempotency**: Same request produces same result
- **Correlation ID**: Links related logs across services

---

## Glossary

| Term | Definition |
|------|------------|
| **Saga** | A sequence of local transactions with compensation |
| **Orchestration** | Central coordinator manages the saga flow |
| **Choreography** | Services coordinate through events |
| **Compensation** | Undo operation when saga fails |
| **Idempotency** | Same request produces same result (no duplicates) |
| **Correlation ID** | Unique ID to trace requests across services |
| **Processor** | Java code that processes messages in Camel |
| **Exchange** | Container for message body, headers, and properties |
| **Route** | Pipeline for message processing in Camel |
| **Direct Endpoint** | Internal route call in Camel |
| **RestTemplate** | Spring class for making HTTP requests |
| **Transaction** | Database operation that can be rolled back |
| **Circuit Breaker** | Pattern to prevent cascading failures |
| **Dead Letter Queue** | Queue for messages that failed processing |

---

This document provides a complete understanding of the Saga pattern implementation in OpenShop, from high-level concepts to detailed code examples, without requiring prior knowledge of Apache Camel.
