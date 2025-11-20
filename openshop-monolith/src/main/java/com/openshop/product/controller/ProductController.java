package com.openshop.product.controller;

import com.openshop.product.dto.CreateProductRequestDTO;
import com.openshop.product.dto.ProductResponseDTO;
import com.openshop.product.mapper.ProductMapper;
import com.openshop.product.model.Product;
import com.openshop.product.service.ProductService;
import com.openshop.user.jwt.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

/**
 * REST controller for product management
 * FIX R-001: Correct HTTP status codes
 * FIX R-002: Location headers on resource creation
 * FIX R-004: Return DTOs instead of entities
 * FIX R-005: Clean URL patterns (removed /update prefix)
 * FIX R-008: Pagination support
 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Slf4j
public class ProductController {

    private final ProductService productService;

    /**
     * Create a new product
     * FIX R-001: Returns 201 CREATED instead of 200 OK
     * FIX R-002: Includes Location header pointing to created resource
     * FIX R-004: Uses CreateProductRequestDTO instead of Product entity
     */
    @PostMapping
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<ProductResponseDTO> createProduct(
            @Valid @RequestBody CreateProductRequestDTO request) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Received request to create product: name={}, category={}, userId={}, role={}", 
                 request.getName(), request.getCategory(), userId, role);
        
        // Convert DTO to entity
        Product product = Product.builder()
                .name(request.getName())
                .description(request.getDescription())
                .category(request.getCategory())
                .price(request.getPrice())
                .currency(request.getCurrency())
                .sku(request.getSku())
                .imageUrl(request.getImageUrl())
                .sellerId(userId)
                .build();
        
        log.debug("Creating product for seller {}: {}", userId, product);
        Product createdProduct = productService.addProduct(product);
        
        log.info("Product created successfully: id={}, name={}, sellerId={}", 
                 createdProduct.getId(), createdProduct.getName(), createdProduct.getSellerId());
        
        // FIX R-002: Build Location header
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(createdProduct.getId())
                .toUri();
        
        // FIX R-004: Return DTO instead of entity
        ProductResponseDTO responseDTO = ProductMapper.toResponseDTO(createdProduct);
        
        // FIX R-001: Return 201 CREATED with Location header
        return ResponseEntity.created(location).body(responseDTO);
    }

    /**
     * Update an existing product
     * FIX R-005: Clean URL pattern (PUT /api/products/{id} instead of PUT /api/products/update/{id})
     * FIX R-004: Returns DTO instead of entity
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<ProductResponseDTO> updateProduct(
            @PathVariable UUID id,
            @Valid @RequestBody CreateProductRequestDTO request) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Received request to update product: id={}, userId={}, role={}", id, userId, role);
        
        // Convert DTO to entity
        Product productUpdate = Product.builder()
                .name(request.getName())
                .description(request.getDescription())
                .category(request.getCategory())
                .price(request.getPrice())
                .currency(request.getCurrency())
                .sku(request.getSku())
                .imageUrl(request.getImageUrl())
                .build();
        
        log.debug("Updating product {} for seller {}", id, userId);
        Product updatedProduct = productService.updateProduct(id, productUpdate, userId);
        
        log.info("Product updated successfully: id={}, name={}, price={}", 
                 updatedProduct.getId(), updatedProduct.getName(), updatedProduct.getPrice());
        
        // FIX R-004: Return DTO instead of entity
        ProductResponseDTO responseDTO = ProductMapper.toResponseDTO(updatedProduct);
        
        return ResponseEntity.ok(responseDTO);
    }

    /**
     * Get a single product by ID
     * FIX R-004: Returns DTO instead of entity
     */
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponseDTO> getProduct(@PathVariable UUID id) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Received request to get product: id={}, userId={}, role={}", id, userId, role);
        
        Product product = productService.getProductById(id, userId, role);
        
        log.debug("Product retrieved: id={}, name={}, status={}", 
                  product.getId(), product.getName(), product.getStatus());
        
        // FIX R-004: Return DTO instead of entity
        ProductResponseDTO responseDTO = ProductMapper.toResponseDTO(product);
        
        return ResponseEntity.ok(responseDTO);
    }

    /**
     * Get all products with pagination support
     * FIX R-008: Added pagination with page, size, sortBy, and sortDir parameters
     * FIX R-004: Returns Page<ProductResponseDTO> instead of List<Product>
     */
    @GetMapping
    public ResponseEntity<Page<ProductResponseDTO>> getAllProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir) {
        
        Long userId = SecurityUtils.getCurrentUserId();
        String role = SecurityUtils.getCurrentUserRole();
        
        log.info("Received request to get all products: page={}, size={}, sortBy={}, sortDir={}, userId={}, role={}", 
                 page, size, sortBy, sortDir, userId, role);
        
        // Build pageable with sorting
        Sort.Direction direction = sortDir.equalsIgnoreCase("ASC") ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortBy));
        
        // Get paginated products from service
        Page<Product> products = productService.getAllProducts(userId, role, pageable);
        
        log.info("Retrieved {} products (page {}/{}) for user {} with role {}", 
                 products.getNumberOfElements(), page + 1, products.getTotalPages(), userId, role);
        
        // FIX R-004: Convert Page<Product> to Page<ProductResponseDTO>
        Page<ProductResponseDTO> responseDTOs = products.map(ProductMapper::toResponseDTO);
        
        return ResponseEntity.ok(responseDTOs);
    }
}
