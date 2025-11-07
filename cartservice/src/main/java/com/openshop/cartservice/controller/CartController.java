package com.openshop.cartservice.controller;

import com.openshop.cartservice.client.OrderClient;
import com.openshop.cartservice.model.Cart;
import com.openshop.cartservice.model.CartItem;
import com.openshop.cartservice.service.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final OrderClient orderClient;

    @GetMapping
    public Cart getCart(@RequestHeader("X-User-Id") Long userId) {
        return cartService.getCartByUserId(userId);
    }

    @PostMapping("/add")
    public Cart addItem(@RequestHeader("X-User-Id") Long userId, @RequestBody CartItem item) {
        return cartService.addItem(userId, item);
    }

    @DeleteMapping("/remove/{itemId}")
    public Cart removeItem(@RequestHeader("X-User-Id") Long userId, @PathVariable Long itemId) {
        return cartService.removeItem(userId, itemId);
    }

    @DeleteMapping("/clear")
    public void clearCart(@RequestHeader("X-User-Id") Long userId) {
        cartService.clearCart(userId);
    }

    @PostMapping("/checkout")
    public ResponseEntity<String> checkout(@RequestHeader("X-User-Id") Long userId,
                                          @RequestHeader(value = "X-User-Name", required = false) String username,
                                          @RequestHeader(value = "X-User-Role", required = false) String role) {
        Cart cart = cartService.getCartByUserId(userId);

        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            return ResponseEntity.badRequest().body("Cart is empty. Cannot checkout.");
        }

        try {
            // Send cart to OrderService with user context headers
            // Note: OrderService will clear the cart after successful order placement
            String result = orderClient.placeCartOrder(cart, userId.toString(), username, role);
            
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Failed to place order: " + e.getMessage());
        }
    }
}
