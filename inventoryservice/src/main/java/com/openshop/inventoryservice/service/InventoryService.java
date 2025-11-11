package com.openshop.inventoryservice.service;

import com.openshop.inventoryservice.client.ProductClient;
import com.openshop.inventoryservice.dto.ProductDTO;
import com.openshop.inventoryservice.dto.InventoryRequest;
import com.openshop.inventoryservice.model.Inventory;
import com.openshop.inventoryservice.repository.InventoryRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final ProductClient productClient;

    public Optional<Inventory> getByProductId(String productId) {
        return inventoryRepository.findByProductId(UUID.fromString(productId));
    }

    public Inventory createInventory(InventoryRequest req, boolean skipProductValidation) {
        // Only validate product exists if not called from product-service
        if (!skipProductValidation && !productClient.productExists(req.getProductId())) {
            throw new IllegalArgumentException("Cannot create inventory: Product does not exist with id " + req.getProductId());
        }
        
        Inventory inventory = Inventory.builder()
                .productId(UUID.fromString(req.getProductId()))
                .quantity(req.getQuantity())
                .build();
        return inventoryRepository.save(inventory);
    }


    @Transactional
    public Inventory addStock(InventoryRequest req, Long userId, String role) {
        UUID pid = UUID.fromString(req.getProductId());
        
        // Get product details including seller ID
        ProductDTO product = productClient.getProductDetails(req.getProductId());
        if (product == null) {
            throw new IllegalArgumentException("Cannot add stock: Product does not exist with id " + req.getProductId());
        }
        
        // If user is a SELLER, verify they own the product
        if ("SELLER".equalsIgnoreCase(role) && userId != null &&
                (product.getSellerId() == null || !product.getSellerId().equals(userId))) {
            throw new RuntimeException("Unauthorized: You can only modify inventory for your own products");
        }

        
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElse(Inventory.builder().productId(pid).quantity(0).build());
        inv.setQuantity(inv.getQuantity() + req.getQuantity());
        return inventoryRepository.save(inv);
    }

    @Transactional
    public Inventory reduceStock(InventoryRequest req) {
        UUID pid = UUID.fromString(req.getProductId());
        Inventory inv = inventoryRepository.findByProductId(pid)
                .orElseThrow(() -> new RuntimeException("Product not found in inventory"));
        if (inv.getQuantity() < req.getQuantity()) {
            throw new RuntimeException("Insufficient stock");
        }
        inv.setQuantity(inv.getQuantity() - req.getQuantity());
        return inventoryRepository.save(inv);
    }
}
