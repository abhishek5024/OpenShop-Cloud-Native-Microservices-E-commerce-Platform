# Role Migration: USER → CUSTOMER

## Summary
Successfully migrated all references from `USER` role to `CUSTOMER` role throughout the OpenShop application.

## Changes Made

### 1. Role Enum Definition
**File**: `userservice/src/main/java/com/openshop/userservice/model/Role.java`
```java
// Before:
public enum Role {
    ADMIN,
    USER,      // ❌ Old
    SELLER
}

// After:
public enum Role {
    ADMIN,
    CUSTOMER,  // ✅ New
    SELLER
}
```

### 2. Default Role Assignment
**File**: `userservice/src/main/java/com/openshop/userservice/service/UserServiceImpl.java`
```java
// Before:
if(user.getRole() == null) user.setRole(Role.USER);  // ❌ Old

// After:
if(user.getRole() == null) user.setRole(Role.CUSTOMER);  // ✅ New
```

### 3. API Gateway Role Checks (Previously Fixed)
**File**: `apigateway/src/main/java/com/openshop/apigateway/config/JwtRequestFilter.java`

All role checks already updated from "USER" to "CUSTOMER":
- ✅ Cart endpoints: `role.equals("CUSTOMER")`
- ✅ Order endpoints: `role.equals("CUSTOMER")`
- ✅ Payment endpoints: `role.equals("CUSTOMER")`
- ✅ Shipping endpoints: `role.equals("CUSTOMER")`
- ✅ Notification endpoints: `role.equals("CUSTOMER")`

## Verification

### Searches Performed:
1. ✅ `Role.USER` - 0 results (all updated)
2. ✅ `equals("USER")` - 0 results (all updated)
3. ✅ `.USER` in enums - 0 results (all updated)

## Impact

### Database Considerations
⚠️ **IMPORTANT**: Existing users in the database with role='USER' should be migrated to role='CUSTOMER'

**Recommended Migration SQL** (if using relational database):
```sql
-- For MySQL/PostgreSQL
UPDATE users SET role = 'CUSTOMER' WHERE role = 'USER';

-- Verify the update
SELECT role, COUNT(*) FROM users GROUP BY role;
```

### Authentication Tokens
⚠️ **IMPORTANT**: Existing JWT tokens containing role="USER" will need to be refreshed
- Users will need to log in again to get new tokens with role="CUSTOMER"
- Alternatively, run a token migration if tokens are stored

### API Clients
✅ No changes needed for API clients as they don't directly reference the role enum
- Role is returned as a string in API responses
- Role is sent as a string in JWT tokens

## Testing Checklist

- [ ] Test user registration - verify new users get CUSTOMER role
- [ ] Test existing users - verify they can still authenticate
- [ ] Test CUSTOMER role access to cart endpoints
- [ ] Test CUSTOMER role access to order endpoints  
- [ ] Test CUSTOMER role access to payment endpoints
- [ ] Test CUSTOMER role access to notification endpoints
- [ ] Test SELLER role still works for product/inventory operations
- [ ] Test ADMIN role still works for admin operations
- [ ] Verify JWT tokens contain "CUSTOMER" role for regular users
- [ ] Verify API Gateway accepts "CUSTOMER" role

## Files Modified

1. `userservice/src/main/java/com/openshop/userservice/model/Role.java`
2. `userservice/src/main/java/com/openshop/userservice/service/UserServiceImpl.java`

## Files Already Updated (Previous Security Fixes)

3. `apigateway/src/main/java/com/openshop/apigateway/config/JwtRequestFilter.java`

## Consistency Achieved

✅ Role naming is now consistent throughout the application:
- **ADMIN** - Administrative users
- **CUSTOMER** - Regular buyers/shoppers
- **SELLER** - Product sellers/vendors

This naming better reflects the business domain where regular users are customers purchasing products.

---

**Migration Date**: January 7, 2025
**Status**: ✅ Complete
**Breaking Change**: Yes (requires database migration for existing users)
