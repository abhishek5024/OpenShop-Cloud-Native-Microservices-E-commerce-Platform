package com.openshop.cartservice.controller;

import com.openshop.cartservice.model.Cart;
import com.openshop.cartservice.model.CartItem;
import com.openshop.cartservice.service.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final RestTemplate restTemplate = new RestTemplate();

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

        // Send cart to OrderService with user context headers
        String orderServiceUrl = "http://localhost:8083/api/orders/placeCart";
        
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", userId.toString());
        if (username != null) {
            headers.set("X-User-Name", username);
        }
        if (role != null) {
            headers.set("X-User-Role", role);
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        
        HttpEntity<Cart> request = new HttpEntity<>(cart, headers);
        
        ResponseEntity<String> response =
                restTemplate.postForEntity(orderServiceUrl, request, String.class);

        // Clear the cart if order placement succeeds
        if (response.getStatusCode().is2xxSuccessful()) {
            cartService.clearCart(userId);
        }

        return response;
    }
}
