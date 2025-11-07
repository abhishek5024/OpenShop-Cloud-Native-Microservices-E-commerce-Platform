package com.openshop.productservice.controller;

import com.openshop.productservice.exception.UnauthorizedException;
import com.openshop.productservice.model.Product;
import com.openshop.productservice.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @PostMapping
    public ResponseEntity<Product> createProduct(
            @RequestBody Product product,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role) {
        
        // Only SELLER role can create products
        if (!"SELLER".equalsIgnoreCase(role)) {
            throw new UnauthorizedException("Only sellers can create products");
        }
        
        // Set the sellerId from the authenticated user
        product.setSellerId(userId);
        return ResponseEntity.ok(productService.addProduct(product));
    }

    @PutMapping("/update/{id}")
    public Product update(
            @PathVariable UUID id,
            @RequestBody Product product,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role) {
        
        // Only SELLER role can update products
        if (!"SELLER".equalsIgnoreCase(role)) {
            throw new UnauthorizedException("Only sellers can update products");
        }
        
        return productService.updateProduct(id, product, userId);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProduct(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(productService.getProductById(id, userId, role));
    }

    @GetMapping
    public ResponseEntity<List<Product>> getAllProducts(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(productService.getAllProducts(userId, role));
    }

}
