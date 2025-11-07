package com.openshop.cartservice.service;

import com.openshop.cartservice.dto.ProductResponse;
import com.openshop.cartservice.model.Cart;
import com.openshop.cartservice.model.CartItem;
import com.openshop.cartservice.repository.CartRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
public class CartService {

    // URL of the productservice (update with actual host/port if needed)
    private static final String PRODUCT_SERVICE_URL = "http://localhost:8082/api/products/{id}";

    private final RestTemplate restTemplate = new RestTemplate();

    private final CartRepository cartRepository;

    @Transactional
    public Cart getCartByUserId(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseGet(() -> cartRepository.save(Cart.builder().userId(userId).build()));
    }

    @Transactional
    public Cart addItem(Long userId, CartItem item) {
        // Fetch product details from productservice before adding to cart
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Id", userId.toString());
        
        HttpEntity<Void> request = new HttpEntity<>(headers);
        
        ResponseEntity<ProductResponse> response = restTemplate.exchange(
                PRODUCT_SERVICE_URL,
                org.springframework.http.HttpMethod.GET,
                request,
                ProductResponse.class,
                item.getProductId()
        );

        ProductResponse product = response.getBody();
        if (product == null || product.getStatus() == null || !product.getStatus().equals("ACTIVE")) {
            throw new IllegalArgumentException("Product not available or does not exist");
        }
        // Optionally, validate stock, price, etc. using product info

        item.setPrice(product.getPrice());

        Cart cart = getCartByUserId(userId);
        cart.addItem(item);
        return cartRepository.save(cart);

    }

    @Transactional
    public Cart removeItem(Long userId, Long itemId) {
        Cart cart = getCartByUserId(userId);
        cart.getItems().removeIf(i -> i.getId().equals(itemId));
        return cartRepository.save(cart);
    }

    @Transactional
    public void clearCart(Long userId) {
        Cart cart = getCartByUserId(userId);
        cart.clearItems();
        cartRepository.save(cart);
    }
}
