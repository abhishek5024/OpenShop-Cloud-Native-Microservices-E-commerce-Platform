# Circular Dependency Fix - Product Creation

## Problem Description

When creating a product, a circular loop was occurring:

1. **ProductService.addProduct()** saves the product to the database
2. Calls **InventoryClient.createInventory()** to create inventory record
3. **InventoryService.createInventory()** validates product existence by calling **ProductClient.productExists()**
4. **ProductClient.productExists()** calls ProductService GET endpoint `/api/products/{id}`
5. This creates a circular dependency where:
   - Product service tries to create inventory
   - Inventory service tries to validate product exists
   - Product might not be fully accessible yet, causing an error

## Root Cause

The inventory service was performing product validation even for internal service calls from the product service. Since the product service has already saved the product to the database before calling the inventory service, this validation was unnecessary and created a circular dependency.

## Solution Implemented

### 1. Modified InventoryService.createInventory() Method

**File:** `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryService.java`

Added a `skipProductValidation` boolean parameter to allow bypassing product validation when called from product-service:

```java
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
```

### 2. Updated InventoryController.createInventory() Method

**File:** `inventoryservice/src/main/java/com/openshop/inventoryservice/controller/InventoryController.java`

Modified the controller to detect internal calls from product-service and skip validation:

```java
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
```

## How It Works Now

1. **ProductService** saves the product to the database
2. **ProductService** calls **InventoryService** with `X-Service-Name: product-service` header
3. **InventoryController** detects the internal service call and sets `skipValidation = true`
4. **InventoryService** skips product existence validation and directly creates the inventory record
5. Product creation completes successfully without circular dependency

## Benefits

- ✅ Eliminates circular dependency between product and inventory services
- ✅ Maintains validation for external calls (SELLER role still validates product exists)
- ✅ Preserves security - only product-service can bypass validation
- ✅ Improves performance by avoiding unnecessary validation on internal calls
- ✅ Maintains data integrity - product is already validated and saved before inventory creation

## Testing

To test the fix:

1. Start all services
2. Login as a SELLER
3. Create a new product using the product creation endpoint
4. Verify that:
   - Product is created successfully
   - Inventory record is created with quantity 0
   - No circular dependency error occurs

## Files Modified

1. `inventoryservice/src/main/java/com/openshop/inventoryservice/service/InventoryService.java`
2. `inventoryservice/src/main/java/com/openshop/inventoryservice/controller/InventoryController.java`
