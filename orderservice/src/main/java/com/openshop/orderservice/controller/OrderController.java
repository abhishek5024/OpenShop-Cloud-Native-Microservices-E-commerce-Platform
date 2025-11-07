package com.openshop.orderservice.controller;

import com.openshop.orderservice.dto.CartDTO;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.service.OrderService;
import com.openshop.orderservice.service.OrderSagaOrchestrator;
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
    private final OrderSagaOrchestrator sagaOrchestrator;

    @PostMapping("/placeCart")
    public ResponseEntity<Order> placeCartOrder(@RequestBody CartDTO cart) {
        Order order = orderService.placeCartOrder(cart);
        return ResponseEntity.ok(order);
    }

    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders() {
        return ResponseEntity.ok(orderService.getAllOrders());
    }

    @GetMapping("/user")
    public ResponseEntity<List<Order>> getOrdersByUserId(@RequestHeader("X-User-Id") Long userId) {
        List<Order> orders = orderService.getOrdersByUserId(userId);
        return ResponseEntity.ok(orders);
    }
    
    @PostMapping("/compensate/{orderId}")
    public ResponseEntity<String> compensateOrder(
            @PathVariable UUID orderId,
            @RequestHeader(value = "X-Compensation-Trigger", required = false) String trigger) {
        log.info("Compensation triggered for order: {} by trigger: {}", orderId, trigger);
        try {
            sagaOrchestrator.compensateOrder(orderId);
            return ResponseEntity.ok("Compensation completed successfully for order: " + orderId);
        } catch (Exception e) {
            log.error("Compensation failed for order: {}", orderId, e);
            return ResponseEntity.status(500).body("Compensation failed: " + e.getMessage());
        }
    }
}
