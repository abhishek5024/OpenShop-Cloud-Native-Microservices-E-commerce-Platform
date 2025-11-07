//package com.openshop.orderservice.service;
//
//import com.openshop.orderservice.dto.InventoryRequest;
//import com.openshop.orderservice.dto.PaymentRequest;
//import com.openshop.orderservice.exception.SagaCompensationException;
//import com.openshop.orderservice.model.Order;
//import com.openshop.orderservice.model.OrderItem;
//import com.openshop.orderservice.model.SagaExecution;
//import com.openshop.orderservice.model.SagaStep;
//import com.openshop.orderservice.repository.OrderRepository;
//import com.openshop.orderservice.repository.SagaExecutionRepository;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.http.HttpEntity;
//import org.springframework.http.HttpHeaders;
//import org.springframework.stereotype.Service;
//import org.springframework.web.client.RestClientException;
//import org.springframework.web.client.RestTemplate;
//
//import java.time.LocalDateTime;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.UUID;
//
//@Slf4j
//@Service
//@RequiredArgsConstructor
//public class OrderSagaOrchestrator {
//
//    private final OrderRepository orderRepository;
//    private final SagaExecutionRepository sagaExecutionRepository;
//    private final RestTemplate restTemplate;
//
//    private static final String PAYMENT_SERVICE_URL = "http://localhost:8084/api/payments/initiate";
//    private static final String PAYMENT_COMPENSATE_URL = "http://localhost:8084/api/payments/cancel";
//
//    private static final String INVENTORY_REDUCE_URL = "http://localhost:8086/api/inventory/reduce";
//    private static final String INVENTORY_INCREASE_URL = "http://localhost:8086/api/inventory/increase";
//
//    public Order placeOrderSaga(Order order) {
//
//        // Create saga execution record
//        SagaExecution saga = SagaExecution.builder()
//                .orderId(order.getId())
//                .sagaType("ORDER_PLACEMENT")
//                .currentStep("STARTED")
//                .status("IN_PROGRESS")
//                .startedAt(LocalDateTime.now())
//                .completedSteps(new ArrayList<>())
//                .build();
//        saga = sagaExecutionRepository.save(saga);
//
//        log.info("Starting saga execution for order: {}", order.getId());
//
//        try {
//            // 1️⃣ Create order in DB as PENDING_PAYMENT
//            order.setStatus("PENDING_PAYMENT");
//            orderRepository.save(order);
//            updateSagaStep(saga, "ORDER_CREATED", "Order created with status PENDING_PAYMENT");
//
//            // 2️⃣ Initiate payment with idempotency
//            updateSagaStep(saga, "PAYMENT_INITIATED", "Initiating payment");
//            boolean paymentSuccess = initiatePayment(order, saga);
//
//            if (!paymentSuccess) {
//                order.setStatus("FAILED_PAYMENT");
//                orderRepository.save(order);
//                saga.setStatus("FAILED");
//                saga.setCurrentStep("PAYMENT_FAILED");
//                saga.setErrorMessage("Payment initiation failed");
//                saga.setCompletedAt(LocalDateTime.now());
//                sagaExecutionRepository.save(saga);
//                throw new RuntimeException("Payment failed. Order aborted.");
//            }
//
//            updateSagaStep(saga, "PAYMENT_COMPLETED", "Payment initiated successfully");
//
//            // 3️⃣ Try to reserve inventory - track which items succeeded
//            updateSagaStep(saga, "INVENTORY_RESERVATION_STARTED", "Starting inventory reservation");
//            List<UUID> deductedProducts = new ArrayList<>();
//            boolean inventorySuccess = true;
//
//            for (OrderItem item : order.getItems()) {
//                InventoryRequest invReq = InventoryRequest.builder()
//                        .productId(item.getProductId().toString())
//                        .quantity(item.getQuantity())
//                        .build();
//
//                HttpHeaders invHeaders = new HttpHeaders();
//                invHeaders.set("X-User-Id", order.getUserId().toString());
//                invHeaders.set("X-Correlation-ID", order.getId().toString());
//
//                HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
//
//                try {
//                    log.info("Reducing inventory for product: {} quantity: {}", item.getProductId(), item.getQuantity());
//                    restTemplate.postForEntity(INVENTORY_REDUCE_URL, invEntity, String.class);
//                    deductedProducts.add(item.getProductId()); // Track success
//                    log.info("Successfully reduced inventory for product: {}", item.getProductId());
//                } catch (RestClientException e) {
//                    log.error("Failed to reduce inventory for product: {}", item.getProductId(), e);
//                    inventorySuccess = false;
//                    break;
//                }
//            }
//
//            // 4️⃣ Inventory failed? → COMPENSATION
//            if (!inventorySuccess) {
//                saga.setStatus("COMPENSATING");
//                saga.setCurrentStep("COMPENSATION_STARTED");
//                saga.setErrorMessage("Inventory reservation failed, starting compensation");
//                sagaExecutionRepository.save(saga);
//
//                log.warn("Inventory reservation failed. Starting compensation for order: {}", order.getId());
//
//                // Compensate payment
//                compensatePayment(order.getId(), saga);
//
//                // Restore only the inventory that was actually deducted
//                restoreInventory(order, deductedProducts, saga);
//
//                order.setStatus("FAILED_INVENTORY");
//                orderRepository.save(order);
//
//                saga.setStatus("FAILED");
//                saga.setCompletedAt(LocalDateTime.now());
//                sagaExecutionRepository.save(saga);
//
//                throw new RuntimeException("Inventory reservation failed. Payment refunded and inventory restored.");
//            }
//
//            updateSagaStep(saga, "INVENTORY_RESERVATION_COMPLETED", "All inventory reserved successfully");
//
//            // 5️⃣ Everything succeeded → finalize saga
//            order.setStatus("CONFIRMED");
//            order.setCreatedAt(LocalDateTime.now());
//            orderRepository.save(order);
//
//            saga.setStatus("COMPLETED");
//            saga.setCurrentStep("COMPLETED");
//            saga.setCompletedAt(LocalDateTime.now());
//            sagaExecutionRepository.save(saga);
//
//            log.info("Saga execution completed successfully for order: {}", order.getId());
//            return order;
//
//        } catch (Exception e) {
//            saga.setStatus("FAILED");
//            saga.setErrorMessage(e.getMessage());
//            saga.setCompletedAt(LocalDateTime.now());
//            sagaExecutionRepository.save(saga);
//            log.error("Saga execution failed for order: {}", order.getId(), e);
//            throw e;
//        }
//    }
//
//    private boolean initiatePayment(Order order, SagaExecution saga) {
//        PaymentRequest paymentReq = PaymentRequest.builder()
//                .orderId(order.getId())
//                .userId(order.getUserId())
//                .amount(order.getTotalPrice())
//                .status("INITIATED")
//                .build();
//
//        // Create idempotency key
//        String idempotencyKey = order.getId().toString() + "-payment";
//
//        HttpHeaders headers = new HttpHeaders();
//        headers.set("X-User-Id", order.getUserId().toString());
//        headers.set("Idempotency-Key", idempotencyKey);
//        headers.set("X-Correlation-ID", order.getId().toString());
//
//        HttpEntity<PaymentRequest> entity = new HttpEntity<>(paymentReq, headers);
//
//        try {
//            log.info("Initiating payment for order: {} with idempotency key: {}", order.getId(), idempotencyKey);
//            restTemplate.postForEntity(PAYMENT_SERVICE_URL, entity, String.class);
//            return true;
//        } catch (RestClientException e) {
//            log.error("Payment initiation failed for order: {}", order.getId(), e);
//            return false;
//        }
//    }
//
//    private void compensatePayment(UUID orderId, SagaExecution saga) {
//        updateSagaStep(saga, "PAYMENT_COMPENSATION_STARTED", "Attempting to refund payment");
//
//        try {
//            log.info("Attempting payment compensation for order: {}", orderId);
//            String cancelUrl = PAYMENT_COMPENSATE_URL + "/" + orderId;
//            restTemplate.postForEntity(cancelUrl, null, Void.class);
//            log.info("Payment compensation successful for order: {}", orderId);
//            updateSagaStep(saga, "PAYMENT_COMPENSATION_COMPLETED", "Payment refunded successfully");
//        } catch (RestClientException e) {
//            log.error("CRITICAL: Payment compensation failed for order: {}", orderId, e);
//            updateSagaStep(saga, "PAYMENT_COMPENSATION_FAILED", "CRITICAL: Payment refund failed - manual intervention required");
//            throw new SagaCompensationException("Payment compensation failed for order: " + orderId, e);
//        }
//    }
//
//    private void restoreInventory(Order order, List<UUID> deductedProducts, SagaExecution saga) {
//        updateSagaStep(saga, "INVENTORY_COMPENSATION_STARTED", "Restoring inventory for " + deductedProducts.size() + " products");
//
//        int restored = 0;
//        List<UUID> failedRestores = new ArrayList<>();
//
//        // Only restore items that were actually deducted
//        for (UUID productId : deductedProducts) {
//            OrderItem item = order.getItems().stream()
//                    .filter(i -> i.getProductId().equals(productId))
//                    .findFirst()
//                    .orElse(null);
//
//            if (item != null) {
//                InventoryRequest invReq = InventoryRequest.builder()
//                        .productId(productId.toString())
//                        .quantity(item.getQuantity())
//                        .build();
//
//                HttpHeaders invHeaders = new HttpHeaders();
//                invHeaders.set("X-User-Id", order.getUserId().toString());
//                invHeaders.set("X-Correlation-ID", order.getId().toString());
//                invHeaders.set("X-Saga-Action", "COMPENSATION");
//
//                HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
//
//                try {
//                    log.info("Restoring inventory for product: {} quantity: {}", productId, item.getQuantity());
//                    restTemplate.postForEntity(INVENTORY_INCREASE_URL, invEntity, String.class);
//                    restored++;
//                    log.info("Successfully restored inventory for product: {}", productId);
//                } catch (RestClientException e) {
//                    log.error("CRITICAL: Failed to restore inventory for product: {}", productId, e);
//                    failedRestores.add(productId);
//                }
//            }
//        }
//
//        if (!failedRestores.isEmpty()) {
//            String errorMsg = "CRITICAL: Failed to restore inventory for products: " + failedRestores + " - manual intervention required";
//            updateSagaStep(saga, "INVENTORY_COMPENSATION_PARTIAL", errorMsg);
//            log.error(errorMsg);
//        } else {
//            updateSagaStep(saga, "INVENTORY_COMPENSATION_COMPLETED", "Successfully restored inventory for " + restored + " products");
//        }
//    }
//
//    private void updateSagaStep(SagaExecution saga, String stepName, String details) {
//        SagaStep step = new SagaStep();
//        step.setStepName(stepName);
//        step.setStatus("COMPLETED");
//        step.setTimestamp(LocalDateTime.now());
//        step.setDetails(details);
//        saga.getCompletedSteps().add(step);
//        saga.setCurrentStep(stepName);
//        sagaExecutionRepository.save(saga);
//        log.debug("Saga step updated: {} - {}", stepName, details);
//    }
//
//    /**
//     * Compensate an order when payment fails after initial creation
//     * This is called by the payment service when a payment failure occurs
//     */
//    public void compensateOrder(UUID orderId) {
//        log.info("Starting compensation for order: {}", orderId);
//
//        // Find the order
//        Order order = orderRepository.findById(orderId)
//                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
//
//        // Find or create saga execution record
//        SagaExecution saga = sagaExecutionRepository.findByOrderId(orderId)
//                .orElseGet(() -> {
//                    SagaExecution newSaga = SagaExecution.builder()
//                            .orderId(orderId)
//                            .sagaType("ORDER_COMPENSATION")
//                            .currentStep("COMPENSATION_TRIGGERED")
//                            .status("COMPENSATING")
//                            .startedAt(LocalDateTime.now())
//                            .completedSteps(new ArrayList<>())
//                            .build();
//                    return sagaExecutionRepository.save(newSaga);
//                });
//
//        saga.setStatus("COMPENSATING");
//        saga.setCurrentStep("COMPENSATION_STARTED");
//        saga.setErrorMessage("Payment failure detected - starting compensation");
//        sagaExecutionRepository.save(saga);
//
//        try {
//            // Check which steps were completed and need compensation
//            boolean paymentWasInitiated = saga.getCompletedSteps().stream()
//                    .anyMatch(step -> step.getStepName().contains("PAYMENT"));
//            boolean inventoryWasReserved = saga.getCompletedSteps().stream()
//                    .anyMatch(step -> step.getStepName().contains("INVENTORY_RESERVATION_COMPLETED"));
//
//            // If payment was initiated, mark it as refunded (it's already failed, just update status)
//            if (paymentWasInitiated) {
//                updateSagaStep(saga, "PAYMENT_MARKED_FAILED", "Payment already marked as FAILED by payment service");
//            }
//
//            // If inventory was reserved, restore it
//            if (inventoryWasReserved) {
//                log.info("Restoring inventory for order: {}", orderId);
//                List<UUID> allProducts = order.getItems().stream()
//                        .map(OrderItem::getProductId)
//                        .toList();
//                restoreInventory(order, allProducts, saga);
//            }
//
//            // Update order status
//            order.setStatus("CANCELLED_PAYMENT_FAILED");
//            orderRepository.save(order);
//
//            // Complete saga
//            saga.setStatus("COMPENSATED");
//            saga.setCurrentStep("COMPENSATION_COMPLETED");
//            saga.setCompletedAt(LocalDateTime.now());
//            sagaExecutionRepository.save(saga);
//
//            log.info("Compensation completed successfully for order: {}", orderId);
//
//        } catch (Exception e) {
//            saga.setStatus("COMPENSATION_FAILED");
//            saga.setErrorMessage("Compensation failed: " + e.getMessage());
//            saga.setCompletedAt(LocalDateTime.now());
//            sagaExecutionRepository.save(saga);
//            log.error("Compensation failed for order: {}", orderId, e);
//            throw new RuntimeException("Compensation failed for order: " + orderId, e);
//        }
//    }
//}
