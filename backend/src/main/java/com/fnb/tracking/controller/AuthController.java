package com.fnb.tracking.controller;

import com.fnb.tracking.dto.LoginRequest;
import com.fnb.tracking.dto.Login2FARequest;
import com.fnb.tracking.dto.LoginResponse;
import com.fnb.tracking.service.AuthService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "http://localhost:3000")
public class AuthController {
    
    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);
    
    @Autowired
    private AuthService authService;
    
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        logger.info("=== LOGIN ENDPOINT CALLED ===");
        logger.info("Request - F-Number: {}", request.getUsername());
        try {
            LoginResponse response = authService.login(request);
            logger.info("Login endpoint returning success - authentication complete");
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            logger.error("Login endpoint error: {}", e.getMessage());
            // Return 401 for wrong credentials (not 403 - that's for suspended)
            String errorMessage = e.getMessage();
            if (errorMessage != null && (errorMessage.contains("Invalid credentials") || 
                errorMessage.contains("Authentication failed") || 
                errorMessage.contains("Authentication initiation failed"))) {
                logger.warn("Returning 401 - Invalid credentials");
                return ResponseEntity.status(401)
                    .body(Map.of("message", "Invalid credentials", "error", "INVALID_CREDENTIALS"));
            }
            // For other errors, return 400
            logger.warn("Returning 400 - Error: {}", errorMessage);
            return ResponseEntity.status(400)
                .body(Map.of("message", errorMessage != null ? errorMessage : "Login failed", "error", errorMessage != null ? errorMessage : "Login failed"));
        } catch (Exception e) {
            logger.error("Login endpoint unexpected error: {}", e.getMessage(), e);
            return ResponseEntity.status(500)
                .body(Map.of("message", "Internal server error", "error", "INTERNAL_ERROR"));
        }
    }
    
    /**
     * 2FA Verification Endpoint
     * 
     * Completes the authentication process after initial login.
     * The login endpoint returns a temporary token with authId.
     * This endpoint verifies the 2FA with LDAP and returns the final session token.
     */
    @PostMapping("/verify-2fa")
    public ResponseEntity<?> verify2FA(@Valid @RequestBody Login2FARequest request) {
        logger.info("=== VERIFY-2FA ENDPOINT CALLED ===");
        logger.info("Token present: {}", request.getToken() != null);
        logger.info("Token value (first 20 chars): {}", 
            request.getToken() != null && request.getToken().length() > 20 
                ? request.getToken().substring(0, 20) + "..." 
                : request.getToken());
        try {
            LoginResponse response = authService.verify2FA(request);
            logger.info("Verify-2FA endpoint returning success");
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            String errorMessage = e.getMessage();
            logger.error("Verify-2FA endpoint error: {}", errorMessage);
            logger.error("Verify-2FA endpoint error stack trace:", e);
            
            if (errorMessage != null && errorMessage.contains("ACCOUNT_SUSPENDED")) {
                // Only return 403 for account suspension
                logger.warn("Returning 403 - Account suspended");
                return ResponseEntity.status(403)
                    .body(Map.of("message", "Account suspended", "error", "ACCOUNT_SUSPENDED"));
            }
            // Return error message for other exceptions (including LDAP API errors)
            logger.warn("Returning 400 - Error: {}", errorMessage);
            return ResponseEntity.status(400)
                .body(Map.of("message", errorMessage != null ? errorMessage : "2FA verification failed", 
                    "error", errorMessage != null ? errorMessage : "2FA verification failed"));
        } catch (Exception e) {
            logger.error("Verify-2FA endpoint unexpected error: {}", e.getMessage(), e);
            return ResponseEntity.status(500)
                .body(Map.of("message", "Internal server error", "error", "INTERNAL_ERROR"));
        }
    }
    
}
