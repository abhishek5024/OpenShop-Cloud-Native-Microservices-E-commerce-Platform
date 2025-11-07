package com.openshop.cartservice.service;

import com.openshop.cartservice.client.ProductClient;
import com.openshop.cartservice.dto.ProductResponse;
import com.openshop.cartservice.exception.UnauthorizedException;
import com.openshop.cartservice.model.Cart;
import com.openshop.cartservice.model.CartItem;
import com.openshop.cartservice.repository.CartRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CartService {

    private final ProductClient productClient;
    private final CartRepository cartRepository;

    @Transactional
    public Cart getCartByUserId(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseGet(() -> cartRepository.save(Cart.builder().userId(userId).build()));
    }

    @Transactional
    public Cart addItem(Long userId, CartItem item) {
        // Fetch product details from productservice before adding to cart
        ProductResponse product = productClient.getProductById(item.getProductId(), userId.toString(), "cart-service");
        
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
        
        // Verify that the item belongs to this user's cart
        boolean itemExists = cart.getItems().stream()
                .anyMatch(i -> i.getId().equals(itemId));
        
        if (!itemExists) {
            throw new UnauthorizedException("Cart item does not belong to your cart or does not exist");
        }
        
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
