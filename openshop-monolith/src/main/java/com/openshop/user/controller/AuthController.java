package com.openshop.user.controller;

import com.openshop.user.dto.LoginRequestDTO;
import com.openshop.user.dto.LoginResponseDTO;
import com.openshop.user.jwt.JwtUtil;
import com.openshop.user.mapper.UserMapper;
import com.openshop.user.model.User;
import com.openshop.user.service.UserDetailsImpl;
import com.openshop.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final UserService userService;

    public AuthController(AuthenticationManager authenticationManager, JwtUtil jwtUtil,UserService userService) {
        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
    }

    /**
     * Authenticates the user and returns a JWT token along with user details if successful.
     *
     * @param loginRequestDTO Object containing the username and password.
     * @return ResponseEntity with status and JWT token if authentication is successful, or error message.
     */
    @PostMapping("/login")
    @Operation(summary = "Authenticate user and return JWT token", description = "Authenticates the user with provided credentials (username or email) and returns a JWT token with user details.")
    public ResponseEntity<Object> login(@RequestBody LoginRequestDTO loginRequestDTO) {
        // Determine which identifier to use (username or email)
        String identifier = null;
        String identifierType = null;
        
        if (loginRequestDTO.getUsername() != null && !loginRequestDTO.getUsername().trim().isEmpty()) {
            identifier = loginRequestDTO.getUsername();
            identifierType = "username";
        } else if (loginRequestDTO.getEmail() != null && !loginRequestDTO.getEmail().trim().isEmpty()) {
            identifier = loginRequestDTO.getEmail();
            identifierType = "email";
        }
        
        // Validate that at least one identifier is provided
        if (identifier == null) {
            logger.warn("Login attempt without username or email");
            return ResponseEntity.badRequest().body("Either username or email must be provided");
        }
        
        // Validate password is provided
        if (loginRequestDTO.getPassword() == null || loginRequestDTO.getPassword().trim().isEmpty()) {
            logger.warn("Login attempt without password");
            return ResponseEntity.badRequest().body("Password is required");
        }
        
        logger.info("Attempting to authenticate user with {}: {}", identifierType, identifier);

        // Authenticate the user
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        identifier,
                        loginRequestDTO.getPassword()
                )
        );

        // Generate JWT token

        String username = authentication.getName();
        User user = userService.findByUsername(username).orElseThrow(() -> {
            logger.error("User not found after authentication: {}", username);
            return new RuntimeException("User not found");
        });
        String token = jwtUtil.generateToken(username, String.valueOf(user.getRole()), user.getId());
        logger.info("Authentication successful for {} {}, userId: {}", identifierType, identifier, user.getId());



        // Fetch user details

        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        LoginResponseDTO response = new LoginResponseDTO(token,jwtUtil.getTokenExpirationTime(token),UserMapper.toDTO(userDetails.getUser()));

        return ResponseEntity.ok(response);
    }

    /**
     * Registers a new user.
     *
     * @param user The user object containing username and password.
     * @return ResponseEntity with status and message indicating the result of the registration.
     */
    @PostMapping("/register")
    public ResponseEntity<Object> register(@RequestBody User user) throws URISyntaxException {
        logger.info("Attempting to register user with username: {}", user.getUsername());

        // Check if username or password is null
        if (user.getUsername() == null || user.getPassword() == null || user.getEmail() == null) {
            logger.warn("Username, password, or email is missing.");
            return ResponseEntity.badRequest().body("Username, password, and email are required");
        }

        // Check if the username already exists
        if (userService.findByUsername(user.getUsername()).isPresent()) {
            logger.warn("Username already exists: {}", user.getUsername());
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Username already exists");
        }

        // Register the user
        User createdUser = userService.createUser(user);
        logger.info("User registered successfully: {}", user.getUsername());

        UriComponents uriComponents = UriComponentsBuilder
                .fromPath("/api/users" + "/{id}")
                .buildAndExpand(createdUser.getId());
        URI locationHeaderUri = new URI(Objects.requireNonNull(uriComponents.getPath()));
        return ResponseEntity.created(locationHeaderUri).body(UserMapper.toDTO(createdUser));
    }

}
