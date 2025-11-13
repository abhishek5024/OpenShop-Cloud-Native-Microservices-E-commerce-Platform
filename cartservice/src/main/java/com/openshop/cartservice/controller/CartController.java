package com.openshop.cartservice.controller;

import com.openshop.cartservice.client.OrderClient;
import com.openshop.cartservice.model.Cart;
import com.openshop.cartservice.model.CartItem;
import com.openshop.cartservice.service.CartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final OrderClient orderClient;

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
    public ResponseEntity<String> checkout(@RequestHeader("X-User-Id") Long userId,
                                          @RequestHeader(value = "X-User-Name", required = false) String username,
                                          @RequestHeader(value = "X-User-Role", required = false) String role) {
        log.info("Checkout initiated for userId: {}", userId);
        Cart cart = cartService.getCartByUserId(userId);

        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            log.warn("Checkout failed for userId: {} - Cart is empty", userId);
            return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
        }

        try {
            log.info("Placing order for userId: {} with {} items", userId, cart.getItems().size());
            // Send cart to OrderService with user context headers
            // Note: OrderService will clear the cart after successful order placement
            String result = orderClient.placeCartOrder(cart, userId.toString(), username, role);
            log.info("Order successfully placed for userId: {}", userId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to place order for userId: {} - Error: {}", userId, e.getMessage(), e);
            return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
        }
    }
}
