package com.openshop.cartservice.client;

import com.openshop.cartservice.model.Cart;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "order-service", url = "${order.service.url:http://order-service:8083}")
public interface OrderClient {

    @PostMapping("/api/orders/placeCart")
    String placeCartOrder(
            @RequestBody Cart cart,
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader(value = "X-User-Name", required = false) String username,
            @RequestHeader(value = "X-User-Role", required = false) String role
    );
}
