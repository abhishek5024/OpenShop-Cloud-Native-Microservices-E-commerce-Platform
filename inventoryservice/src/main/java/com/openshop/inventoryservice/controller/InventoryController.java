package com.openshop.inventoryservice.controller;

import com.openshop.inventoryservice.dto.InventoryRequest;
import com.openshop.inventoryservice.model.Inventory;
import com.openshop.inventoryservice.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @PostMapping("/create")
    public ResponseEntity<Inventory> createInventory(@Valid @RequestBody InventoryRequest req) {
        Inventory created = inventoryService.createInventory(req);
        return ResponseEntity.ok(created);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<?> getInventory(@PathVariable String productId) {
        return inventoryService.getByProductId(productId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/increase")
    public ResponseEntity<?> increaseStock(@Valid @RequestBody InventoryRequest req) {
        return ResponseEntity.ok(inventoryService.addStock(req));
    }

    @PostMapping("/reduce")
    public ResponseEntity<?> reduceStock(@Valid @RequestBody InventoryRequest req) {
        try {
            return ResponseEntity.ok(inventoryService.reduceStock(req));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}

