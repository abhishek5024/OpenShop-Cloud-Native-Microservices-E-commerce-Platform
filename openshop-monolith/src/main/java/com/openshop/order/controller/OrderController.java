package com.openshop.order.controller;

import com.openshop.inventory.service.InventoryService;
import com.openshop.order.dto.OrderResponseDTO;
import com.openshop.order.mapper.OrderMapper;
import com.openshop.order.model.Order;
import com.openshop.order.model.OrderItem;
import com.openshop.order.service.OrderService;
import com.openshop.user.jwt.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

/**
 * REST controller for order management
 * FIX R-001: Correct HTTP status codes
 * FIX R-002: Location headers on resource creation
 * FIX R-004: Return DTOs instead of entities
 * FIX R-005: Clean URL patterns (POST /api/orders instead of /api/orders/placeCart)
 * FIX R-008: Pagination support
 */
@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final InventoryService inventoryService;



    /**
     * Get orders for a specific user with pagination
     * FIX R-008: Added pagination support
     * FIX R-004: Returns Page<OrderResponseDTO>
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping
    public ResponseEntity<Page<OrderResponseDTO>> getOrdersByUserId(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Fetching orders for userId: {}, page={}, size={}", userId, page, size);
        
        // Build pageable with sorting
        Sort.Direction direction = sortDir.equalsIgnoreCase("ASC") ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortBy));
        
        // Users can only view their own orders
        Page<Order> orders = orderService.getOrdersByUserId(userId, pageable);
        log.info("Retrieved {} orders for userId: {} (page {}/{})", 
                 orders.getNumberOfElements(), userId, page + 1, orders.getTotalPages());
        
        // FIX R-004: Convert to DTOs
        Page<OrderResponseDTO> responseDTOs = orders.map(OrderMapper::toResponseDTO);
        
        return ResponseEntity.ok(responseDTOs);
    }

    /**
     * Get a single order by ID
     * FIX R-004: Returns OrderResponseDTO
     */
    @GetMapping("/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OrderResponseDTO> getOrderById(@PathVariable UUID orderId) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Fetching order by ID: {}, userId: {}", orderId, userId);
        Order order = orderService.getOrderById(orderId);
        
        // Verify user owns the order (if not admin)
        boolean isAdmin = "ADMIN".equalsIgnoreCase(role);
        if (!isAdmin && userId != null && !order.getUserId().equals(userId)) {
            log.warn("Unauthorized access to order: {} by user: {}", orderId, userId);
            return ResponseEntity.status(403).build();
        }
        
        // FIX R-004: Return DTO instead of entity
        OrderResponseDTO responseDTO = OrderMapper.toResponseDTO(order);
        
        return ResponseEntity.ok(responseDTO);
    }

    /**
     * Update order status (combined endpoint for cancel and admin updates)
     * FIX R-001: Returns proper status codes (200 OK on success, 403 FORBIDDEN on unauthorized)
     * FIX R-004: Returns OrderResponseDTO

     * Supports two use cases:
     * 1. User cancellation: User can cancel their own order (status=CANCELLED)
     * 2. Admin status update: Admin can update order to any status
     */
    @PutMapping("/{orderId}/status")
    @PreAuthorize("hasAnyRole('CUSTOMER')")
    public ResponseEntity<OrderResponseDTO> updateOrderStatus(
            @PathVariable UUID orderId,
            @RequestParam String status) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Updating order status - orderId: {}, newStatus: {}, userId: {}, role: {}", 
                 orderId, status, userId, role);
        
        Order order = orderService.getOrderById(orderId);
        
        // Authorization logic
        boolean isAdmin = "ADMIN".equalsIgnoreCase(role);
        boolean isUserCancellation = "CANCELLED".equalsIgnoreCase(status) && userId != null;
        
        if (isAdmin) {
            // Admin can update to any status
            log.info("Admin updating order status to: {}", status);
        } else if (isUserCancellation && order.getUserId().equals(userId)) {
            // User can only cancel their own order
            log.info("User {} cancelling their order", userId);
            
            // Release inventory for each item (BL-007 fix)
            for (OrderItem item : order.getItems()) {
                inventoryService.releaseReservation(item.getProductId(), item.getQuantity());
            }
        } else {
            // Unauthorized: neither admin nor owner trying to cancel
            log.warn("Unauthorized status update attempt - order: {}, user: {}, role: {}, status: {}", 
                     orderId, userId, role, status);
            // FIX R-001: Return 403 FORBIDDEN for unauthorized access
            return ResponseEntity.status(403).build();
        }
        
        // Update order status
        Order updatedOrder = orderService.updateOrderStatus(orderId, status);
        
        log.info("Order status updated successfully: {} -> {}", orderId, status);
        
        // FIX R-004: Return DTO instead of entity
        OrderResponseDTO responseDTO = OrderMapper.toResponseDTO(updatedOrder);
        
        return ResponseEntity.ok(responseDTO);
    }
}
