package com.openshop.cart.controller;

import com.openshop.cart.dto.AddCartItemRequestDTO;
import com.openshop.cart.dto.CartItemDTO;
import com.openshop.cart.exception.InsufficientStockException;
import com.openshop.cart.model.Cart;
import com.openshop.cart.model.CartItem;
import com.openshop.cart.service.CartService;
import com.openshop.cart.dto.CartDTO;
import com.openshop.inventory.model.Inventory;
import com.openshop.inventory.service.InventoryService;
import com.openshop.order.exception.OrderPlacementException;
import com.openshop.order.service.OrderService;
import com.openshop.order.model.Order;
import com.openshop.user.jwt.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;

@Slf4j
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final OrderService orderService;
    private final InventoryService inventoryService;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public Cart getCart() {
        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Fetching cart for userId: {}", userId);
        Cart cart = cartService.getCartByUserId(userId);
        log.debug("Cart retrieved for userId: {} with {} items", userId, cart.getItems() != null ? cart.getItems().size() : 0);
        return cart;
    }

    @PostMapping("/items")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Cart addItem(@Valid @RequestBody AddCartItemRequestDTO dto) {

        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Adding item to cart for userId: {}, productId: {}, quantity: {}", 
                 userId, dto.getProductId(), dto.getQuantity());
        
        CartItem item = CartItem.builder()
                .productId(dto.getProductId())
                .quantity(dto.getQuantity())
                .build();
        
        Cart cart = cartService.addItem(userId, item);
        log.info("Item successfully added to cart for userId: {}", userId);
        return cart;
    }

    @DeleteMapping("/items/{itemId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Cart removeItem(@PathVariable Long itemId) {
        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Removing item from cart for userId: {}, itemId: {}", userId, itemId);
        Cart cart = cartService.removeItem(userId, itemId);
        log.info("Item successfully removed from cart for userId: {}", userId);
        return cart;
    }

    @DeleteMapping("/items")
    @PreAuthorize("hasRole('CUSTOMER')")
    public void clearCart() {
        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Clearing cart for userId: {}", userId);
        cartService.clearCart(userId);
        log.info("Cart successfully cleared for userId: {}", userId);
    }

    @PostMapping("/checkout")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<Order> checkout() {
        Long userId = SecurityUtils.getCurrentUserId();
        log.info("Checkout initiated for userId: {}", userId);
        
        Cart cart = cartService.getCartByUserId(userId);

        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            log.warn("Checkout failed for userId: {} - Cart is empty", userId);
            throw new IllegalArgumentException("Cart is empty. Cannot checkout.");
        }

        // Validate stock availability
        for (CartItem item : cart.getItems()) {
            try {
                Inventory inventory = inventoryService.getByProductId(item.getProductId());
                int available = inventory.getQuantity() - inventory.getReservedQuantity();
                if (available < item.getQuantity()) {
                    log.warn("Insufficient stock for product: {}, available: {}, requested: {}", 
                             item.getProductId(), available, item.getQuantity());
                    throw new InsufficientStockException(
                        String.format("Insufficient stock for product: %s. Available: %d, Requested: %d", 
                                      item.getProductId(), available, item.getQuantity()));
                }
            } catch (InsufficientStockException e) {
                throw e; // Re-throw custom exceptions
            } catch (Exception e) {
                log.error("Error checking inventory for product: {}", item.getProductId(), e);
                throw new OrderPlacementException("Failed to verify inventory availability", e);
            }
        }

        log.info("Placing order for userId: {} with {} items", userId, cart.getItems().size());
        
        // Convert Cart to CartDTO for OrderService
        CartDTO cartDTO = CartDTO.builder()
            .userId(userId)
            .items(new ArrayList<>(
                cart.getItems().stream()
                    .map(item -> CartItemDTO.builder()
                        .productId(item.getProductId().toString())
                        .quantity(item.getQuantity())
                        .price(item.getPrice())
                        .build())
                    .toList()
            )).build();

        try {
            // Direct method call to OrderService
            Order order = orderService.placeCartOrder(cartDTO);
            log.info("Order successfully placed for userId: {} with orderId: {}", userId, order.getId());
            return ResponseEntity.ok(order);
        } catch (RuntimeException e) {
            log.error("Failed to place order for userId: {} - Error: {}", userId, e.getMessage(), e);
            throw new OrderPlacementException("Failed to place order: " + e.getMessage(), e);
        }
    }
}
