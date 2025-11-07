package com.openshop.productservice.service;

import com.openshop.productservice.client.InventoryClient;
import com.openshop.productservice.exception.ProductNotFoundException;
import com.openshop.productservice.exception.UnauthorizedException;
import com.openshop.productservice.model.Product;
import com.openshop.productservice.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService{

    private final ProductRepository productRepository;
    private final InventoryClient inventoryClient;


    public Product addProduct(Product product) {
        Product saved = productRepository.save(product);

        // Notify Inventory Service to create an inventory record with service name header
        inventoryClient.createInventory(
                new InventoryClient.InventoryRequest(saved.getId(), 0),
                "product-service");

        return saved;
    }


    public Product updateProduct(UUID id, Product updated, Long sellerId) {
        Product existing = productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));

        if (!existing.getSellerId().equals(sellerId)) {
            throw new UnauthorizedException("Unauthorized: you can only modify your own products");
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
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        if (!product.getSellerId().equals(sellerId)) {
            throw new UnauthorizedException("Unauthorized delete attempt");
        }
        productRepository.delete(product);
    }

    /**
     * Get all products with role-based filtering
     * - BUYER/CUSTOMER: Can see all ACTIVE products
     * - SELLER: Can see only their own products (all statuses)
     * - No role/anonymous: Can see all ACTIVE products
     */
    public List<Product> getAllProducts(Long userId, String role) {
        if ("SELLER".equalsIgnoreCase(role) && userId != null) {
            // Sellers can only see their own products
            return productRepository.findBySellerId(userId);
        }
        // Buyers and anonymous users see all active products
        return productRepository.findAll().stream()
                .filter(p -> "ACTIVE".equals(p.getStatus().name()))
                .collect(Collectors.toList());
    }

    public List<Product> getSellerProducts(Long sellerId) {
        return productRepository.findBySellerId(sellerId);
    }

    /**
     * Get product by ID with role-based access control
     * - BUYER/CUSTOMER: Can view only ACTIVE products
     * - SELLER: Can view their own products (all statuses)
     * - No role/anonymous: Can view only ACTIVE products
     */
    public Product getProductById(UUID id, Long userId, String role) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Product not found with id: " + id));
        
        // If seller, check if they own the product
        if ("SELLER".equalsIgnoreCase(role) && userId != null) {
            if (!product.getSellerId().equals(userId)) {
                throw new UnauthorizedException("You can only view your own products");
            }
            return product;
        }
        
        // For buyers and anonymous users, only allow viewing ACTIVE products
        if (!"ACTIVE".equals(product.getStatus().name())) {
            throw new ProductNotFoundException("Product not found with id: " + id);
        }
        
        return product;
    }
}
