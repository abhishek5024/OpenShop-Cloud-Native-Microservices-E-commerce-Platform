package com.openshop.cart.controller;

import com.openshop.cart.dto.CartItemDTO;
import com.openshop.cart.model.Cart;
import com.openshop.cart.model.CartItem;
import com.openshop.cart.service.CartService;
import com.openshop.cart.dto.CartDTO;
import com.openshop.order.service.OrderService;
import com.openshop.order.model.Order;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;

@Slf4j
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final OrderService orderService;

    @GetMapping
    public Cart getCart(@RequestHeader("X-User-Id") Long userId) {
        log.info("Fetching cart for userId: {}", userId);
        Cart cart = cartService.getCartByUserId(userId);
        log.debug("Cart retrieved for userId: {} with {} items", userId, cart.getItems() != null ? cart.getItems().size() : 0);
        return cart;
    }

    @PostMapping("/add")
    public Cart addItem(@RequestHeader("X-User-Id") Long userId, @RequestBody CartItem item) {
        log.info("Adding item to cart for userId: {}, productId: {}, quantity: {}", userId, item.getProductId(), item.getQuantity());
        Cart cart = cartService.addItem(userId, item);
        log.info("Item successfully added to cart for userId: {}", userId);
        return cart;
    }

    @DeleteMapping("/remove/{itemId}")
    public Cart removeItem(@RequestHeader("X-User-Id") Long userId, @PathVariable Long itemId) {
        log.info("Removing item from cart for userId: {}, itemId: {}", userId, itemId);
        Cart cart = cartService.removeItem(userId, itemId);
        log.info("Item successfully removed from cart for userId: {}", userId);
        return cart;
    }

    @DeleteMapping("/clear")
    public void clearCart(@RequestHeader("X-User-Id") Long userId) {
        log.info("Clearing cart for userId: {}", userId);
        cartService.clearCart(userId);
        log.info("Cart successfully cleared for userId: {}", userId);
    }

    @PostMapping("/checkout")
    public ResponseEntity<Object> checkout(@RequestHeader("X-User-Id") Long userId) {
        log.info("Checkout initiated for userId: {}", userId);
        Cart cart = cartService.getCartByUserId(userId);

        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            log.warn("Checkout failed for userId: {} - Cart is empty", userId);
            return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
        }

        try {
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

            
            // Direct method call to OrderService (no HTTP)
            Order order = orderService.placeCartOrder(cartDTO);
            
            log.info("Order successfully placed for userId: {} with orderId: {}", userId, order.getId());
            return ResponseEntity.ok(order);
            
        } catch (Exception e) {
            log.error("Failed to place order for userId: {} - Error: {}", userId, e.getMessage(), e);
            return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
        }
    }
}
