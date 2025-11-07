package com.openshop.inventoryservice.service;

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

    public Optional<Inventory> getByProductId(String productId) {
        return inventoryRepository.findByProductId(UUID.fromString(productId));
    }

    public Inventory createInventory(InventoryRequest req) {
        Inventory inventory = Inventory.builder()
                .productId(UUID.fromString(req.getProductId()))
                .quantity(req.getQuantity())
                .build();
        return inventoryRepository.save(inventory);
    }


    @Transactional
    public Inventory addStock(InventoryRequest req) {
        UUID pid = UUID.fromString(req.getProductId());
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
