package com.openshop.shipping.controller;

import com.openshop.shipping.model.Shipment;
import com.openshop.shipping.service.ShippingService;
import com.openshop.user.jwt.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

@RestController
@RequestMapping("/api/shipping")
@RequiredArgsConstructor
public class ShippingController {

    private final ShippingService shippingService;

    /**
     * Create shipment (POST /api/shipping)
     * Returns 201 Created with Location header
     */
    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Shipment> createShipment(@RequestParam UUID orderId,
                                   @RequestParam String address) {
        Long userId = SecurityUtils.getCurrentUserId();
        Shipment shipment = shippingService.createShipment(orderId, userId, address);
        
        return ResponseEntity.created(
            ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(orderId)
                .toUri()
        ).body(shipment);
    }

    /**
     * Get shipment by order ID (GET /api/shipping/{orderId})
     * Returns 200 OK or 404 Not Found
     */
    @GetMapping("/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Shipment> getShipment(@PathVariable UUID orderId) {
        Shipment shipment = shippingService.getShipmentByOrderId(orderId);
        if (shipment == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(shipment);
    }

    /**
     * Update shipment status (PATCH /api/shipping/{shipmentId}/status)
     * Returns 200 OK
     */
    @PatchMapping("/{shipmentId}/status")
    @PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
    public ResponseEntity<Shipment> updateStatus(@PathVariable UUID shipmentId, @RequestParam String status) {
        Shipment shipment = shippingService.updateShipmentStatus(shipmentId, status);
        return ResponseEntity.ok(shipment);
    }
}
