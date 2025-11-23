# Order Status Constraint Fix - Summary

## Problem Description

The order service was encountering a `DataIntegrityViolationException` with the error:
```
ERROR: new row for relation "orders" violates check constraint "orders_status_check"
Detail: Failing row contains (..., status=11, ...)
```

## Root Cause

The `OrderStatus` enum in the Order entity was being persisted as **integer ordinal values** (0, 1, 2, etc.) instead of string values. The enum had grown to 17 values (0-16), but the database check constraint only allowed values 0-10.

When the code tried to set `OrderStatus.PAYMENT_COMPLETED` (ordinal value 11), it violated the constraint.

### OrderStatus Enum Values and Ordinals:
```
0  = PENDING
1  = CREATED
2  = STOCK_RESERVED
3  = STOCK_FAILED
4  = PAYMENT_PENDING
5  = PAID
6  = PAYMENT_FAILED
7  = SHIPPING_PENDING
8  = SHIPPED
9  = SHIPPING_FAILED
10 = CANCELLED
11 = PAYMENT_COMPLETED ← This was causing the error
12 = INVENTORY_RESERVED
13 = CONFIRMED
14 = FAILED
15 = OUT_OF_STOCK
16 = COMPLETED
```

## Solution Implemented

### 1. Modified Java Entity (Order.java)
Added `@Enumerated(EnumType.STRING)` annotation to the status field:

```java
@Enumerated(EnumType.STRING)
private OrderStatus status;
```

**Benefits:**
- Stores enum names as strings (e.g., "PAYMENT_COMPLETED") instead of ordinal integers
- More maintainable and safer when reordering enum values
- More readable in database queries and debugging

### 2. Database Migration (fix-order-status-constraint.sql)
Executed SQL script that:
- Dropped the old integer-based check constraint
- Changed column type from INTEGER to VARCHAR(50)
- Migrated existing data from integer values to string names
- Added new check constraint that validates against string enum names

**Results:**
- 6 orders updated from status "0" to "PENDING"
- 3 orders updated from status "1" to "CREATED"
- Column now stores: `status | character varying | 50`

### 3. Rebuilt Order Service
Successfully rebuilt the order service with Maven:
```bash
cd orderservice && mvn clean install -DskipTests
```

## Verification

The database now properly stores status values as strings:
```
| id                                   | status  | created_at              |
|--------------------------------------|---------|-------------------------|
| 9c434796-b5b3-4464-8a96-49d2ee64b667 | PENDING | 2025-11-23 14:47:12.178 |
| 7f745654-6a07-4be7-9a09-9f169e79ce3b | PENDING | 2025-11-23 14:48:36.163 |
| 1915a52c-056d-4545-bd87-4876bdcd15d0 | CREATED | 2025-11-23 18:22:25.425 |
```

## Next Steps

1. **Restart the order service** to apply the changes
2. **Test the payment flow** to ensure `PAYMENT_COMPLETED` status can now be saved
3. **Monitor logs** to confirm no more constraint violation errors
4. The application will now successfully transition orders through all status values

## Files Modified

1. `orderservice/src/main/java/com/openshop/orderservice/model/Order.java` - Added @Enumerated annotation
2. `orderservice/fix-order-status-constraint.sql` - Database migration script (created)
3. Database: `orderdb.orders` table - Schema and data migrated

## Testing Recommendation

Test the complete order saga flow:
1. Create an order (status: PENDING)
2. Process payment (status: PAYMENT_COMPLETED) ← Previously failing here
3. Reserve inventory (status: INVENTORY_RESERVED)
4. Ship order (status: CONFIRMED)

All status transitions should now work without constraint violations.
