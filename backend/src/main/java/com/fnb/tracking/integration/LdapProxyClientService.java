package com.fnb.tracking.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import com.fnb.tracking.dto.api.LdapClientResponse;
import com.fnb.tracking.dto.api.LdapClientSearchAndAuthenticateRequest;
import com.fnb.tracking.dto.api.LdapSearchRequest;
import com.fnb.tracking.dto.api.LdapSearchResponse;
import com.fnb.tracking.dto.ldap.LdapAuthDataObject;
import com.fnb.tracking.dto.ldap.LdapUserDetails;
import java.util.List;

@Service
public class LdapProxyClientService {
    
    private static final Logger logger = LoggerFactory.getLogger(LdapProxyClientService.class);
    
    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    
    @Value("${ldap.proxy.api.v2.search-and-authenticate}")
    private String searchAndAuthenticateUrl;
    
    @Value("${ldap.proxy.api.v2.verify-2fa}")
    private String verify2faUrl;
    
    @Value("${ldap.proxy.api.v2.search}")
    private String searchUrl;
    
    private static final String X_CLIENT_SERVICE_ACCOUNT = "X-Client-Service-Account";
    
    public LdapProxyClientService(WebClient webClient) {
        this.webClient = webClient;
        this.objectMapper = new ObjectMapper();
    }
    
    public Mono<String> searchAndAuthenticate(
            LdapClientSearchAndAuthenticateRequest request,
            @Nullable String serviceAccountHeader) {
        
        logger.info("=== LDAP searchAndAuthenticate API CALL ===");
        logger.info("URL: {}", searchAndAuthenticateUrl);
        logger.info("Request: {}", request);
        logger.info("App Name: {}", request.getAppName());
        logger.info("Groups: {}", request.getGroupDn());
        
        return webClient.post()
                .uri(searchAndAuthenticateUrl)
                .headers(headers -> {
                    if (serviceAccountHeader != null && !serviceAccountHeader.isBlank()) {
                        headers.add(X_CLIENT_SERVICE_ACCOUNT, serviceAccountHeader);
                        logger.info("Service Account Header: {}", serviceAccountHeader);
                    }
                })
                .bodyValue(request)
                .retrieve()
                .onStatus(status -> status == HttpStatus.UNAUTHORIZED, 
                    r -> {
                        logger.error("LDAP searchAndAuthenticate - 401 Unauthorized (wrong credentials)");
                        return Mono.error(new RuntimeException("Invalid credentials"));
                    })
                .onStatus(status -> status == HttpStatus.FORBIDDEN, 
                    r -> {
                        logger.error("LDAP searchAndAuthenticate - 403 Forbidden (wrong credentials or access denied)");
                        return Mono.error(new RuntimeException("Invalid credentials"));
                    })
                .onStatus(HttpStatusCode::is4xxClientError, 
                    r -> {
                        logger.error("LDAP searchAndAuthenticate - 4xx Client Error: {} (wrong credentials)", r.statusCode());
                        return Mono.error(new RuntimeException("Invalid credentials"));
                    })
                .onStatus(HttpStatusCode::is5xxServerError, 
                    r -> {
                        logger.error("LDAP searchAndAuthenticate - 5xx Server Error: {}", r.statusCode());
                        return Mono.error(new RuntimeException("LDAP proxy unavailable"));
                    })
                .bodyToMono(LdapClientResponse.class)
                .map(response -> {
                    logger.info("LDAP searchAndAuthenticate Response - Status Code: {}, Status Message: {}", 
                        response.getStatusCode(), response.getStatusMessage());
                    logger.info("LDAP searchAndAuthenticate Response - MetaData: {}", response.getMetaData());
                    
                    if (!"000".equals(response.getStatusCode())) {
                        logger.error("LDAP searchAndAuthenticate failed - Status: {}, Message: {}", 
                            response.getStatusCode(), response.getStatusMessage());
                        throw new RuntimeException(response.getStatusMessage());
                    }
                    String authId = response.getMetaData().toString();
                    logger.info("LDAP searchAndAuthenticate SUCCESS - authId: {}", authId);
                    return authId;
                })
                .doOnError(error -> {
                    logger.error("LDAP searchAndAuthenticate ERROR: {}", error.getMessage(), error);
                });
    }
    
    public Mono<LdapClientResponse> searchAndAuthenticateFull(
            LdapClientSearchAndAuthenticateRequest request,
            @Nullable String serviceAccountHeader) {
        
        logger.info("=== LDAP searchAndAuthenticate API CALL (Full Response) ===");
        logger.info("URL: {}", searchAndAuthenticateUrl);
        logger.info("Request: {}", request);
        
        return webClient.post()
                .uri(searchAndAuthenticateUrl)
                .headers(headers -> {
                    if (serviceAccountHeader != null && !serviceAccountHeader.isBlank()) {
                        headers.add(X_CLIENT_SERVICE_ACCOUNT, serviceAccountHeader);
                    }
                })
                .bodyValue(request)
                .retrieve()
                .onStatus(status -> status == HttpStatus.UNAUTHORIZED, 
                    r -> Mono.error(new RuntimeException("Invalid credentials")))
                .onStatus(status -> status == HttpStatus.FORBIDDEN, 
                    r -> Mono.error(new RuntimeException("Invalid credentials")))
                .onStatus(HttpStatusCode::is4xxClientError, 
                    r -> Mono.error(new RuntimeException("Invalid credentials")))
                .onStatus(HttpStatusCode::is5xxServerError, 
                    r -> Mono.error(new RuntimeException("LDAP proxy unavailable")))
                .bodyToMono(LdapClientResponse.class)
                .map(response -> {
                    if (!"000".equals(response.getStatusCode())) {
                        throw new RuntimeException(response.getStatusMessage());
                    }
                    return response;
                });
    }
    
    public Mono<LdapAuthDataObject> verify2fa(
            String authId,
            @Nullable String serviceAccountHeader) {
        
        logger.info("=== LDAP verify2fa API CALL ===");
        logger.info("URL: {}", verify2faUrl);
        logger.info("authId: {}", authId);
        
        return webClient.get()
                .uri(verify2faUrl, authId)
                .headers(headers -> {
                    if (serviceAccountHeader != null && !serviceAccountHeader.isBlank()) {
                        headers.add(X_CLIENT_SERVICE_ACCOUNT, serviceAccountHeader);
                        logger.info("Service Account Header: {}", serviceAccountHeader);
                    }
                })
                .exchangeToMono(response -> {
                    HttpStatusCode statusCode = response.statusCode();
                    logger.info("LDAP verify2fa HTTP Status: {}", statusCode);
                    
                    // For all status codes (including 401, 403, 4xx), try to parse the body as LdapClientResponse
                    // This allows us to extract the status code from the response body even when HTTP status is 401/403
                    Mono<LdapClientResponse> responseBody = response.bodyToMono(LdapClientResponse.class)
                        .onErrorResume(e -> {
                            // If parsing as LdapClientResponse fails, try as String and create a response object
                            logger.warn("Failed to parse response as LdapClientResponse, trying as String: {}", e.getMessage());
                            return response.bodyToMono(String.class)
                                .map(body -> {
                                    logger.info("LDAP verify2fa response body (as String): {}", body);
                                    LdapClientResponse errorResponse = new LdapClientResponse();
                                    errorResponse.setStatusMessage(body);
                                    // Try to extract status code from JSON string if possible
                                    if (body != null && body.contains("\"statusCode\"")) {
                                        try {
                                            // Simple extraction - look for "statusCode":"001" pattern
                                            int start = body.indexOf("\"statusCode\":\"") + 14;
                                            int end = body.indexOf("\"", start);
                                            if (start > 13 && end > start) {
                                                errorResponse.setStatusCode(body.substring(start, end));
                                            }
                                        } catch (Exception ex) {
                                            logger.warn("Could not extract status code from response string");
                                        }
                                    }
                                    return errorResponse;
                                });
                        })
                        .defaultIfEmpty(new LdapClientResponse());
                    
                    return responseBody.flatMap(body -> {
                        logger.info("LDAP verify2fa Response - HTTP Status: {}, Body Status Code: {}, Status Message: {}, MetaData: {}", 
                            statusCode, body.getStatusCode(), body.getStatusMessage(), body.getMetaData());
                        
                        // Process the response body regardless of HTTP status code
                        // The actual status code we care about is in the response body, not the HTTP status
                        try {
                            LdapAuthDataObject auth;
                            
                            // Check if metaData is a string (like "ALREADY_CONSUMED") or an object
                            Object metaData = body.getMetaData();
                            if (metaData instanceof String) {
                                // If metaData is a string, create auth object without payload
                                logger.info("LDAP verify2fa - MetaData is a string: {}", metaData);
                                auth = new LdapAuthDataObject();
                                auth.setStatus(body.getStatusCode());
                                auth.setStatusMessage(body.getStatusMessage());
                                // Store the string metaData in a way we can access it later
                                // We'll check this in AuthService to provide better error messages
                            } else {
                                // Try to map metaData as an object
                                auth = mapToAuthData(metaData);
                                auth.setStatus(body.getStatusCode());
                                auth.setStatusMessage(body.getStatusMessage());
                            }
                            
                            logger.info("LDAP verify2fa - Mapped AuthData - Status: {}, Has Payload: {}, MetaData type: {}", 
                                auth.getStatus(), auth.getPayload() != null, 
                                metaData != null ? metaData.getClass().getName() : "NULL");
                            
                            if (auth.getPayload() != null) {
                                logger.info("LDAP verify2fa - Payload F-Number: {}", 
                                    auth.getPayload().getSAMAccountName());
                            }
                            
                            return Mono.just(auth);
                        } catch (Exception e) {
                            logger.error("Error mapping LDAP response to AuthData: {}", e.getMessage(), e);
                            // If HTTP status is 5xx, it's a server error
                            if (statusCode.is5xxServerError()) {
                                return Mono.error(new RuntimeException("LDAP proxy unavailable (HTTP " + statusCode + "): " + 
                                    (body.getStatusMessage() != null ? body.getStatusMessage() : "Server error")));
                            }
                            // For other errors, return the auth data with the status code so it can be processed
                            LdapAuthDataObject auth = new LdapAuthDataObject();
                            auth.setStatus(body.getStatusCode());
                            auth.setStatusMessage(body.getStatusMessage());
                            return Mono.just(auth);
                        }
                    });
                })
                .doOnError(error -> {
                    logger.error("LDAP verify2fa ERROR in reactive chain: {}", error.getMessage(), error);
                });
    }
    
    private LdapAuthDataObject mapToAuthData(Object metaData) {
        return objectMapper.convertValue(metaData, LdapAuthDataObject.class);
    }
    
    private LdapUserDetails mapToUser(Object metaData) {
        return objectMapper.convertValue(metaData, LdapUserDetails.class);
    }
    
    /**
     * Search Active Directory user by F-number using POST /api/ldap/v2/search
     */
    public Mono<LdapSearchResponse> searchUser(String fNumber, @Nullable String serviceAccountHeader) {
        logger.info("=== LDAP SEARCH API CALL ===");
        logger.info("URL: {}", searchUrl);
        logger.info("F-Number: {}", fNumber);
        
        LdapSearchRequest request = new LdapSearchRequest(fNumber, List.of());
        logger.info("Request body - fNumber: {}, groupdn: []", fNumber);
        
        return webClient.post()
                .uri(searchUrl)
                .headers(headers -> {
                    if (serviceAccountHeader != null && !serviceAccountHeader.isBlank()) {
                        headers.add(X_CLIENT_SERVICE_ACCOUNT, serviceAccountHeader);
                        logger.info("Service Account Header: {}", serviceAccountHeader);
                    }
                })
                .bodyValue(request)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, 
                    r -> {
                        logger.error("LDAP search - 4xx Client Error: {}", r.statusCode());
                        return Mono.error(new RuntimeException("User not found or access denied"));
                    })
                .onStatus(HttpStatusCode::is5xxServerError, 
                    r -> {
                        logger.error("LDAP search - 5xx Server Error: {}", r.statusCode());
                        // Try to read the response body for more details
                        return r.bodyToMono(String.class)
                            .defaultIfEmpty("No error body")
                            .flatMap(errorBody -> {
                                logger.error("LDAP search error response body: {}", errorBody);
                                return Mono.error(new RuntimeException("LDAP proxy unavailable: " + errorBody));
                            });
                    })
                .bodyToMono(String.class)
                .doOnNext(rawResponse -> {
                    logger.info("LDAP search RAW RESPONSE: {}", rawResponse);
                })
                .map(rawResponse -> {
                    try {
                        LdapSearchResponse response = objectMapper.readValue(rawResponse, LdapSearchResponse.class);
                        logger.info("LDAP search PARSED - Status: {}, StatusMessage: {}, Metadata: {}", 
                            response.getStatusCode(), 
                            response.getStatusMessage(),
                            response.getMetadata() != null ? "Present" : "NULL");
                        if (response.getMetadata() != null) {
                            logger.info("Metadata - DisplayName: {}, Email: {}, Manager: {}", 
                                response.getMetadata().getDisplayName(),
                                response.getMetadata().getUserPrincipalName(),
                                response.getMetadata().getManager());
                        }
                        return response;
                    } catch (Exception e) {
                        logger.error("Failed to parse LDAP search response: {}", e.getMessage());
                        throw new RuntimeException("Failed to parse response", e);
                    }
                })
                .doOnError(error -> {
                    logger.error("LDAP search ERROR: {}", error.getMessage(), error);
                });
    }
}

