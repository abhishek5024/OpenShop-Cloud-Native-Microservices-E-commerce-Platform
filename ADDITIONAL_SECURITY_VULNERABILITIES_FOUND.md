# Additional Security Vulnerabilities Found - Deep Audit

## Critical Vulnerabilities Discovered

### 1. **API Gateway Role-Based Access Control Issues** ⚠️ CRITICAL

**File**: `apigateway/src/main/java/com/openshop/apigateway/config/JwtRequestFilter.java`

#### Issue 1.1: Cart/Orders accessible by wrong roles
**Problem**: The API Gateway allows users with "USER" role to access cart and orders, but the actual role in the system is "CUSTOMER", not "USER"
```java
if (path.startsWith("/api/cart/")) {
    return role.equals("USER") || role.equals("ADMIN");  // ❌ Wrong role name
}
if (path.startsWith("/api/orders/")) {
    return role.equals("USER") || role.equals("ADMIN");  // ❌ Wrong role name
}
```

**Impact**: This creates a role mismatch. The system uses "CUSTOMER" role but gateway checks for "USER" role, potentially blocking legitimate users.

#### Issue 1.2: Inventory endpoint has inconsistent role check
**Problem**: Gateway only allows SELLER or ADMIN for inventory, but doesn't account for internal service calls
```java
if (path.startsWith("/api/inventory/")) {
    return role.equals("SELLER") || role.equals("ADMIN");
}
```

**Impact**: Internal service-to-service calls (like order-service reducing inventory) would be blocked.

---

### 2. **User Service - Unauthorized Access to Other Users' Data** ⚠️ CRITICAL

**File**: `userservice/src/main/java/com/openshop/userservice/controller/UserController.java`

#### Issue 2.1: Any user can view any other user's details
**Problem**: The `GET /api/users/{id}` endpoint has no authorization check
```java
@GetMapping("/{id}")
public ResponseEntity<UserDTO> getUser(@PathVariable Long id) {
    User user = userService.getUserById(id);
    return ResponseEntity.ok(UserMapper.toDTO(user));
}
```

**Impact**: 
- Any authenticated user can view any other user's personal information
- Privacy violation - users can enumerate all users in the system
- Information disclosure vulnerability

#### Issue 2.2: Any user can delete any other user
**Problem**: The `DELETE /api/users/{id}` endpoint has no authorization check
```java
@DeleteMapping("/{id}")
public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
    userService.deleteUser(id);
    return ResponseEntity.noContent().build();
}
```

**Impact**:
- Any authenticated user can delete any other user account
- Account takeover potential
- Data loss risk

---

### 3. **Missing HTTP Method-Level Authorization in API Gateway** ⚠️ HIGH

**Problem**: The API Gateway's `isAuthorized()` method only checks paths but not HTTP methods.

**Example**: For products endpoint:
```java
if (path.startsWith("/api/products/")) {
    return true; // Fine-grained control should be in the service itself
}
```

**Impact**:
- Anyone can attempt POST/PUT/DELETE on products (though service layer has checks)
- Relies solely on service-layer security
- No defense at gateway level

---

### 4. **Payment Service Endpoints Not Examined** ⚠️ MEDIUM

**Status**: Payment service endpoints have not been audited for authorization issues.

**Potential Risks**:
- Users might be able to view/manipulate other users' payment transactions
- Payment status might be modifiable by unauthorized users
- Refund operations might lack proper authorization

---

### 5. **Shipping Service Endpoints Not Examined** ⚠️ MEDIUM

**Status**: Shipping service endpoints have not been audited for authorization issues.

**Potential Risks**:
- Users might be able to view/modify other users' shipping information
- Shipping address validation might be insufficient

---

### 6. **Notification Service Authorization** ⚠️ MEDIUM

**File**: `apigateway/src/main/java/com/openshop/apigateway/config/JwtRequestFilter.java`

**Problem**: Only ADMIN can access notifications
```java
if (path.startsWith("/api/notifications/")) {
    return role.equals("ADMIN");
}
```

**Impact**: Users cannot view their own notifications. This seems like a business logic issue.

---

## Summary of Critical Issues

### Immediate Action Required:

1. **Fix User Service Authorization** (CRITICAL)
   - Add role-based checks to GET /api/users/{id}
   - Add role-based checks to DELETE /api/users/{id}
   - Only ADMIN or the user themselves should access their data

2. **Fix API Gateway Role Names** (CRITICAL)
   - Change "USER" to "CUSTOMER" in cart and order checks
   - Add mechanism for internal service authentication

3. **Audit Payment Service** (HIGH)
   - Review all payment endpoints for authorization
   - Ensure users can only access their own payment data

4. **Audit Shipping Service** (HIGH)
   - Review all shipping endpoints for authorization
   - Ensure users can only access their own shipping data

5. **Review Notification Service** (MEDIUM)
   - Allow users to view their own notifications
   - Maintain ADMIN-only access for system-wide notifications

---

## Recommended Fixes

### Priority 1: User Service
```java
@GetMapping("/{id}")
public ResponseEntity<UserDTO> getUser(
    @PathVariable Long id,
    @RequestHeader(value = "X-User-Id", required = false) Long requestingUserId,
    @RequestHeader(value = "X-User-Role", required = false) String role) {
    
    // Only ADMIN or the user themselves can view user details
    if (!"ADMIN".equalsIgnoreCase(role) && !id.equals(requestingUserId)) {
        throw new UnauthorizedException("You can only view your own profile");
    }
    
    User user = userService.getUserById(id);
    return ResponseEntity.ok(UserMapper.toDTO(user));
}

@DeleteMapping("/{id}")
public ResponseEntity<Void> deleteUser(
    @PathVariable Long id,
    @RequestHeader(value = "X-User-Role", required = false) String role) {
    
    // Only ADMIN can delete users
    if (!"ADMIN".equalsIgnoreCase(role)) {
        throw new UnauthorizedException("Only administrators can delete users");
    }
    
    userService.deleteUser(id);
    return ResponseEntity.noContent().build();
}
```

### Priority 2: API Gateway Role Names
```java
if (path.startsWith("/api/cart/")) {
    return role.equals("CUSTOMER") || role.equals("ADMIN");  // ✅ Fixed
}
if (path.startsWith("/api/orders/")) {
    return role.equals("CUSTOMER") || role.equals("ADMIN");  // ✅ Fixed
}
```

### Priority 3: Internal Service Authentication
Add X-Service-Name header validation in gateway for internal service calls.

---

## Risk Assessment

| Vulnerability | Severity | Impact | Likelihood |
|--------------|----------|---------|------------|
| User data access by any user | **CRITICAL** | High | High |
| User deletion by any user | **CRITICAL** | High | Medium |
| Role name mismatch | **HIGH** | Medium | High |
| Missing payment authorization | **HIGH** | High | Medium |
| Missing shipping authorization | **MEDIUM** | Medium | Low |

---

## Next Steps

1. Implement User Service authorization fixes immediately
2. Fix API Gateway role name mismatches
3. Audit Payment and Shipping services
4. Add integration tests for authorization scenarios
5. Conduct penetration testing on all endpoints
