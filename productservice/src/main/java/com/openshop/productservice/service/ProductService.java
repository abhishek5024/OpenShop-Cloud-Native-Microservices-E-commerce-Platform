package com.openshop.productservice.service;

import com.openshop.productservice.model.Product;
import com.openshop.productservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductService{

    private final ProductRepository productRepository;
    private final RestTemplate restTemplate;


    public Product addProduct(Product product) {
        Product saved = productRepository.save(product);

        // Notify Inventory Service to create an inventory record
        String inventoryUrl = "http://localhost:8086/api/inventory/create";
        restTemplate.postForObject(inventoryUrl,
                new InventoryRequest(saved.getId(), 0),
                Void.class);

        return saved;
    }


    public Product updateProduct(UUID id, Product updated, Long sellerId) {
        Product existing = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        if (!existing.getSellerId().equals(sellerId)) {
            throw new RuntimeException("Unauthorized: you can only modify your own products");
        }

        existing.setPrice(updated.getPrice());
        existing.setDescription(updated.getDescription());
        existing.setCategory(updated.getCategory());
        existing.setImageUrl(updated.getImageUrl());
        existing.setStatus(updated.getStatus());

        return productRepository.save(existing);
    }

    public void deleteProduct(UUID id, Long sellerId) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        if (!product.getSellerId().equals(sellerId)) {
            throw new RuntimeException("Unauthorized delete attempt");
        }
        productRepository.delete(product);
    }


    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }


    public List<Product> getSellerProducts(Long sellerId) {
        return productRepository.findBySellerId(sellerId);
    }


    public Product getProductById(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
    }

    // Inner class for request body to InventoryService
    record InventoryRequest(UUID productId, int quantity) {}
}
