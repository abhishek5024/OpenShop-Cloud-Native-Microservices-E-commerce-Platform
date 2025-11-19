package com.openshop.order.controller;



import com.openshop.cart.dto.CartDTO;
import com.openshop.order.model.Order;
import com.openshop.order.repository.OrderRepository;
import com.openshop.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderRepository orderRepository;

    @PostMapping("/placeCart")
    public ResponseEntity<Order> placeCartOrder(@RequestBody CartDTO cart) {
        log.info("Placing cart order for user: {}", cart.getUserId());
        Order order = orderService.placeCartOrder(cart);
        return ResponseEntity.ok(order);
    }

    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders() {
        log.info("Fetching all orders");
        List<Order> orders = orderService.getAllOrders();
        log.debug("Retrieved {} orders", orders.size());
        return ResponseEntity.ok(orders);
    }

    @GetMapping("/user")
    public ResponseEntity<List<Order>> getOrdersByUserId(
            @RequestHeader("X-User-Id") Long userId) {
        
        log.info("Fetching orders for userId: {}", userId);
        // Users can only view their own orders
        List<Order> orders = orderService.getOrdersByUserId(userId);
        log.info("Retrieved {} orders for userId: {}", orders.size(), userId);
        return ResponseEntity.ok(orders);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<Order> getOrderById(@PathVariable UUID orderId) {
        log.info("Fetching order by ID: {}", orderId);
        Order order = orderService.getOrderById(orderId);
        return ResponseEntity.ok(order);
    }

    /**
     * Cancel an order
     * In monolithic architecture, this is simpler - no Saga/Camel needed
     */
    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<String> cancelOrder(
            @PathVariable UUID orderId,
            @RequestHeader("X-User-Id") Long userId) {
        log.info("Cancelling order: {} by user: {}", orderId, userId);
        
        try {
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
            
            // Verify user owns the order
            if (!order.getUserId().equals(userId)) {
                log.warn("Unauthorized cancellation attempt - order: {}, user: {}", orderId, userId);
                return ResponseEntity.status(403).body("Unauthorized: You can only cancel your own orders");
            }
            
            // Update order status
            orderService.updateOrderStatus(orderId, "CANCELLED");
            
            log.info("Order cancelled successfully: {}", orderId);
            return ResponseEntity.ok("Order cancelled successfully");
            
        } catch (Exception e) {
            log.error("Order cancellation failed for order: {}", orderId, e);
            return ResponseEntity.status(500).body("Cancellation failed: " + e.getMessage());
        }
    }

    /**
     * Update order status (admin function)
     */
    @PutMapping("/{orderId}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable UUID orderId,
            @RequestParam String status,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        
        log.info("Updating order status - orderId: {}, newStatus: {}, role: {}", orderId, status, role);
        
        // Only admin can update order status
        if (!"ADMIN".equalsIgnoreCase(role)) {
            log.warn("Unauthorized status update attempt by role: {}", role);
            return ResponseEntity.status(403).build();
        }
        
        Order updatedOrder = orderService.updateOrderStatus(orderId, status);
        return ResponseEntity.ok(updatedOrder);
    }
}
