package com.openshop.inventory.controller;

import com.openshop.inventory.dto.InventoryRequest;
import com.openshop.inventory.exception.UnauthorizedException;
import com.openshop.inventory.model.Inventory;
import com.openshop.inventory.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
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
        
        log.info("Create inventory request - productId: {}, quantity: {}, role: {}, service: {}", 
                req.getProductId(), req.getQuantity(), role, serviceName);
        
        // Only allow SELLER role or internal service calls to create inventory
        if (!"SELLER".equalsIgnoreCase(role) && !"product-service".equalsIgnoreCase(serviceName)) {
            log.warn("Unauthorized inventory creation attempt - role: {}, service: {}", role, serviceName);
            throw new UnauthorizedException("Only sellers or internal services can create inventory");
        }
        

        Inventory inventory = Inventory.builder()
                .productId(req.getProductId())
                .quantity(req.getQuantity())
                .reservedQuantity(0)
                .build();
        Inventory created = inventoryService.createInventory(inventory);
        log.info("Inventory created successfully - productId: {}, inventoryId: {}", req.getProductId(), created.getId());
        return ResponseEntity.ok(created);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<Inventory> getInventory(@PathVariable String productId) {
        log.debug("Get inventory request - productId: {}", productId);
        // Anyone can view inventory levels (read-only)
        return inventoryService.getByProductId(productId)
                .map(inventory -> {
                    log.debug("Inventory found - productId: {}, quantity: {}", productId, inventory.getQuantity());
                    return ResponseEntity.ok(inventory);
                })
                .orElseGet(() -> {
                    log.debug("Inventory not found - productId: {}", productId);
                    return ResponseEntity.notFound().build();
                });
    }

    @PostMapping("/increase")
    public ResponseEntity<Object> increaseStock(
            @Valid @RequestBody InventoryRequest req,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Service-Name", required = false) String serviceName) {
        
        log.info("Increase stock request - productId: {}, quantity: {}, userId: {}, role: {}, service: {}", 
                req.getProductId(), req.getQuantity(), userId, role, serviceName);
        
        // Only allow SELLER role or internal service calls (product-service, order-service for compensation) to increase stock
        if (!"SELLER".equalsIgnoreCase(role) && 
            !"product-service".equalsIgnoreCase(serviceName) && 
            !"order-service".equalsIgnoreCase(serviceName)) {
            log.warn("Unauthorized stock increase attempt - role: {}, service: {}", role, serviceName);
            throw new UnauthorizedException("Only sellers or internal services can increase stock");
        }
        
        Inventory updated = inventoryService.addStock(req, userId, role);
        log.info("Stock increased successfully - productId: {}, newQuantity: {}", req.getProductId(), updated.getQuantity());
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/reduce")
    public ResponseEntity<Object> reduceStock(
            @Valid @RequestBody InventoryRequest req,
            @RequestHeader(value = "X-Service-Name", required = false) String serviceName) {
        
        log.info("Reduce stock request - productId: {}, quantity: {}, service: {}", 
                req.getProductId(), req.getQuantity(), serviceName);
        
        // Only allow internal service calls (order-service) to reduce stock
        if (!"order-service".equalsIgnoreCase(serviceName)) {
            log.warn("Unauthorized stock reduction attempt - service: {}", serviceName);
            throw new UnauthorizedException("Only internal services can reduce stock");
        }
        
        try {
            Inventory updated = inventoryService.reduceStock(req);
            log.info("Stock reduced successfully - productId: {}, newQuantity: {}", req.getProductId(), updated.getQuantity());
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            log.error("Failed to reduce stock - productId: {}, quantity: {} - Error: {}", 
                    req.getProductId(), req.getQuantity(), e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
