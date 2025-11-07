package com.openshop.userservice.controller;


import com.openshop.userservice.dto.UserDTO;

import com.openshop.userservice.exception.UnauthorizedException;
import com.openshop.userservice.exception.UserNotFoundException;
import com.openshop.userservice.mapper.UserMapper;
import com.openshop.userservice.model.User;
import com.openshop.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

/**
 * Controller for managing User-related administrative operations.
 * Only accessible to users with ADMIN role.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Slf4j
public class UserController {

    private final UserService userService;



    /**
     * Get user by ID - Only ADMIN or the user themselves can view user details
     *
     * @param id ID of the user
     * @return The UserDTO of the found user
     */
    @GetMapping("/{id}")
    @Operation(summary = "Get user details by ID (Admin or self only)")
    public ResponseEntity<UserDTO> getUser(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long requestingUserId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        
        log.info("User {} with role {} requesting user details for ID: {}", requestingUserId, role, id);
        
        // Only ADMIN or the user themselves can view user details
        if (!"ADMIN".equalsIgnoreCase(role)) {
            if (requestingUserId == null || !id.equals(requestingUserId)) {
                throw new UnauthorizedException("You can only view your own profile. Use /api/users/me to view your profile.");
            }
        }

        User user = userService.getUserById(id);
        if (user == null) {
            throw new UserNotFoundException("User with ID " + id + " not found");
        }

        return ResponseEntity.ok(UserMapper.toDTO(user));
    }



    /**
     * Delete a user by ID - Only ADMIN can delete users
     *
     * @param id ID of the user to delete
     */
    @DeleteMapping("/{id}")
    @Operation(summary = "Delete user by ID (Admin only)")
    public ResponseEntity<Void> deleteUser(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        
        log.warn("User with role {} attempting to delete user with ID: {}", role, id);
        
        // Only ADMIN can delete users
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new UnauthorizedException("Only administrators can delete users");
        }

        User user = userService.getUserById(id);
        if (user == null) {
            throw new UserNotFoundException("Cannot delete. User with ID " + id + " not found");
        }

        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }



    /**
     * API to fetch the currently logged-in user's profile details.
     *
     * @param authentication Spring Security Authentication object (auto-injected).
     * @return User details if found, otherwise HTTP 404.
     */
    @Operation(summary = "Get My User Details", description = "Fetches the profile details of the currently logged-in user.")
    @GetMapping("/me")
    public ResponseEntity<UserDTO> getMyDetails(Authentication authentication) {
        String username = authentication.getName();
        log.info("Fetching profile for logged-in user: {}", username);

        return userService.findByUsername(username)
                .map(user -> ResponseEntity.ok(UserMapper.toDTO(user)))
                .orElseThrow(() -> new UserNotFoundException("User with username '" + username + "' not found"));
    }


    /**
     * Update an existing user
     *
     * @param user User object with updated data
     * @return Updated UserDTO
     */
    @PutMapping("/me")
    @Operation(summary = "Update user information ")
    public ResponseEntity<UserDTO> updateUser(Authentication authentication,@RequestBody User user) {
        String username = authentication.getName(); // Get the username of the logged-in user
        log.info("Fetching profile for logged-in user: {}", username);

        Optional<User> existingUser = userService.findByUsername(username);
        if (existingUser.isEmpty()) {
            throw new UserNotFoundException("Cannot update. User not found");
        }
        else{
            User updatedUser = userService.updateUser(existingUser.get().getId(),user);
            return ResponseEntity.ok(UserMapper.toDTO(updatedUser));
        }


    }
}
