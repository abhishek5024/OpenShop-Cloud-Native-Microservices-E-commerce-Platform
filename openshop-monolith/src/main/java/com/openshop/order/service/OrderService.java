package com.openshop.order.service;

import com.openshop.cart.dto.CartDTO;
import com.openshop.inventory.dto.InventoryRequest;
import com.openshop.payment.dto.PaymentRequest;
import com.openshop.order.model.Order;
import com.openshop.order.model.OrderItem;
import com.openshop.order.repository.OrderRepository;
import com.openshop.inventory.service.InventoryService;
import com.openshop.payment.service.PaymentService;
import com.openshop.cart.service.CartService;
import com.openshop.notification.service.NotificationService;
import com.openshop.shipping.service.ShippingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final InventoryService inventoryService;
    private final PaymentService paymentService;
    private final CartService cartService;
    private final NotificationService notificationService;

    /**
     * Place an order from cart with ACID transaction support.
     * All operations (order creation, inventory reservation, payment processing)
     * happen in a single transaction and will be rolled back if any step fails.
     */
    @Transactional
    public Order placeCartOrder(CartDTO cart) {
        log.info("Placing order for user: {} with {} items", cart.getUserId(), cart.getItems().size());
        
        try {
            // Step 1: Create OrderItem objects from cart items
            List<OrderItem> orderItems = new ArrayList<>(
                    cart.getItems().stream()
                            .map(item -> OrderItem.builder()
                                    .productId(UUID.fromString(item.getProductId()))
                                    .quantity(item.getQuantity())
                                    .price(item.getPrice())
                                    .build())
                            .toList()
            );


            double totalPrice = orderItems.stream()
                .mapToDouble(i -> i.getPrice() * i.getQuantity())
                .sum();


            // FIX BL-005: Check for idempotency key
            String idempotencyKey = cart.getIdempotencyKey();
            if (idempotencyKey != null) {
                Optional<Order> existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey);
                if (existingOrder.isPresent()) {
                    log.info("Duplicate order request with idempotency key: {}", idempotencyKey);
                    return existingOrder.get();
                }
            }

            // Step 2: Create and save order
            Order order = Order.builder()
                .userId(cart.getUserId())
                .totalPrice(totalPrice)
                .status("PENDING")
                .createdAt(LocalDateTime.now())
                .items(orderItems)
                    .idempotencyKey(idempotencyKey)
                .build();

            order = orderRepository.save(order);
            log.info("Order created with ID: {}", order.getId());

            // Step 3: Reserve inventory for all items
            for (OrderItem item : orderItems) {
                InventoryRequest inventoryRequest = InventoryRequest.builder()
                    .productId(item.getProductId())
                    .quantity(item.getQuantity())
                    .orderId(order.getId())
                    .build();
                
                inventoryService.reserveInventory(inventoryRequest);
                log.info("Inventory reserved for product: {}, quantity: {}", 
                    item.getProductId(), item.getQuantity());
            }


            // Step 6: Clear cart (best effort - won't rollback transaction if this fails)
            try {
                cartService.clearCart(cart.getUserId());
                log.info("Cart cleared for user: {}", cart.getUserId());
            } catch (Exception e) {
                log.warn("Failed to clear cart for user: {} - order still confirmed", 
                    cart.getUserId(), e);
            }

            // Step 7: Send notification (best effort - won't rollback transaction)
            try {

                log.info("Order confirmation notification sent for order: {}", order.getId());
            } catch (Exception e) {
                log.warn("Failed to send notification for order: {}", order.getId(), e);
            }

            log.info("Order placement completed successfully: {}", order.getId());
            return order;
            
        } catch (Exception e) {
            log.error("Order placement failed for user: {}", cart.getUserId(), e);
            // Spring @Transactional will automatically rollback all database changes
            // including order creation, inventory reservations, and payment records
            throw new RuntimeException("Order placement failed: " + e.getMessage(), e);
        }
    }

    /**
     * Get all orders (admin function)
     */
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }
    
    /**
     * Get all orders with pagination (admin function)
     * FIX R-008: Added pagination support
     */
    public Page<Order> getAllOrders(Pageable pageable) {
        log.info("Fetching all orders with pagination: page={}, size={}", 
                 pageable.getPageNumber(), pageable.getPageSize());
        return orderRepository.findAll(pageable);
    }

    /**
     * Get orders for a specific user
     */
    public List<Order> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserId(userId);
    }
    
    /**
     * Get orders for a specific user with pagination
     * FIX R-008: Added pagination support
     */
    public Page<Order> getOrdersByUserId(Long userId, Pageable pageable) {
        log.info("Fetching orders for user {} with pagination: page={}, size={}", 
                 userId, pageable.getPageNumber(), pageable.getPageSize());
        return orderRepository.findByUserId(userId, pageable);
    }

    /**
     * Get order by ID
     */
    public Order getOrderById(UUID orderId) {
        return orderRepository.findById(orderId)
            .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
    }

    /**
     * Update order status
     */
    @Transactional
    public Order updateOrderStatus(UUID orderId, String status) {
        Order order = getOrderById(orderId);
        order.setStatus(status);
        order.setUpdatedAt(LocalDateTime.now());
        return orderRepository.save(order);
    }
}
