package com.openshop.product.mapper;

import com.openshop.product.dto.ProductResponseDTO;
import com.openshop.product.model.Product;

/**
 * Mapper utility for converting Product entities to DTOs
 * FIX R-004: Proper entity-to-DTO conversion
 */
public class ProductMapper {
    
    private ProductMapper() {
        // Utility class, no instantiation
    }
    
    /**
     * Convert Product entity to ProductResponseDTO
     */
    public static ProductResponseDTO toResponseDTO(Product product) {
        if (product == null) {
            return null;
        }
        
        return ProductResponseDTO.builder()
                .id(product.getId())
                .name(product.getName())
                .description(product.getDescription())
                .category(product.getCategory())
                .price(product.getPrice())
                .currency(product.getCurrency())
                .sku(product.getSku())
                .imageUrl(product.getImageUrl())
                .status(product.getStatus())
                .sellerId(product.getSellerId())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }
}
