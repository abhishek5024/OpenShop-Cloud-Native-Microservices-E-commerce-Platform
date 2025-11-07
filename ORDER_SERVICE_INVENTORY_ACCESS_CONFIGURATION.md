# Order Service to Inventory Service Access Configuration

## Overview
This document explains how the order service is configured to access inventory service endpoints for reducing and increasing inventory during order processing and compensation.

## Current Configuration

### Architecture
The order service makes **direct service-to-service calls** to the inventory service, bypassing the API Gateway. This is the correct approach for internal microservice communication.

### Service-to-Service Communication

#### Order Service Configuration
The order service is configured to call inventory service directly at:
```
http://inventory-service:8086/api/inventory
```

This URL is configured via the `${inventory.service.url}` property, which defaults to `http://inventory-service:8086`.

#### Endpoints Used

1. **Reduce Inventory** (`/api/inventory/reduce`)
   - Used by: `InventoryProcessor` (during order placement)
   - Purpose: Deducts stock when order is placed
   - Authentication: Requires `X-Service-Name: order-service` header

2. **Increase Inventory** (`/api/inventory/increase`)
   - Used by: `InventoryCompensationProcessor` (during compensation)
   - Purpose: Restores stock when payment fails or order is cancelled
   - Authentication: Requires `X-Service-Name: order-service` header

### Authentication Mechanism

The inventory service uses **header-based authentication** for internal service calls:

```java
@RequestHeader(value = "X-Service-Name", required = false) String serviceName
```

#### Inventory Controller Authorization Rules

1. **Reduce Stock** (`/api/inventory/reduce`)
   ```java
   // Only allow order-service to reduce stock
   if (!"order-service".equalsIgnoreCase(serviceName)) {
       throw new UnauthorizedException("Only internal services can reduce stock");
   }
   ```

2. **Increase Stock** (`/api/inventory/increase`)
   ```java
   // Allow SELLER role or internal services (product-service, order-service)
   if (!"SELLER".equalsIgnoreCase(role) && 
       !"product-service".equalsIgnoreCase(serviceName) && 
       !"order-service".equalsIgnoreCase(serviceName)) {
       throw new UnauthorizedException("Only sellers or internal services can increase stock");
   }
   ```

### Order Service Implementation

#### InventoryProcessor (Reduce Stock)
```java
HttpHeaders invHeaders = new HttpHeaders();
invHeaders.set("X-User-Id", order.getUserId().toString());
invHeaders.set("X-Correlation-ID", order.getId().toString());
invHeaders.set("X-Service-Name", "order-service");

HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
restTemplate.postForEntity(inventoryReduceUrl, invEntity, String.class);
```

#### InventoryCompensationProcessor (Increase Stock)
```java
HttpHeaders invHeaders = new HttpHeaders();
invHeaders.set("X-User-Id", order.getUserId().toString());
invHeaders.set("X-Correlation-ID", order.getId().toString());
invHeaders.set("X-Saga-Action", "COMPENSATION");
invHeaders.set("X-Service-Name", "order-service");

HttpEntity<InventoryRequest> invEntity = new HttpEntity<>(invReq, invHeaders);
restTemplate.postForEntity(inventoryIncreaseUrl, invEntity, String.class);
```

## Why Direct Service-to-Service Calls?

### Advantages
1. **Performance**: No additional network hop through API Gateway
2. **Simplicity**: Direct communication between services
3. **Security**: Internal network isolation, not exposed to external traffic
4. **Reliability**: Fewer components in the communication path

### API Gateway vs Direct Calls

- **API Gateway**: Used for external client requests (web/mobile apps)
- **Direct Calls**: Used for internal service-to-service communication

```
External Clients → API Gateway → Services
Internal Services → Direct HTTP → Services
```

## Security Considerations

### Current Implementation
1. **Header-based Authentication**: Services identify themselves via `X-Service-Name` header
2. **Network Isolation**: Services should be deployed in a private network
3. **Trust Model**: Services trust each other within the cluster

### Production Recommendations
For production environments, consider adding:
1. **mTLS**: Mutual TLS for service-to-service communication
2. **Service Mesh**: Tools like Istio or Linkerd for secure communication
3. **API Keys**: Shared secrets between services
4. **OAuth2 Client Credentials**: For more formal service authentication

## Configuration Properties

### Order Service (`application.yml`)
```yaml
inventory:
  service:
    url: http://inventory-service:8086
```

### Environment Variables
Can be overridden via:
```bash
INVENTORY_SERVICE_URL=http://inventory-service:8086
```

## Testing the Configuration

### 1. Verify Order Placement (Inventory Reduction)
```bash
# Place an order - should reduce inventory
curl -X POST http://localhost:8080/api/orders/placeCart \
  -H "Authorization: Bearer <jwt-token>" \
  -H "Content-Type: application/json" \
  -d '{...}'
```

### 2. Verify Payment Failure (Inventory Restoration)
```bash
# Trigger payment failure - should restore inventory
curl -X POST http://localhost:8084/api/payments/fail/<orderId> \
  -H "X-User-Id: 1"
```

### 3. Check Inventory Levels
```bash
# View inventory for a product
curl http://localhost:8080/api/inventory/<productId>
```

## Troubleshooting

### Common Issues

#### 1. "Only internal services can reduce stock" Error
**Cause**: Missing or incorrect `X-Service-Name` header  
**Solution**: Ensure order service sends `X-Service-Name: order-service` header

#### 2. Connection Refused to inventory-service:8086
**Cause**: Service discovery issue or inventory service not running  
**Solution**: 
- Check if inventory service is running
- Verify DNS resolution for `inventory-service`
- Check network connectivity between services

#### 3. Inventory Not Restored During Compensation
**Cause**: `X-Service-Name` header missing in compensation call  
**Solution**: Verify `InventoryCompensationProcessor` sends the header

## Files Involved

1. **Order Service**
   - `InventoryProcessor.java` - Reduces inventory during order placement
   - `InventoryCompensationProcessor.java` - Restores inventory during compensation
   - `OrderSagaRoute.java` - Orchestrates the saga flow

2. **Inventory Service**
   - `InventoryController.java` - Handles reduce/increase requests
   - `InventoryService.java` - Business logic for inventory management

## Recent Updates

### 2025-11-08: Enhanced Authorization for Compensation
- Updated `InventoryController` to explicitly allow `order-service` for `/increase` endpoint
- This ensures compensation scenarios work correctly when order service restores inventory
- Previously only `product-service` and `SELLER` role were allowed

## Summary

✅ **Order service CAN access inventory service endpoints**  
✅ **Direct service-to-service communication is configured**  
✅ **Proper authentication headers are in place**  
✅ **Both reduce and increase operations are authorized**  

The configuration is correct and working as designed. No API Gateway configuration changes are needed for internal service-to-service calls.
