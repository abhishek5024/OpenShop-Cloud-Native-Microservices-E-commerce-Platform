# 🚀 Kafka Saga Pattern - Startup Guide

## ⚠️ CRITICAL: Do This EVERY TIME Before Starting Services

The Kafka saga pattern implementation uses a **shared common-events package**. This means:

### **Before First Run (or after any changes to common-events):**

```bash
# Step 1: Build and install common-events package
cd common-events
mvn clean install -DskipTests
cd ..

# Step 2: Reset Kafka topics (removes old messages with old class names)
./reset-kafka-topics.sh

# Step 3: Start your services
```

---

## 📋 Complete Startup Checklist

### ✅ One-Time Setup (Already Done)
- [x] Common events package created
- [x] All services updated with common-events dependency
- [x] Kafka configurations added
- [x] Saga orchestrator implemented
- [x] All consumers implemented

### 🔄 Every Time You Start Services

```bash
# 1. Clean and rebuild common-events (REQUIRED if you made changes)
cd common-events && mvn clean install -DskipTests && cd ..

# 2. Reset Kafka topics (REQUIRED to avoid ClassNotFoundException)
./reset-kafka-topics.sh

# 3. Start services in separate terminals

# Terminal 1 - Order Service (Saga Orchestrator)
cd orderservice && mvn spring-boot:run

# Terminal 2 - Payment Service
cd paymentservice && mvn spring-boot:run

# Terminal 3 - Inventory Service
cd inventoryservice && mvn spring-boot:run

# Terminal 4 - Shipping Service
cd shippingservice && mvn spring-boot:run
```

---

## 🔧 Why These Steps Are Needed

### 1. **Why rebuild common-events?**
- All services depend on `common-events-0.0.1-SNAPSHOT.jar`
- Any changes to event classes require rebuilding
- Maven installs it to your local `.m2/repository`
- All services pull from there

### 2. **Why reset Kafka topics?**
- Kafka stores messages with class metadata
- Old messages reference old class names (e.g., `PaymentCompletedEvent`)
- New code uses new class names (e.g., `PaymentResponseEvent`)
- Resetting topics removes old messages and prevents `ClassNotFoundException`

---

## 🎯 When Do You Need to Rebuild common-events?

Rebuild (`mvn clean install`) when you:
- ✅ **First time setup** - Always required initially
- ✅ **Add new event classes** - New events need to be available
- ✅ **Modify existing events** - Field changes, renames, etc.
- ✅ **Change event package structure** - Package renames
- ❌ **Just restarting services** - Not needed if no event changes
- ❌ **Testing the saga flow** - Events haven't changed

---

## 🐛 Troubleshooting

### Error: `ClassNotFoundException: com.openshop.paymentservice.event.PaymentCompletedEvent`

**Problem:** Kafka has old messages with old class names

**Solution:**
```bash
# Stop all services
./reset-kafka-topics.sh
# Restart services
```

### Error: `Cannot resolve dependency: common-events`

**Problem:** common-events not in local Maven repository

**Solution:**
```bash
cd common-events
mvn clean install -DskipTests
cd ..
```

### Services won't start

**Solution:**
```bash
# Clean all targets and rebuild
./cleanup-and-rebuild.sh
./reset-kafka-topics.sh
# Start services
```

---

## 📦 What's in common-events?

```
common-events/
├── constants/
│   └── KafkaTopics.java          # Topic name constants
├── order/
│   ├── OrderPaymentRequestEvent
│   ├── OrderInventoryReserveRequestEvent
│   ├── OrderShippingRequestEvent
│   └── OrderNotificationRequestEvent
├── payment/
│   ├── PaymentResponseEvent
│   └── PaymentRefundRequestEvent
├── inventory/
│   ├── InventoryReserveResponseEvent
│   └── InventoryRestoreRequestEvent
└── shipping/
    ├── ShippingResponseEvent
    └── ShippingCancelRequestEvent
```

---

## 🎉 Quick Start (TL;DR)

```bash
# Every time before starting:
cd common-events && mvn clean install -DskipTests && cd ..
./reset-kafka-topics.sh

# Then start services in separate terminals:
cd orderservice && mvn spring-boot:run       # Terminal 1
cd paymentservice && mvn spring-boot:run     # Terminal 2
cd inventoryservice && mvn spring-boot:run   # Terminal 3
cd shippingservice && mvn spring-boot:run    # Terminal 4
```

---

## 📊 Saga Flow Overview

```
Order Created (PENDING)
    ↓
Payment Requested → SUCCESS
    ↓
Inventory Reserved → SUCCESS
    ↓
Shipment Created → SUCCESS
    ↓
Order CONFIRMED ✅

---

Compensation Flows:
- Payment fails → Order FAILED
- Inventory fails → Refund → Order OUT_OF_STOCK
- Shipping fails → Restore Inventory → Refund → Order FAILED
```

---

## ✅ You're Ready!

Just remember: **Build common-events → Reset Kafka → Start services** 🚀
