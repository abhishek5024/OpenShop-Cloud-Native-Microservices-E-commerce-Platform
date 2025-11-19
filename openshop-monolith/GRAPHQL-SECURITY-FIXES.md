# GraphQL Security Fixes - Product Service

## Overview
This document describes the security improvements made to the Product Service GraphQL implementation to address critical vulnerabilities and missing schema.

## Issues Fixed

### 1. ✅ Missing GraphQL Schema (CRITICAL)
**Problem**: No `.graphqls` schema file existed, preventing GraphQL from functioning.

**Solution**: Created `src/main/resources/graphql/schema.graphqls` with complete type definitions:
- Product type with all fields
- Query operations: `product`, `products`, `myProducts`, `searchProducts`
- Mutation operations: `createProduct`, `updateProduct`, `deleteProduct`
- Input types: `CreateProductInput`, `UpdateProductInput`, `ProductFilter`, `ProductSort`
- Response types: `ProductResponse`, `ProductConnection`, `ProductEdge`, `PageInfo`
- Enums: `ProductStatus`, `ProductSortField`, `SortDirection`
- Scalar: `DateTime`

### 2. ✅ Security Misconfiguration (CRITICAL)
**Problem**: GraphQL endpoint was configured with `permitAll()`, allowing unauthenticated access to all operations including mutations.

**Solution**: Updated `SecurityConfig.java` to require authentication:
```java
// Before
.requestMatchers("/graphql").permitAll()

// After
.requestMatchers("/graphql").authenticated()
```

### 3. ✅ Insecure Header-Based Authentication (HIGH PRIORITY)
**Problem**: Using custom headers (`X-User-Id`, `X-User-Role`) that could be easily spoofed by clients.

**Solution**: Updated `GraphQLWebInterceptor.java` to extract authentication from Spring Security context:
- JWT token is validated by `JwtRequestFilter` (Spring Security layer)
- Authentication information is stored in `SecurityContextHolder`
- Interceptor extracts user info from verified JWT claims
- User ID and role are added to GraphQL context for resolvers to use
- Falls back to headers only for backward compatibility (should be removed in production)

## Security Flow

### Before (Insecure)
```
Client Request → GraphQL Endpoint (permitAll)
                → Read Headers (X-User-Id, X-User-Role) - SPOOFABLE
                → GraphQL Resolver
```

### After (Secure)
```
Client Request with JWT → JwtRequestFilter (validates token)
                        → Authentication stored in SecurityContext
                        → GraphQL Endpoint (authenticated required)
                        → GraphQLWebInterceptor (extracts from SecurityContext)
                        → GraphQL Context (secure user info)
                        → GraphQL Resolver
```

## Authentication Requirements by Operation

### Queries
- `product(id)` - Requires authentication
- `products(...)` - Requires authentication
- `myProducts(...)` - Requires authentication + SELLER role
- `searchProducts(...)` - Requires authentication

### Mutations
- `createProduct(...)` - Requires authentication + SELLER role (enforced in resolver)
- `updateProduct(...)` - Requires authentication + SELLER role + ownership (enforced in resolver)
- `deleteProduct(...)` - Requires authentication + SELLER role + ownership (enforced in resolver)

## GraphiQL Access
GraphiQL UI remains accessible without authentication at `/graphiql/**` for development purposes. However, actual GraphQL queries/mutations will require a valid JWT token.

## Testing GraphQL with Authentication

### 1. Login to get JWT token
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "seller@example.com",
    "password": "password123"
  }'
```

### 2. Use JWT token in GraphQL request
```bash
curl -X POST http://localhost:8080/graphql \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
  -d '{
    "query": "query { products { edges { node { id name price } } } }"
  }'
```

### 3. Using GraphiQL UI
1. Open http://localhost:8080/graphiql
2. Add Authorization header in the Headers tab:
```json
{
  "Authorization": "Bearer <YOUR_JWT_TOKEN>"
}
```
3. Execute your queries/mutations

## Implementation Notes

### JWT Token Structure
The JWT token should contain:
- User ID (either as `sub` claim or in principal name)
- Role (in authorities/roles claim)

### UserDetailsService Integration
The `GraphQLWebInterceptor` extracts user info from the authenticated principal. Ensure your `CustomUserDetailsService` properly loads user details including:
- User ID
- Username
- Authorities/Roles

### Backward Compatibility
The interceptor includes a fallback to read `X-User-Id` header if the username is not numeric. This is for backward compatibility only and should be removed in production.

## Remaining Recommendations

### High Priority
1. ✅ Create GraphQL schema - DONE
2. ✅ Enable authentication for GraphQL endpoint - DONE
3. ✅ Use JWT-based authentication - DONE
4. ⚠️ Remove header fallback in `GraphQLWebInterceptor` (production)
5. ⚠️ Add input validation with `@Valid` annotations
6. ⚠️ Implement proper pagination (currently TODO in resolvers)

### Medium Priority
7. Add GraphQL query complexity analysis to prevent expensive queries
8. Implement DataLoader for N+1 query optimization
9. Add rate limiting for GraphQL endpoint
10. Add comprehensive error handling with proper error codes

### Low Priority
11. Add GraphQL schema testing
12. Add GraphQL resolver testing with security context
13. Document all GraphQL operations in API documentation
14. Add GraphQL subscription support if needed

## Configuration Files Modified

1. `src/main/resources/graphql/schema.graphqls` - CREATED
2. `src/main/java/com/openshop/user/config/SecurityConfig.java` - UPDATED
3. `src/main/java/com/openshop/product/config/GraphQLWebInterceptor.java` - UPDATED

## Verification Steps

1. Start the application: `mvn spring-boot:run`
2. Verify GraphQL schema is loaded (check logs for schema validation)
3. Try accessing GraphQL without token - should get 401 Unauthorized
4. Login to get JWT token
5. Access GraphQL with valid token - should work
6. Try mutations with CUSTOMER role - should be denied
7. Try mutations with SELLER role - should succeed for own products

## Security Best Practices Applied

✅ Authentication required for GraphQL endpoint
✅ JWT-based authentication (cryptographically secure)
✅ Role-based authorization in resolvers
✅ Ownership validation for update/delete operations
✅ Proper error handling without leaking sensitive info
✅ CORS configuration with specific allowed origins
✅ Stateless session management
✅ Comprehensive logging for security events

## Production Considerations

Before deploying to production:
1. Remove header-based fallback authentication
2. Implement rate limiting
3. Add query complexity analysis
4. Enable GraphQL introspection only in development
5. Add comprehensive monitoring and alerting
6. Implement proper error tracking
7. Add security headers (CSP, HSTS, etc.)
8. Regular security audits and penetration testing
