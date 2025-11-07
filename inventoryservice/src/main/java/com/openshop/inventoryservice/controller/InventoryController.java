package com.openshop.inventoryservice.controller;

import com.openshop.inventoryservice.dto.InventoryRequest;
import com.openshop.inventoryservice.exception.UnauthorizedException;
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
    public ResponseEntity<Inventory> createInventory(
            @Valid @RequestBody InventoryRequest req,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Service-Name", required = false) String serviceName) {
        
        // Only allow SELLER role or internal service calls to create inventory
        if (!"SELLER".equalsIgnoreCase(role) && !"product-service".equalsIgnoreCase(serviceName)) {
            throw new UnauthorizedException("Only sellers or internal services can create inventory");
        }
        
        // Skip product validation if called from product-service to avoid circular dependency
        boolean skipValidation = "product-service".equalsIgnoreCase(serviceName);
        Inventory created = inventoryService.createInventory(req, skipValidation);
        return ResponseEntity.ok(created);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<?> getInventory(@PathVariable String productId) {
        // Anyone can view inventory levels (read-only)
        return inventoryService.getByProductId(productId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/increase")
    public ResponseEntity<?> increaseStock(
            @Valid @RequestBody InventoryRequest req,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Service-Name", required = false) String serviceName) {
        
        // Only allow SELLER role or internal service calls (product-service, order-service for compensation) to increase stock
        if (!"SELLER".equalsIgnoreCase(role) && 
            !"product-service".equalsIgnoreCase(serviceName) && 
            !"order-service".equalsIgnoreCase(serviceName)) {
            throw new UnauthorizedException("Only sellers or internal services can increase stock");
        }
        
        return ResponseEntity.ok(inventoryService.addStock(req, userId, role));
    }

    @PostMapping("/reduce")
    public ResponseEntity<?> reduceStock(
            @Valid @RequestBody InventoryRequest req,
            @RequestHeader(value = "X-Service-Name", required = false) String serviceName) {
        
        // Only allow internal service calls (order-service) to reduce stock
        if (!"order-service".equalsIgnoreCase(serviceName)) {
            throw new UnauthorizedException("Only internal services can reduce stock");
        }
        
        try {
            return ResponseEntity.ok(inventoryService.reduceStock(req));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
