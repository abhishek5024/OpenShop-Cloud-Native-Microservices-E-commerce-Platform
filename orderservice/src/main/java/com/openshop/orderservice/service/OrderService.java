package com.openshop.orderservice.service;

import com.openshop.orderservice.dto.CartDTO;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderItem;
import com.openshop.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final OrderSagaOrchestrator orderSagaOrchestrator;
    private final RestTemplate restTemplate;
    
    private static final String CART_SERVICE_CLEAR_URL = "http://localhost:8085/api/cart/clear";

    public Order placeCartOrder(CartDTO cart) {
        // Create OrderItem objects from cart items
        List<OrderItem> orderItems = cart.getItems().stream()
            .map(item -> OrderItem.builder()
                .productId(UUID.fromString(item.getProductId()))
                .quantity(item.getQuantity())
                .price(item.getPrice())
                .build())
            .collect(Collectors.toList());

        double totalPrice = orderItems.stream().mapToDouble(i -> i.getPrice() * i.getQuantity()).sum();

        Order order = Order.builder()
            .userId(cart.getUserId())
            .totalPrice(totalPrice)
            .status("CREATED")
            .createdAt(LocalDateTime.now())
            .items(orderItems)
            .build();

        // Save order first
        orderRepository.save(order);

        // Pass order to orchestrator for saga flow
        Order confirmedOrder = orderSagaOrchestrator.placeOrderSaga(order);
        
        // Clear cart only if order is confirmed
        if ("CONFIRMED".equals(confirmedOrder.getStatus())) {
            clearCart(cart.getUserId());
        }
        
        return confirmedOrder;
    }
    
    private void clearCart(Long userId) {
        try {
            log.info("Attempting to clear cart for user: {}", userId);
            
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-User-Id", userId.toString());
            
            HttpEntity<Void> request = new HttpEntity<>(headers);
            
            restTemplate.exchange(CART_SERVICE_CLEAR_URL, HttpMethod.DELETE, request, Void.class);
            log.info("Cart cleared successfully for user: {}", userId);
        } catch (RestClientException e) {
            // Don't fail the order if cart clearing fails
            // This can be retried later via a scheduled job if needed
            log.error("Failed to clear cart for user: {} - order still confirmed", userId, e);
        }
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public List<Order> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserId(userId);
    }
}
