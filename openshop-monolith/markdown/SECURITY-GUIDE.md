# OpenShop Security Guide

## Overview
This document describes the security implementation for the OpenShop monolith application, including role-based access control (RBAC), JWT authentication, and security best practices.

## Security Architecture

### 1. Authentication
- **Method**: JWT (JSON Web Token) based authentication
- **Token Format**: Bearer token in Authorization header
- **Token Validation**: Signature verification, expiration check, and malformed token detection
- **Password Hashing**: BCrypt with strength 12 for enhanced security

### 2. Authorization - Role-Based Access Control (RBAC)

#### Roles
The application supports three main roles:
- **CUSTOMER**: Regular users who browse products, manage cart, and place orders
- **SELLER**: Merchants who manage products and inventory
- **ADMIN**: System administrators with full access

#### Role Permissions

##### Public Endpoints (No Authentication Required)
- `POST /api/auth/login` - User login
- `POST /api/auth/register` - User registration
- `GET /api/products/**` - Browse products (read-only)
- `GET /api/inventory/**` - Check inventory levels (read-only)
- `/h2-console/**` - Database console (development only)
- `/swagger-ui/**` - API documentation
- `/graphql` - GraphQL endpoint

##### CUSTOMER Role Permissions
- **Cart Management**:
  - `POST /api/cart/add` - Add items to cart
  - `DELETE /api/cart/remove/{itemId}` - Remove items from cart
  - `DELETE /api/cart/clear` - Clear entire cart
  - `POST /api/cart/checkout` - Checkout cart
  
- **Order Management**:
  - `POST /api/orders/**` - Place new orders
  - `GET /api/orders/user/**` - View own orders
  - `GET /api/orders/{orderId}` - View specific order (own orders only)
  - `POST /api/orders/{orderId}/cancel` - Cancel own orders

- **Profile Management**:
  - `GET /api/users/me` - View own profile
  - `PUT /api/users/me` - Update own profile

- **Payments**:
  - `POST /api/payments/**` - Initiate and manage payments
  - `GET /api/payments/**` - Check payment status

##### SELLER Role Permissions
- **Product Management**:
  - `POST /api/products/**` - Add new products
  - `PUT /api/products/**` - Update own products
  - `DELETE /api/products/**` - Delete own products
  
- **Inventory Management**:
  - `POST /api/inventory/create` - Create inventory records
  - `POST /api/inventory/increase` - Increase stock levels
  
- **Order Management**:
  - `PUT /api/orders/**/status` - Update order status

- **Shipping Management**:
  - `PUT /api/shipping/**` - Update shipping status

- **Profile Management**:
  - `GET /api/users/me` - View own profile
  - `PUT /api/users/me` - Update own profile

##### ADMIN Role Permissions
- **All CUSTOMER and SELLER permissions**
- **User Management**:
  - `GET /api/users/{id}` - View any user
  - `DELETE /api/users/**` - Delete users
  - All other user management operations

- **System Operations**:
  - `POST /api/notifications/**` - Send notifications
  - Full access to order status updates
  - Full access to shipping management

### 3. Security Features Implemented

#### JWT Request Filter Enhancements
- **Token Validation**: Comprehensive validation including:
  - Signature verification
  - Expiration check
  - Malformed token detection
  - Empty token check
  
- **Error Handling**: Specific error responses for:
  - Expired tokens
  - Invalid signatures
  - Malformed tokens
  - Missing authentication

- **Logging**: Detailed security audit logging:
  - Authentication attempts
  - Authorization failures
  - Token validation errors
  - Role-based access attempts

#### Security Configuration Improvements
- **Method Security**: Enabled with `@EnableMethodSecurity` for fine-grained controller-level access control
- **CORS Configuration**: 
  - Restricted to specific trusted origins (localhost only by default)
  - Explicit allowed headers and methods
  - Credentials support enabled securely
  - 1-hour preflight cache

- **Session Management**: Stateless JWT-based sessions (no server-side session storage)
- **CSRF Protection**: Disabled (appropriate for stateless JWT authentication)

### 4. Security Best Practices

#### Password Security
- BCrypt hashing with strength 12
- No plain text password storage
- Password validation on registration

#### Token Security
- Short-lived tokens (configure expiration appropriately)
- Secure token generation with strong secrets
- Token validation on every request
- No token storage in cookies (Bearer token only)

#### API Security
- All endpoints authenticated by default
- Explicit public endpoint configuration
- Role-based access control at HTTP level
- Additional authorization checks in service layer

#### CORS Security
- Whitelist-based origin policy
- No wildcard origins with credentials
- Explicit header and method configuration
- Preflight request caching

### 5. Additional Security Measures in Services

Many services implement additional authorization checks:

#### ProductService
- Sellers can only modify their own products
- Public users can only view ACTIVE products
- Ownership verification on update/delete operations

#### InventoryService  
- Sellers can only modify inventory for their own products
- Stock reduction restricted to internal service calls
- Product ownership validation

#### OrderService
- Users can only view their own orders
- Order ownership validation on all operations
- Status update restrictions by role

### 6. Security Headers

The application should be deployed with these security headers (configure in reverse proxy/load balancer):
```
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
X-XSS-Protection: 1; mode=block
Strict-Transport-Security: max-age=31536000; includeSubDomains
Content-Security-Policy: default-src 'self'
```

### 7. Monitoring and Auditing

Security events are logged at appropriate levels:
- **INFO**: Successful authentication, role-based access
- **WARN**: Authorization failures, invalid tokens, unauthorized access attempts
- **ERROR**: Authentication errors, system security issues

Monitor these logs for:
- Repeated authentication failures
- Invalid token patterns
- Authorization bypass attempts
- Unusual access patterns

### 8. Deployment Considerations

#### Production Checklist
- [ ] Change JWT secret to a strong, random value
- [ ] Configure appropriate token expiration (e.g., 1 hour)
- [ ] Update CORS origins to production domains
- [ ] Disable H2 console
- [ ] Enable HTTPS only
- [ ] Configure security headers in reverse proxy
- [ ] Set up log monitoring and alerting
- [ ] Regular security audits
- [ ] Keep dependencies updated

#### Environment Variables
Configure these securely:
```
JWT_SECRET=<strong-random-secret>
JWT_EXPIRATION=3600000
ALLOWED_ORIGINS=https://yourdomain.com
```

### 9. Testing Security

Test the following scenarios:
- Unauthenticated access to protected endpoints
- Invalid/expired token handling
- Role-based access restrictions
- Cross-role access attempts
- Token tampering detection
- CSRF token requirements
- CORS policy enforcement

### 10. Known Limitations

- GraphQL endpoint security needs additional configuration
- Internal service-to-service calls use header-based authentication (X-Service-Name)
- H2 console should be disabled in production

## Contact

For security concerns or to report vulnerabilities, please contact the security team.
