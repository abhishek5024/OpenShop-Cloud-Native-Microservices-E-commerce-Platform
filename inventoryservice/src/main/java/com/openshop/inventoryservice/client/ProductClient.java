package com.openshop.inventoryservice.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductClient {

    private final RestTemplate restTemplate;

    @Value("${product.service.url:http://product-service:8082}")
    private String productServiceUrl;

    /**
     * Check if a product exists by calling the product service
     */
    public boolean productExists(String productId) {
        try {
            String url = productServiceUrl + "/api/products/" + productId;
            log.info("Checking if product exists: {}", productId);
            
            HttpHeaders headers = new HttpHeaders();
            HttpEntity<Void> request = new HttpEntity<>(headers);
            
            ResponseEntity<Object> response = restTemplate.exchange(
                url, 
                HttpMethod.GET, 
                request, 
                Object.class
            );
            
            return response.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            log.error("Error checking product existence for productId: {}", productId, e);
            return false;
        }
    }

    /**
     * Get product details including seller ID
     */
    public ProductDTO getProductDetails(String productId) {
        try {
            String url = productServiceUrl + "/api/products/" + productId;
            log.info("Fetching product details for productId: {}", productId);
            
            HttpHeaders headers = new HttpHeaders();
            HttpEntity<Void> request = new HttpEntity<>(headers);
            
            ResponseEntity<Map> response = restTemplate.exchange(
                url, 
                HttpMethod.GET, 
                request, 
                Map.class
            );
            
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                ProductDTO product = new ProductDTO();
                product.setProductId(productId);
                
                // Handle sellerId as either Integer or Long
                Object sellerIdObj = body.get("sellerId");
                if (sellerIdObj instanceof Integer) {
                    product.setSellerId(((Integer) sellerIdObj).longValue());
                } else if (sellerIdObj instanceof Long) {
                    product.setSellerId((Long) sellerIdObj);
                }
                
                return product;
            }
            return null;
        } catch (Exception e) {
            log.error("Error fetching product details for productId: {}", productId, e);
            return null;
        }
    }

    // DTO class for product details
    public static class ProductDTO {
        private String productId;
        private Long sellerId;

        public String getProductId() {
            return productId;
        }

        public void setProductId(String productId) {
            this.productId = productId;
        }

        public Long getSellerId() {
            return sellerId;
        }

        public void setSellerId(Long sellerId) {
            this.sellerId = sellerId;
        }
    }
}
