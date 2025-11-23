package com.openshop.orderservice.service;

import com.openshop.orderservice.client.CartClient;
import com.openshop.orderservice.client.PaymentClient;
import com.openshop.orderservice.dto.CartDTO;
import com.openshop.orderservice.dto.PaymentRequest;
import com.openshop.orderservice.model.Order;
import com.openshop.orderservice.model.OrderItem;
import com.openshop.orderservice.model.OrderStatus;
import com.openshop.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.ProducerTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final ProducerTemplate camelProducerTemplate;
    private final RestTemplate restTemplate;
    private final EventPublisher eventPublisher;

    
    @org.springframework.beans.factory.annotation.Value("${cart.service.url:http://cart-service:8085}")
    private String cartServiceUrl;

    private final CartClient cartClient;
    private final PaymentClient paymentClient;

    public Order createOrder(Long userId,String idempotencyKey) {
        CartDTO cartDTO = cartClient.getCart(userId);

        if (cartDTO.getItems() == null || cartDTO.getItems().isEmpty()) {
            log.warn("Checkout failed for userId: {} - Cart is empty", userId);
            return null;
        }

        List<OrderItem> orderItems = cartDTO.getItems().stream()
                .map(item -> OrderItem.builder()
                        .productId(UUID.fromString(item.getProductId()))
                        .quantity(item.getQuantity())
                        .price(item.getPrice())
                        .build())
                .collect(Collectors.toList());

        double totalPrice = orderItems.stream().mapToDouble(i -> i.getPrice() * i.getQuantity()).sum();

        Order order = Order.builder()
                .userId(cartDTO.getUserId())
                .totalPrice(totalPrice)
                .status(OrderStatus.CREATED)
                .createdAt(LocalDateTime.now())
                .items(orderItems)
                .idempotencyKey(idempotencyKey)
                .build();

        // Save order first to generate ID
        orderRepository.save(order);

        PaymentRequest paymentRequest = PaymentRequest.builder()
                .orderId(order.getId())
                .userId(order.getUserId())
                .status(OrderStatus.CREATED.name())
                .amount(totalPrice)
                .build();

        paymentClient.initiatePayment(idempotencyKey,paymentRequest);

        return order;
    }

    public Order placeCartOrder(CartDTO cart) {
        log.info("Placing order for user: {} with {} items", cart.getUserId(), cart.getItems().size());
        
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
            .status(OrderStatus.CREATED)
            .createdAt(LocalDateTime.now())
            .items(orderItems)
            .build();

        // Save order first to generate ID
        orderRepository.save(order);
        
        log.info("Order created with ID: {}, sending to Camel saga", order.getId());

        // Prepare headers for Camel route
        Map<String, Object> headers = new HashMap<>();
        headers.put("orderId", order.getId());
        headers.put("userId", order.getUserId());
        
        try {
            // Send order to Camel saga route
            Order confirmedOrder = camelProducerTemplate.requestBodyAndHeaders(
                "direct:placeOrderSaga",
                order,
                headers,
                Order.class
            );
            
            log.info("Order saga completed with status: {}", confirmedOrder.getStatus());
            
            // Clear cart only if order is confirmed
            if ("CONFIRMED".equals(confirmedOrder.getStatus())) {
                clearCart(cart.getUserId());
            }
            
            return confirmedOrder;
            
        } catch (Exception e) {
            log.error("Order saga failed for order: {}", order.getId(), e);
            
            // Fetch updated order from database (saga may have updated it)
            Order failedOrder = orderRepository.findById(order.getId())
                .orElse(order);
            
            // If status wasn't set by saga, mark as failed
            if ("CREATED".equals(failedOrder.getStatus())) {
                failedOrder.setStatus(OrderStatus.PAYMENT_FAILED);
                orderRepository.save(failedOrder);
            }
            
            throw new RuntimeException("Order placement failed: " + e.getMessage(), e);
        }
    }
    
    private void clearCart(Long userId) {
        try {
            log.info("Attempting to clear cart for user: {}", userId);
            
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-User-Id", userId.toString());
            headers.set("X-Service-Name", "order-service");
            
            HttpEntity<Void> request = new HttpEntity<>(headers);
            
            String clearUrl = cartServiceUrl + "/api/cart/clear";
            restTemplate.exchange(clearUrl, HttpMethod.DELETE, request, Void.class);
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
