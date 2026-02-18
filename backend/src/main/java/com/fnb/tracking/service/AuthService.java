package com.fnb.tracking.service;

import com.fnb.tracking.config.LdapProxyConfig;
import com.fnb.tracking.dto.LoginRequest;
import com.fnb.tracking.dto.LoginResponse;
import com.fnb.tracking.dto.Login2FARequest;
import com.fnb.tracking.dto.api.LdapClientSearchAndAuthenticateRequest;
import com.fnb.tracking.dto.api.LdapSearchResponse;
import com.fnb.tracking.dto.ldap.LdapAuthDataObject;
import com.fnb.tracking.dto.ldap.LdapUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fnb.tracking.integration.LdapProxyClientService;
import com.fnb.tracking.model.User;
import com.fnb.tracking.model.EmailNotification;
import com.fnb.tracking.repository.UserRepository;
import com.fnb.tracking.repository.EmailNotificationRepository;
import com.fnb.tracking.security.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
public class AuthService {
    
    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
    
    private static final int LOGIN_EXPIRY_MINUTES = 300; // 5 hours
    private static final int MFA_EXPIRY_MINUTES = 5;
    private static final String SUCCESS_STATUS = "000";
    private static final Set<String> FAILED_AUTH_STATUSES = Set.of("Consumed", "Failed", "Expired", "001");
    private static final Set<String> PENDING_AUTH_STATUSES = Set.of("Pending", "002");
    
    @Autowired
    private LdapProxyClientService ldapProxyClientService;
    
    @Autowired
    private LdapProxyConfig ldapProxyConfig;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private EmailNotificationRepository emailNotificationRepository;
    
    @Autowired
    private LogService logService;
    
    @Autowired
    private ObjectMapper objectMapper;
    
    @Value("${spring.application.name}")
    private String appName;
    
    public LoginResponse login(LoginRequest request) {
        logger.info("=== LOGIN ATTEMPT START (NO 2FA) ===");
        logger.info("F-Number: {}", request.getUsername());
        logger.info("App Name: {}", appName);
        
        try {
            // Get allowed groups from config
            List<String> groupDn = ldapProxyConfig.getAllowedGroups();
            logger.info("Allowed Groups: {}", groupDn);
            
            logger.info("Calling LDAP searchAndAuthenticate API...");
            // Call LDAP proxy - this validates credentials only
            String authId = ldapProxyClientService
                    .searchAndAuthenticate(
                            new LdapClientSearchAndAuthenticateRequest(
                                    request.getUsername(),
                                    request.getPassword(),
                                    appName,
                                    groupDn
                            ),
                            null
                    )
                    .block();
            
            logger.info("LDAP searchAndAuthenticate response - authId: {}", authId);
            
            if (authId == null || authId.isEmpty()) {
                logger.error("Authentication failed - invalid credentials");
                throw new RuntimeException("Invalid credentials");
            }
            
            // Authentication successful - use username as F-Number
            // Since searchAndAuthenticate only validates credentials, we use the username
            String fNumber = request.getUsername().toLowerCase();
            logger.info("Authentication successful - F-Number: {}", fNumber);
            
            // Call LDAP search API to get user details
            String displayName = null;
            String commonName = null;
            String email = null;
            String location = null;
            String businessCategory = null;
            String manager = null;
            
            try {
                logger.info("=== CALLING LDAP SEARCH API ===");
                logger.info("F-Number: {}", fNumber);
                LdapSearchResponse searchResponse = ldapProxyClientService.searchUser(fNumber, null)
                        .timeout(Duration.ofSeconds(10))
                        .block();
                
                logger.info("=== LDAP SEARCH API RESPONSE RECEIVED ===");
                logger.info("Response is null: {}", searchResponse == null);
                
                if (searchResponse != null) {
                    logger.info("Response Status Code: {}", searchResponse.getStatusCode());
                    logger.info("Response Status Message: {}", searchResponse.getStatusMessage());
                    logger.info("Metadata is null: {}", searchResponse.getMetadata() == null);
                    // Log the full response for debugging
                    try {
                        logger.info("Full Response Object: {}", objectMapper.writeValueAsString(searchResponse));
                    } catch (Exception e) {
                        logger.warn("Could not serialize response: {}", e.getMessage());
                    }
                }
                
                // LDAP APIs return "000" for success, not "200"
                if (searchResponse != null && "000".equals(searchResponse.getStatusCode()) 
                        && searchResponse.getMetadata() != null) {
                    LdapSearchResponse.Metadata metadata = searchResponse.getMetadata();
                    displayName = metadata.getDisplayName();
                    commonName = metadata.getCommonName();
                    // Use mail field if available, otherwise use userPrincipalName
                    email = metadata.getMail() != null ? metadata.getMail() : metadata.getUserPrincipalName();
                    location = metadata.getLocation();
                    businessCategory = metadata.getBusinessCategory();
                    manager = metadata.getManager();
                    
                    logger.info("=== LDAP SEARCH SUCCESS ===");
                    logger.info("DisplayName: {}", displayName);
                    logger.info("CommonName: {}", commonName);
                    logger.info("Email: {}", email);
                    logger.info("Location: {}", location);
                    logger.info("BusinessCategory: {}", businessCategory);
                    logger.info("Manager: {}", manager);
                } else {
                    if (searchResponse == null) {
                        logger.warn("LDAP search returned null response");
                    } else if (!"000".equals(searchResponse.getStatusCode())) {
                        logger.warn("LDAP search returned non-success status: {} (expected 000)", searchResponse.getStatusCode());
                    } else {
                        logger.warn("LDAP search returned null metadata despite success status");
                    }
                }
            } catch (Exception e) {
                logger.error("=== LDAP SEARCH API FAILED ===");
                logger.error("Exception type: {}", e.getClass().getName());
                logger.error("Exception message: {}", e.getMessage());
                logger.error("Exception stack trace:", e);
                // Continue with login even if search fails
            }
            
            // Generate temporary token with authId for 2FA verification
            // This token will be used in verify2FA endpoint to complete authentication
            Map<String, Object> tempClaims = new HashMap<>();
            tempClaims.put("authId", authId);
            tempClaims.put("fNumber", fNumber);
            if (displayName != null) tempClaims.put("displayName", displayName);
            if (commonName != null) tempClaims.put("commonName", commonName);
            if (email != null) tempClaims.put("email", email);
            if (location != null) tempClaims.put("location", location);
            if (businessCategory != null) tempClaims.put("department", businessCategory);
            if (manager != null) tempClaims.put("manager", manager);
            
            // Generate temporary token valid for 2FA verification (5 minutes)
            String tempToken = jwtUtil.generateToken(tempClaims, fNumber.toUpperCase(), MFA_EXPIRY_MINUTES);
            logger.info("Generated temporary token for 2FA verification (expires in {} minutes)", MFA_EXPIRY_MINUTES);
            
            // Return response indicating 2FA is required
            LoginResponse response = new LoginResponse();
            response.setToken(tempToken);
            response.setFNumber(fNumber);
            response.setRole("PENDING_2FA"); // Indicates 2FA verification is required
            response.setDisplayName(displayName);
            response.setCommonName(commonName);
            response.setEmail(email);
            response.setLocation(location);
            response.setDepartment(businessCategory);
            response.setManager(manager);
            
            logger.info("=== LOGIN SUCCESS - 2FA VERIFICATION REQUIRED ===");
            logger.info("User needs to verify 2FA: F-Number={}, DisplayName={}, Email={}", 
                fNumber, displayName, email);
            return response;
        } catch (RuntimeException e) {
            logger.error("=== LOGIN ATTEMPT FAILED ===");
            logger.error("Error during login: {}", e.getMessage(), e);
            throw e;
        } catch (Exception e) {
            logger.error("=== LOGIN ATTEMPT FAILED (Unexpected Error) ===");
            logger.error("Unexpected error during login: {}", e.getMessage(), e);
            throw new RuntimeException("Login failed: " + e.getMessage(), e);
        }
    }
    
    public LoginResponse verify2FA(Login2FARequest request) {
        logger.info("=== 2FA VERIFICATION START ===");
        logger.info("Token received: {}", request.getToken() != null ? "Present" : "NULL");
        
        if (request.getToken() == null || request.getToken().isBlank()) {
            logger.error("Token is null or blank");
            throw new RuntimeException("Token is required for 2FA verification");
        }
        
        try {
            // Validate token first
            logger.info("Validating token...");
            boolean isValid = jwtUtil.isTokenValid(request.getToken());
            logger.info("Token validation result: {}", isValid);
            
            if (!isValid) {
                logger.error("Token is invalid or expired");
                throw new RuntimeException("Invalid or expired token. Please try logging in again.");
            }
            
            // Extract authId from token
            logger.info("Extracting claims from token...");
            var claims = jwtUtil.extractAllClaims(request.getToken());
            logger.info("Claims extracted successfully. Claims keys: {}", claims.keySet());
            
            String authId = claims.get("authId", String.class);
            String tokenFNumber = claims.getSubject();
            
            logger.info("Extracted from token - authId: {}, F-Number: {}", authId, tokenFNumber);
            
            if (authId == null || authId.isEmpty()) {
                logger.error("Auth Id missing from token. Available claims: {}", claims.keySet());
                throw new RuntimeException("Auth Id missing from token. Please try logging in again.");
            }
            
            logger.info("Calling LDAP verify2fa API with authId: {}", authId);
            
            // Call LDAP proxy to verify 2FA
            LdapAuthDataObject authData;
            try {
                logger.info("Making blocking call to LDAP verify2fa API...");
                authData = ldapProxyClientService.verify2fa(authId, null).block();
                logger.info("LDAP verify2fa response received - authData: {}", authData != null ? "Present" : "NULL");
            } catch (RuntimeException e) {
                logger.error("LDAP verify2fa API error - Exception type: {}, Message: {}", 
                    e.getClass().getName(), e.getMessage());
                logger.error("LDAP verify2fa API error stack trace:", e);
                // Re-throw the exception - let the controller handle it
                throw e;
            } catch (Exception e) {
                logger.error("LDAP verify2fa API unexpected error - Exception type: {}, Message: {}", 
                    e.getClass().getName(), e.getMessage());
                logger.error("LDAP verify2fa API unexpected error stack trace:", e);
                throw new RuntimeException("LDAP API call failed: " + e.getMessage(), e);
            }
            
            if (authData == null) {
                logger.error("Authentication verification failed - authData is null");
                throw new RuntimeException("Authentication verification failed - no response from LDAP");
            }
            
            String status = authData.getStatus();
            logger.info("=== LDAP 2FA RESPONSE ANALYSIS ===");
            logger.info("LDAP 2FA Status Code: '{}'", status);
            logger.info("LDAP 2FA Status Message: '{}'", authData.getStatusMessage());
            logger.info("LDAP 2FA Payload present: {}", authData.getPayload() != null);
            if (authData.getPayload() != null) {
                logger.info("LDAP 2FA Payload F-Number: {}", authData.getPayload().getSAMAccountName());
            }
            
            // Check if status is null or empty
            if (status == null || status.isEmpty()) {
                logger.error("LDAP 2FA Status is null or empty - cannot process");
                throw new RuntimeException("2FA verification failed - no status received from LDAP");
            }
            
            // Normalize status for comparison (trim whitespace, handle case)
            String normalizedStatus = status.trim();
            logger.info("Normalized Status: '{}'", normalizedStatus);
            
            // Handle failed states - but check if it's a "consumed" error that might be early expiration
            if (FAILED_AUTH_STATUSES.contains(normalizedStatus)) {
                logger.warn("2FA verification failed - Status: '{}', Message: {}, Payload: {}", 
                    normalizedStatus, authData.getStatusMessage(), authData.getPayload() != null ? "Present" : "NULL");
                
                // Check if the failure is due to ALREADY_CONSUMED or expired
                String statusMessage = authData.getStatusMessage();
                boolean isAlreadyConsumed = (statusMessage != null && statusMessage.contains("ALREADY_CONSUMED")) ||
                                           (authData.getPayload() == null && "001".equals(normalizedStatus));
                
                // Check token age - if token was just created (within first 30 seconds), treat consumed as "pending"
                // This handles cases where LDAP authId expires quickly but user hasn't approved yet
                long tokenAgeSeconds = 0;
                try {
                    var tokenClaims = jwtUtil.extractAllClaims(request.getToken());
                    Date issuedAt = tokenClaims.getIssuedAt();
                    if (issuedAt != null) {
                        tokenAgeSeconds = (System.currentTimeMillis() - issuedAt.getTime()) / 1000;
                        logger.info("Token age: {} seconds", tokenAgeSeconds);
                    }
                } catch (Exception e) {
                    logger.warn("Could not determine token age: {}", e.getMessage());
                }
                
                // If consumed/expired error occurs very early (within 30 seconds), treat as pending
                // This allows polling to continue - user might approve later
                if (isAlreadyConsumed && tokenAgeSeconds < 30 && authData.getPayload() == null) {
                    logger.info("Consumed/expired error detected early ({}s) with no payload - treating as pending to allow polling", tokenAgeSeconds);
                    LoginResponse response = new LoginResponse();
                    response.setToken(request.getToken());
                    response.setFNumber(tokenFNumber);
                    response.setRole("PENDING_2FA");
                    return response;
                }
                
                // Otherwise, it's a real failure
                String errorMessage;
                if (isAlreadyConsumed) {
                    // Provide a more helpful message for ALREADY_CONSUMED errors
                    errorMessage = "2FA verification failed. The authentication request has already been consumed or expired. " +
                        "If 2FA is disabled on your account, please try logging in again with fresh credentials.";
                    logger.warn("ALREADY_CONSUMED detected - providing helpful error message");
                } else if (statusMessage != null && !statusMessage.isEmpty()) {
                    // Use the status message from LDAP
                    errorMessage = statusMessage;
                } else {
                    // Default error message
                    errorMessage = "2FA verification failed. Please try logging in again.";
                }
                
                throw new RuntimeException(errorMessage);
            }
            
            // Handle pending states - do not authenticate, return pending response
            if (PENDING_AUTH_STATUSES.contains(normalizedStatus)) {
                logger.info("2FA verification still pending - Status: '{}'", normalizedStatus);
                LoginResponse response = new LoginResponse();
                response.setToken(request.getToken());
                response.setFNumber(tokenFNumber);
                response.setRole("PENDING_2FA");
                return response;
            }
            
            // Check for success status "000"
            if (SUCCESS_STATUS.equals(normalizedStatus)) {
                logger.info("2FA verification successful - Status: '{}'", normalizedStatus);
                // Continue to authentication processing below
            } else {
                // Unknown status code - log it extensively for debugging
                logger.error("=== UNKNOWN 2FA STATUS CODE DETECTED ===");
                logger.error("Status Code: '{}' (length: {})", normalizedStatus, normalizedStatus.length());
                logger.error("Status Message: '{}'", authData.getStatusMessage());
                logger.error("This status is not in SUCCESS ('{}'), PENDING ({}) or FAILED ({})", 
                    SUCCESS_STATUS, PENDING_AUTH_STATUSES, FAILED_AUTH_STATUSES);
                logger.error("If 2FA is disabled, the API might return a different status code.");
                logger.error("Please check the LDAP API documentation for status code meanings.");
                
                // If we have a payload despite unknown status, it might still be a success
                // This could happen if 2FA is disabled and API returns success differently
                if (authData.getPayload() != null && authData.getPayload().getSAMAccountName() != null) {
                    logger.warn("Payload is present with F-Number - treating as potential success despite unknown status");
                    logger.warn("Proceeding with authentication - if this fails, check LDAP API status code documentation");
                    // Continue to authentication processing - treat as success
                } else {
                    // No payload, definitely not a success
                    String errorMsg = String.format(
                        "2FA verification returned unknown status code: '%s'. Status message: '%s'. " +
                        "If 2FA is disabled, please check LDAP API documentation for the expected status code.",
                        normalizedStatus,
                        authData.getStatusMessage() != null ? authData.getStatusMessage() : "No message"
                    );
                    throw new RuntimeException(errorMsg);
                }
            }
            
            logger.info("2FA verification successful! Processing user authentication...");
            
            // Verify that we have user payload - required for authentication
            LdapUserDetails ldapUser = authData.getPayload();
            if (ldapUser == null) {
                logger.error("User details not found in authentication response");
                throw new RuntimeException("User details not found in authentication response");
            }
            
            String fNumber = ldapUser.getSAMAccountName();
            logger.info("LDAP User F-Number: {}", fNumber);
            
            if (fNumber == null || fNumber.isEmpty()) {
                logger.error("F-Number not found in LDAP user details");
                throw new RuntimeException("F-Number not found in LDAP user details");
            }
            
            // Normalize F-number to lowercase for consistent database lookup
            fNumber = fNumber.toLowerCase();
            logger.info("Normalized F-Number: {}", fNumber);
            
            // Extract and log LDAP user metadata
            String displayName = ldapUser.getDisplayName();
            String commonName = ldapUser.getCommonName();
            String email = ldapUser.getMail() != null ? ldapUser.getMail() : ldapUser.getUserPrincipalName();
            String location = ldapUser.getLocation();
            String businessCategory = ldapUser.getBusinessCategory();
            String manager = ldapUser.getManager();
            
            logger.info("=== LDAP USER METADATA ===");
            logger.info("Display Name: {}", displayName != null ? displayName : "N/A");
            logger.info("Common Name: {}", commonName != null ? commonName : "N/A");
            logger.info("Email: {}", email != null ? email : "N/A");
            logger.info("Location: {}", location != null ? location : "N/A");
            logger.info("Business Category: {}", businessCategory != null ? businessCategory : "N/A");
            logger.info("Manager: {}", manager != null ? manager : "N/A");
            logger.info("User Principal Name: {}", ldapUser.getUserPrincipalName() != null ? ldapUser.getUserPrincipalName() : "N/A");
            logger.info("==========================");
            
            // Check users table to get role
            String role = resolveRoleFromDatabase(fNumber, email);
            logger.info("User role from database: {}", role);
            
            // Generate final session JWT - ONLY after successful 2FA verification
            Map<String, Object> sessionClaims = new HashMap<>();
            sessionClaims.put("userLdapDetails", ldapUser);
            sessionClaims.put("fNumber", fNumber);
            sessionClaims.put("role", role);
            // Add user metadata to claims for easy access
            if (displayName != null) sessionClaims.put("displayName", displayName);
            if (commonName != null) sessionClaims.put("commonName", commonName);
            if (email != null) sessionClaims.put("email", email);
            if (location != null) sessionClaims.put("location", location);
            if (businessCategory != null) sessionClaims.put("department", businessCategory);
            if (manager != null) sessionClaims.put("manager", manager);
            
            String finalToken = jwtUtil.generateToken(sessionClaims, fNumber.toUpperCase(), LOGIN_EXPIRY_MINUTES);
            logger.info("Generated final session JWT token (expires in {} minutes)", LOGIN_EXPIRY_MINUTES);
            
            // Create final login response with LDAP metadata
            LoginResponse response = new LoginResponse();
            response.setToken(finalToken);
            response.setFNumber(fNumber);
            response.setRole(role);
            response.setDisplayName(displayName);
            response.setCommonName(commonName);
            response.setEmail(email);
            response.setLocation(location);
            response.setDepartment(businessCategory);
            response.setManager(manager);
            
            // Log successful login
            try {
                Optional<User> userOpt = userRepository.findByFNumber(fNumber);
                if (userOpt.isPresent()) {
                    User user = userOpt.get();
                    logService.logAction(
                        user.getId(),
                        "LOGIN",
                        "USER",
                        user.getId(),
                        String.format("User %s (%s) logged in successfully", displayName != null ? displayName : fNumber, fNumber),
                        null // IP address can be added if available from request
                    );
                    logger.info("Login action logged for user ID: {}", user.getId());
                } else {
                    logger.warn("User not found in database for F-Number: {}, cannot log login action", fNumber);
                }
            } catch (Exception e) {
                logger.error("Failed to log login action: {}", e.getMessage(), e);
                // Don't fail authentication if logging fails
            }
            
            logger.info("=== 2FA VERIFICATION SUCCESS - USER AUTHENTICATED ===");
            logger.info("User authenticated: F-Number={}, Role={}, DisplayName={}, Email={}", 
                fNumber, role, displayName, email);
            return response;
        } catch (Exception e) {
            logger.error("=== 2FA VERIFICATION FAILED ===");
            logger.error("Error during 2FA verification: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    private String resolveRoleFromDatabase(String fNumber, String email) {
        logger.info("Resolving role from database for F-Number: {}, Email: {}", fNumber, email);
        
        // Default role if user not found in database
        String defaultRole = "NORMAL_USER";
        
        if (fNumber == null || fNumber.isEmpty()) {
            logger.warn("F-Number is null or empty, returning default role: {}", defaultRole);
            return defaultRole;
        }
        
        // Check if user exists in database
        Optional<User> userOpt = userRepository.findByFNumber(fNumber);
        
        String role = defaultRole;
        
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            logger.info("User found in database - ID: {}, Role: {}, IsActive: {}", 
                user.getId(), user.getRole(), user.getIsActive());
            
            // Check if account is active
            if (user.getIsActive() == null || !user.getIsActive()) {
                logger.error("ACCOUNT_SUSPENDED - User {} is not active", fNumber);
                throw new RuntimeException("ACCOUNT_SUSPENDED");
            }
            
            // Get role from database
            role = user.getRole().name();
            logger.info("User is active, role from database: {}", role);
        }
        
        // Check if user has pending email approvals (makes them a REVIEWER)
        if (email != null && !email.isEmpty()) {
            try {
                long pendingCount = emailNotificationRepository.countByRecipientEmailAndEmailStatus(
                    email, EmailNotification.EmailStatus.SENT
                );
                
                if (pendingCount > 0) {
                    logger.info("User {} has {} pending email approvals, assigning REVIEWER role", email, pendingCount);
                    // If user is ADMIN, keep ADMIN, otherwise assign REVIEWER
                    if (!"ADMIN".equals(role)) {
                        role = "REVIEWER";
                    }
                }
            } catch (Exception e) {
                logger.warn("Error checking pending approvals for email {}: {}", email, e.getMessage());
            }
        }
        
        logger.info("Final resolved role: {}", role);
        return role;
    }
}
