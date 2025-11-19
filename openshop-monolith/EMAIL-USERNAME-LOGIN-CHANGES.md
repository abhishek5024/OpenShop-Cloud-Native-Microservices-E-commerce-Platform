# Email/Username Login Support - Implementation Summary (Updated)

## Overview
Updated the authentication system to support login using either username OR email address. Users can now provide either field separately in the login request, and the system will authenticate accordingly.

## Changes Made

### 1. LoginRequestDTO (`src/main/java/com/openshop/user/dto/LoginRequestDTO.java`)
- **Added Fields**: Separate `username` and `email` fields (both optional)
- **Required Field**: `password` (always required)
- **Purpose**: Accept either username or email for authentication, with clear separation between the two identifiers

**API Request Format:**

Login with username:
```json
{
  "username": "john_doe",
  "password": "password123"
}
```

Login with email:
```json
{
  "email": "john@example.com",
  "password": "password123"
}
```

**Note**: Only one identifier (username OR email) should be provided. If both are provided, username takes precedence.

### 2. UserRepository (`src/main/java/com/openshop/user/repository/UserRepository.java`)
- **Added Methods**:
  - `Optional<User> findByEmail(String email)` - Find user by email
  - `Optional<User> findByUsernameOrEmail(String username, String email)` - Find user by username OR email
- **Purpose**: Enable database queries to search for users by either username or email
- **Implementation**: Spring Data JPA automatically generates the implementation based on method naming convention

### 3. CustomUserDetailsService (`src/main/java/com/openshop/user/service/CustomUserDetailsService.java`)
- **Modified**: `loadUserByUsername(String usernameOrEmail)` method
- **Changes**: 
  - Parameter renamed to `usernameOrEmail` for clarity
  - Updated to use `findByUsernameOrEmail(usernameOrEmail, usernameOrEmail)` repository method
  - Now searches for user by username OR email in a single query
- **Purpose**: Load user details during authentication using either identifier

### 4. AuthController (`src/main/java/com/openshop/user/controller/AuthController.java`)
- **Modified**: `login()` endpoint with enhanced validation logic
- **Changes**:
  - Added logic to determine which identifier (username or email) is provided
  - Validates that at least one identifier is provided
  - Validates that password is provided
  - Uses the provided identifier for authentication
  - Enhanced logging to track which identifier type was used
- **Purpose**: Handle login requests with flexible input validation

## How It Works

1. **User submits login request** with either `username` or `email` field (and password)
2. **AuthController validates** the request:
   - Checks if username is provided → uses username
   - If not, checks if email is provided → uses email
   - If neither is provided → returns error
   - Validates password is provided
3. **AuthController** passes the identifier to Spring Security's AuthenticationManager
4. **CustomUserDetailsService** is invoked by Spring Security to load user details
5. **UserRepository** queries database using `findByUsernameOrEmail()` which checks both username and email columns
6. **Authentication proceeds** as normal if user is found and password matches
7. **JWT token is generated** and returned to the client

## Validation Rules

1. **At least one identifier required**: Either `username` or `email` must be provided (not both required, but at least one)
2. **Password always required**: Password field must be provided and non-empty
3. **Priority**: If both username and email are provided, username takes precedence
4. **Empty string validation**: Empty or whitespace-only strings are treated as null

## Database Schema
No database schema changes required. The existing `users` table already has:
- `username` column (unique, not null)
- `email` column (unique, not null)

Both columns are already indexed due to unique constraints, ensuring efficient lookups.

## API Response Examples

### Successful Login
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "expiresAt": 1234567890,
  "user": {
    "id": 1,
    "username": "john_doe",
    "email": "john@example.com",
    "role": "USER"
  }
}
```

### Error: No Identifier Provided
```json
"Either username or email must be provided"
```

### Error: No Password Provided
```json
"Password is required"
```

### Error: Invalid Credentials
```json
{
  "error": "Unauthorized",
  "message": "Bad credentials"
}
```

## Testing Recommendations

1. **Test login with username**:
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "testuser", "password": "password123"}'
```

2. **Test login with email**:
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "test@example.com", "password": "password123"}'
```

3. **Test with both username and email** (username should take precedence):
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "testuser", "email": "test@example.com", "password": "password123"}'
```

4. **Test with no identifier**:
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"password": "password123"}'
```

5. **Test with no password**:
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "testuser"}'
```

## Security Considerations

- ✅ No security vulnerabilities introduced
- ✅ Password validation remains unchanged
- ✅ JWT generation process unchanged
- ✅ Both username and email are unique in the database
- ✅ Failed login attempts are properly logged
- ✅ User enumeration protection maintained (same error for invalid username/email)
- ✅ Input validation prevents empty credentials
- ✅ Proper logging includes which identifier type was used

## Files Modified

1. `src/main/java/com/openshop/user/dto/LoginRequestDTO.java`
2. `src/main/java/com/openshop/user/repository/UserRepository.java`
3. `src/main/java/com/openshop/user/service/CustomUserDetailsService.java`
4. `src/main/java/com/openshop/user/controller/AuthController.java`

## Files NOT Modified (No Changes Required)

- `JwtRequestFilter.java` - Uses UserDetailsService which already updated
- `JwtUtil.java` - JWT generation logic unchanged
- `SecurityConfig.java` - Security configuration unchanged
- `User.java` model - Schema already supports both fields
- `UserService.java` - Interface unchanged (implementation in CustomUserDetailsService)

## Compilation Status
✅ **Successfully compiled** with `mvn clean compile -DskipTests`

## Advantages of This Approach

1. **Flexibility**: Users can choose to login with either username or email
2. **Clear API Contract**: Separate fields make it explicit which identifier is being used
3. **Backward Compatible**: Old clients using username field will continue to work
4. **Forward Compatible**: New clients can use email field
5. **Validation**: Clear error messages when neither identifier is provided
6. **Logging**: Enhanced logging shows which identifier type was used for debugging

## Next Steps

1. Update API documentation (Swagger/OpenAPI) to reflect the new field structure
2. Update client applications to support both login methods
3. Test the login functionality with both username and email
4. Update any integration tests to cover both login scenarios
5. Update the Bruno API test collection files if needed
6. Consider adding UI toggle to let users choose their preferred login method
