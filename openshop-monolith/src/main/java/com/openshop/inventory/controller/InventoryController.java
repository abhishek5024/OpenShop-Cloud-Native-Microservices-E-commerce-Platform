package com.openshop.inventory.controller;

import com.openshop.inventory.dto.InventoryRequest;
import com.openshop.inventory.exception.UnauthorizedException;
import com.openshop.inventory.model.Inventory;
import com.openshop.inventory.model.InventoryOperation;
import com.openshop.inventory.service.InventoryService;
import com.openshop.product.service.ProductService;
import com.openshop.user.service.UserDetailsImpl;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor

public class InventoryController {

    private final InventoryService inventoryService;
    private final ProductService productService;



    /**
     * Create new inventory for a product (POST /api/inventory)
     * Returns 201 Created with Location header
     */
    @PostMapping
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> createInventory(
            @Valid @RequestBody InventoryRequest req) {
        
        log.info("Create inventory request - productId: {}, quantity: {}",
                req.getProductId(), req.getQuantity());

        Long authenticatedUserId = null;
        Authentication authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserDetails userDetails && userDetails instanceof UserDetailsImpl authenticatedUser) {
                authenticatedUserId = authenticatedUser.getUser().getId();
            }

        if (authenticatedUserId == null) {
            log.warn("Authenticated user not found");
            throw new UnauthorizedException("User not authenticated");
        }
        
        Long productOwnerId = productService.getProductById(req.getProductId()).getSellerId();
        if (!authenticatedUserId.equals(productOwnerId)) {
            log.warn("User {} does not own product {}", authenticatedUserId, req.getProductId());
            throw new UnauthorizedException("You do not own this product");
        }

        Inventory inventory = Inventory.builder()
                .productId(req.getProductId())
                .quantity(req.getQuantity())
                .reservedQuantity(0)
                .build();
        Inventory created = inventoryService.createInventory(inventory);
        log.info("Inventory created successfully - productId: {}, inventoryId: {}", req.getProductId(), created.getId());
        
        // Return 201 Created with Location header
        return ResponseEntity.created(
            org.springframework.web.servlet.support.ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{productId}")
                .buildAndExpand(created.getProductId())
                .toUri()
        ).body(created);
    }

    /**
     * Increase inventory stock (PATCH /api/inventory/{productId}/increase)
     * Returns 200 OK
     */
    @PatchMapping("/{productId}/increase")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> increaseStock(
            @PathVariable String productId,
            @RequestParam Integer quantity) {

        log.info("Increase stock request - productId: {}, quantity: {}", productId, quantity);

        Long authenticatedUserId = null;
        Authentication authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserDetails userDetails && userDetails instanceof UserDetailsImpl authenticatedUser) {
                authenticatedUserId = authenticatedUser.getUser().getId();
            }

        if (authenticatedUserId == null) {
            log.warn("Authenticated user not found");
            throw new UnauthorizedException("User not authenticated");
        }
        
        java.util.UUID productUuid = java.util.UUID.fromString(productId);
        Long productOwnerId = productService.getProductById(productUuid).getSellerId();
        if (!authenticatedUserId.equals(productOwnerId)) {
            log.warn("User {} does not own product {}", authenticatedUserId, productId);
            throw new UnauthorizedException("You do not own this product");
        }

        InventoryRequest req = InventoryRequest.builder()
                .productId(productUuid)
                .quantity(quantity)
                .operation(InventoryOperation.INCREASE)
                .build();
                
        Inventory updated = inventoryService.addStock(req, authenticatedUserId);
        log.info("Stock increased successfully - productId: {}, newQuantity: {}", productId, updated.getQuantity());
        return ResponseEntity.ok(updated);
    }

    /**
     * Decrease inventory stock (PATCH /api/inventory/{productId}/decrease)
     * Returns 200 OK
     */
    @PatchMapping("/{productId}/decrease")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<Inventory> decreaseStock(
            @PathVariable String productId,
            @RequestParam Integer quantity) {

        log.info("Decrease stock request - productId: {}, quantity: {}", productId, quantity);

        Long authenticatedUserId = null;
        Authentication authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserDetails userDetails && userDetails instanceof UserDetailsImpl authenticatedUser) {
                authenticatedUserId = authenticatedUser.getUser().getId();
            }

        if (authenticatedUserId == null) {
            log.warn("Authenticated user not found");
            throw new UnauthorizedException("User not authenticated");
        }
        
        java.util.UUID productUuid = java.util.UUID.fromString(productId);
        Long productOwnerId = productService.getProductById(productUuid).getSellerId();
        if (!authenticatedUserId.equals(productOwnerId)) {
            log.warn("User {} does not own product {}", authenticatedUserId, productId);
            throw new UnauthorizedException("You do not own this product");
        }

        InventoryRequest req = InventoryRequest.builder()
                .productId(productUuid)
                .quantity(quantity)
                .operation(InventoryOperation.DECREASE)
                .build();
                
        Inventory updated = inventoryService.reduceStock(req);
        log.info("Stock reduced successfully - productId: {}, newQuantity: {}", productId, updated.getQuantity());
        return ResponseEntity.ok(updated);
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


}
