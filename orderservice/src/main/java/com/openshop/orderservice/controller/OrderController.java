package com.openshop.orderservice.controller;

import com.openshop.orderservice.client.CartClient;
import com.openshop.orderservice.dto.CartDTO;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderStatus;
import com.openshop.orderservice.model.SagaExecution;
import com.openshop.orderservice.repository.OrderRepository;
import com.openshop.orderservice.repository.SagaExecutionRepository;
import com.openshop.orderservice.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.ProducerTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final ProducerTemplate camelProducerTemplate;
    private final OrderRepository orderRepository;
    private final SagaExecutionRepository sagaExecutionRepository;




    @PostMapping
    public ResponseEntity<Object> createOrder(@RequestHeader("X-User-Id") Long userId,
                                              @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey)  {

        log.info("Checkout initiated for userId: {}", userId);
        Order order = orderService.createOrder(userId,idempotencyKey);
        if(order == null) {
            log.warn("Order creation failed for userId: {}", userId);
            return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
        }
        return ResponseEntity.ok(order);
    }

//    @GetMapping
//    public ResponseEntity<List<Order>> getAllOrders() {
//        log.info("Fetching all orders");
//        List<Order> orders = orderService.getAllOrders();
//        log.debug("Retrieved {} orders", orders.size());
//        return ResponseEntity.ok(orders);
//    }

    @GetMapping("/user")
    public ResponseEntity<List<Order>> getOrdersByUserId(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        
        log.info("Fetching orders for userId: {}", userId);
        // Users can only view their own orders
        List<Order> orders = orderService.getOrdersByUserId(userId);
        log.info("Retrieved {} orders for userId: {}", orders.size(), userId);
        return ResponseEntity.ok(orders);
    }
    
    /**
     * External compensation endpoint - called by payment service when payment fails
     * This triggers the Camel compensation route
     */
    @PostMapping("/compensate/{orderId}")
    public ResponseEntity<String> compensateOrder(
            @PathVariable UUID orderId,
            @RequestHeader(value = "X-Compensation-Trigger", required = false) String trigger) {
        log.info("External compensation triggered for order: {} by trigger: {}", orderId, trigger);
        
        try {
            // Find the order
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
            
            // Find or create saga execution record
            SagaExecution saga = sagaExecutionRepository.findByOrderId(orderId)
                    .orElseGet(() -> {
                        SagaExecution newSaga = SagaExecution.builder()
                                .orderId(orderId)
                                .sagaType("EXTERNAL_COMPENSATION_CAMEL")
                                .currentStep("COMPENSATION_TRIGGERED")
                                .status("COMPENSATING")
                                .startedAt(LocalDateTime.now())
                                .completedSteps(new ArrayList<>())
                                .build();
                        return sagaExecutionRepository.save(newSaga);
                    });
            
            saga.setStatus("COMPENSATING");
            saga.setCurrentStep("EXTERNAL_COMPENSATION_STARTED");
            saga.setErrorMessage("Payment failure detected - starting external compensation");
            sagaExecutionRepository.save(saga);
            
            // Prepare headers for Camel compensation route
            Map<String, Object> headers = new HashMap<>();
            headers.put("orderId", orderId);
            headers.put("userId", order.getUserId());
            headers.put("trigger", trigger);
            headers.put("sagaExecution", saga); // Pass saga in headers, will be set as property in route
            
            // Send to Camel external compensation route
            camelProducerTemplate.sendBodyAndHeaders(
                "direct:triggerCompensation",
                order,
                headers
            );
            
            // Update saga as compensated
            saga.setStatus("COMPENSATED");
            saga.setCurrentStep("EXTERNAL_COMPENSATION_COMPLETED");
            saga.setCompletedAt(LocalDateTime.now());
            sagaExecutionRepository.save(saga);
            
            // Update order status
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            orderRepository.save(order);
            
            log.info("External compensation completed successfully for order: {}", orderId);
            return ResponseEntity.ok("Compensation completed successfully for order: " + orderId);
            
        } catch (Exception e) {
            log.error("External compensation failed for order: {}", orderId, e);
            return ResponseEntity.status(500).body("Compensation failed: " + e.getMessage());
        }
    }
}
