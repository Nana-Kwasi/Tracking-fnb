package com.fnb.tracking.integration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmailServiceClient {
    
    private static final Logger logger = LoggerFactory.getLogger(EmailServiceClient.class);
    
    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    
    @Value("${email.service.api.base-url:https://172.29.18.125}")
    private String emailServiceBaseUrl;
    
    @Value("${email.service.api.send-endpoint:/email-service/send-approval-message}")
    private String sendApprovalEndpoint;
    
    @Value("${email.service.api.send-message-endpoint:/email-service/send-message}")
    private String sendMessageEndpoint;
    
    @Value("${email.service.api.fetch-endpoint:/email-service/fetch-messages}")
    private String fetchEndpoint;
    
    @Value("${email.service.api.acknowledge-endpoint:/email-service/acknowledge-message}")
    private String acknowledgeEndpoint;
    
    @Value("${email.service.api.client-key:project-tracking-system}")
    private String clientKey;
    
    public EmailServiceClient(WebClient webClient) {
        this.webClient = webClient;
        this.objectMapper = new ObjectMapper();
    }
    
    public Mono<EmailResponse> sendSignOffEmail(String recipientEmail, String projectName, String projectId, String loggedByName, String approvalRequestId) {
        logger.error("==========================================");
        logger.error("=== EMAIL API CALL START ===");
        logger.error("Email Service Base URL: {}", emailServiceBaseUrl);
        logger.error("Recipient Email: {}", recipientEmail);
        logger.error("Project Name: {}", projectName);
        logger.error("Project ID: {}", projectId);
        logger.error("Logged By: {}", loggedByName);
        logger.error("==========================================");
        
        logger.info("=== EMAIL API CALL START ===");
        logger.info("Email Service Base URL: {}", emailServiceBaseUrl);
        logger.info("Recipient Email: {}", recipientEmail);
        logger.info("Project Name: {}", projectName);
        logger.info("Project ID: {}", projectId);
        logger.info("Logged By: {}", loggedByName);
        logger.info("Client Key: {}", clientKey != null && !clientKey.isEmpty() ? "***SET***" : "NOT SET");
        logger.info("Approval Request ID: {}", approvalRequestId);
        
        // Build email body with project details
        String emailBody = buildApprovalEmailBody(projectName, projectId, loggedByName);
        String emailSubject = "Sign-Off Required: " + projectName;
        
        // Ensure base URL doesn't have trailing slash
        String baseUrl = emailServiceBaseUrl.endsWith("/") 
            ? emailServiceBaseUrl.substring(0, emailServiceBaseUrl.length() - 1)
            : emailServiceBaseUrl;
        
        // Ensure endpoint starts with /
        String endpoint = sendApprovalEndpoint.startsWith("/") 
            ? sendApprovalEndpoint 
            : "/" + sendApprovalEndpoint;
        
        // Construct full URL
        String requestUrl = baseUrl + endpoint;
        
        // Build multipart form data according to Swagger docs for send-approval-message
        // Use BodyInserters.fromMultipartData() builder pattern for proper multipart/form-data
        // This creates true multipart/form-data (not form-urlencoded)
        
        logger.error("Request URL: {}", requestUrl);
        logger.error("Request Method: POST");
        logger.error("Base URL: {}", baseUrl);
        logger.error("Endpoint Path: {}", endpoint);
        logger.error("Full URL: {}", requestUrl);
        logger.error("Content-Type: multipart/form-data");
        logger.error("Form Data - clientKey: {}", clientKey != null && !clientKey.isEmpty() ? "***SET***" : "NOT SET");
        logger.error("Form Data - toEmail: {}", recipientEmail);
        logger.error("Form Data - subject: {}", emailSubject);
        logger.error("Form Data - body length: {} chars", emailBody.length());
        
        logger.info("Request URL: {}", requestUrl);
        logger.info("Request Method: POST");
        logger.info("Base URL: {}", baseUrl);
        logger.info("Endpoint Path: {}", endpoint);
        logger.info("Full URL: {}", requestUrl);
        logger.info("Content-Type: multipart/form-data");
        logger.info("Form Data: clientKey={}, toEmail={}, subject={}, body={} chars", 
            clientKey != null && !clientKey.isEmpty() ? "SET" : "NOT SET",
            recipientEmail, emailSubject, emailBody.length());
        
        logger.info("Making HTTP POST request to: {}", requestUrl);
        logger.info("Request will be sent now...");
        
        logger.error("Making WebClient POST request with multipart/form-data...");
        // Use fromMultipartData() builder pattern to send proper multipart/form-data
        // This will automatically set Content-Type: multipart/form-data with boundary
        return webClient.post()
                .uri(requestUrl)
                .body(BodyInserters.fromMultipartData("clientKey", clientKey)
                        .with("approvalRequestId", approvalRequestId)
                        .with("toEmail", recipientEmail)
                        .with("subject", emailSubject)
                        .with("body", emailBody))
                .exchangeToMono(response -> {
                    logger.error("==========================================");
                    logger.error("=== EMAIL API RESPONSE RECEIVED ===");
                    logger.error("HTTP Status Code: {}", response.statusCode());
                    logger.error("HTTP Status Value: {}", response.statusCode().value());
                    logger.error("==========================================");
                    
                    logger.info("=== EMAIL API RESPONSE RECEIVED ===");
                    logger.info("HTTP Status Code: {}", response.statusCode());
                    logger.info("HTTP Status Text: {}", response.statusCode().value());
                    
                    return response.bodyToMono(Map.class)
                            .map(body -> {
                                logger.error("==========================================");
                                logger.error("=== EMAIL API RAW RESPONSE (sendSignOffEmail) ===");
                                logger.error("Response Body: {}", body);
                                logger.error("Response Body Type: {}", body != null ? body.getClass().getName() : "NULL");
                                if (body != null && body instanceof Map) {
                                    Map<?, ?> responseMap = (Map<?, ?>) body;
                                    logger.error("Response Map Keys: {}", responseMap.keySet());
                                    logger.error("Response Map Size: {}", responseMap.size());
                                    
                                    // Log all top-level keys and their types
                                    for (Object key : responseMap.keySet()) {
                                        Object value = responseMap.get(key);
                                        logger.error("  Key: '{}' = {} (type: {})", key, value, 
                                            value != null ? value.getClass().getName() : "null");
                                    }
                                }
                                logger.error("==========================================");
                                
                                logger.info("Response Body: {}", body);
                                logger.info("Response Body Type: {}", body != null ? body.getClass().getName() : "NULL");
                                
                                EmailResponse emailResponse = new EmailResponse();
                                
                                // Check HTTP status code
                                if (response.statusCode().is2xxSuccessful()) {
                                    logger.info("Email API returned success status (2xx)");
                                    emailResponse.setSuccess(true);
                                    emailResponse.setMessage("Email sent successfully");
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(body));
                                        logger.error("=== SERIALIZED RESPONSE DATA (sendSignOffEmail) ===");
                                        logger.error("Response Data (JSON): {}", emailResponse.getResponseData());
                                        logger.error("==================================================");
                                        logger.info("Response Data (JSON): {}", emailResponse.getResponseData());
                                        
                                        // Extract eid (email-service-id) from response
                                        // The response structure is: { statusCode, statusMessage, records: [{ id, ... }] }
                                        if (body != null && body instanceof Map) {
                                            Map<?, ?> responseMap = (Map<?, ?>) body;
                                            
                                            logger.error("=== EXTRACTING EID FROM RESPONSE (sendSignOffEmail) ===");
                                            logger.error("Response Map Type: {}", responseMap.getClass().getName());
                                            logger.error("Response Map Keys: {}", responseMap.keySet());
                                            
                                            // Try to get eid from records array
                                            Object recordsObj = responseMap.get("records");
                                            logger.error("Records Object: {} (type: {})", recordsObj, 
                                                recordsObj != null ? recordsObj.getClass().getName() : "null");
                                            
                                            if (recordsObj != null && recordsObj instanceof List) {
                                                List<?> records = (List<?>) recordsObj;
                                                logger.error("Records List Size: {}", records.size());
                                                
                                                if (!records.isEmpty()) {
                                                    Object firstRecordObj = records.get(0);
                                                    logger.error("First Record: {} (type: {})", firstRecordObj, 
                                                        firstRecordObj != null ? firstRecordObj.getClass().getName() : "null");
                                                    
                                                    if (firstRecordObj instanceof Map) {
                                                        Map<?, ?> firstRecord = (Map<?, ?>) firstRecordObj;
                                                        logger.error("First Record Keys: {}", firstRecord.keySet());
                                                        
                                                        // Try both 'id' and 'eid' - send-approval-message uses 'id', fetch-messages uses 'eid'
                                                        Object eidObj = firstRecord.get("id");
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("eid");
                                                        }
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("ID");
                                                        }
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("EID");
                                                        }
                                                        
                                                        logger.error("EID Object: {} (type: {})", eidObj, 
                                                            eidObj != null ? eidObj.getClass().getName() : "null");
                                                        
                                                        if (eidObj != null) {
                                                            String eid = eidObj.toString();
                                                            emailResponse.setEid(eid);
                                                            logger.error("=== EID EXTRACTED SUCCESSFULLY (sendSignOffEmail) ===");
                                                            logger.error("EID Value: {}", eid);
                                                            logger.error("==================================================");
                                                            logger.info("Extracted eid (email-service-id) from records[0]: {}", eid);
                                                            
                                                            // Extract other fields from records[0]
                                                            Object clientKeyObj = firstRecord.get("clientKey");
                                                            if (clientKeyObj != null) {
                                                                emailResponse.setClientKey(clientKeyObj.toString());
                                                                logger.error("Extracted clientKey: {}", clientKeyObj);
                                                            }
                                                            
                                                            Object emailTypeObj = firstRecord.get("emailType");
                                                            if (emailTypeObj != null) {
                                                                emailResponse.setEmailType(emailTypeObj.toString());
                                                                logger.error("Extracted emailType: {}", emailTypeObj);
                                                            }
                                                            
                                                            Object fromEmailObj = firstRecord.get("fromEmail");
                                                            if (fromEmailObj != null) {
                                                                emailResponse.setFromEmail(fromEmailObj.toString());
                                                                logger.error("Extracted fromEmail: {}", fromEmailObj);
                                                            }
                                                            
                                                            Object subjectObj = firstRecord.get("subject");
                                                            if (subjectObj != null) {
                                                                emailResponse.setSubject(subjectObj.toString());
                                                                logger.error("Extracted subject: {}", subjectObj);
                                                            }
                                                            
                                                            Object bodyObj = firstRecord.get("body");
                                                            if (bodyObj != null) {
                                                                emailResponse.setBody(bodyObj.toString());
                                                                logger.error("Extracted body (length): {}", bodyObj.toString().length());
                                                            }
                                                            
                                                            Object replyFromObj = firstRecord.get("replyFrom");
                                                            if (replyFromObj != null) {
                                                                emailResponse.setReplyToEmail(replyFromObj.toString());
                                                                logger.error("Extracted replyFrom: {}", replyFromObj);
                                                            }
                                                        } else {
                                                            logger.error("=== EID EXTRACTION FAILED (sendSignOffEmail) ===");
                                                            logger.error("First record does not contain 'id' or 'eid' field");
                                                            logger.error("Available keys in first record: {}", firstRecord.keySet());
                                                            logger.error("==============================================");
                                                            logger.warn("First record does not contain 'id' or 'eid' field. Available keys: {}", 
                                                                firstRecord.keySet());
                                                        }
                                                    } else {
                                                        logger.error("First record is not a Map, it's: {}", 
                                                            firstRecordObj != null ? firstRecordObj.getClass().getName() : "null");
                                                    }
                                                } else {
                                                    logger.error("Records list is empty!");
                                                }
                                            } else {
                                                logger.error("Records object is not a List or is null");
                                            }
                                            
                                            // Also try direct 'eid' or 'id' field (fallback)
                                            if (emailResponse.getEid() == null) {
                                                logger.error("Trying fallback: looking for direct 'eid' or 'id' field");
                                                Object eidObj = responseMap.get("eid");
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("id");
                                                }
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("EID");
                                                }
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("ID");
                                                }
                                                if (eidObj != null) {
                                                    String eid = eidObj.toString();
                                                    emailResponse.setEid(eid);
                                                    logger.error("=== EID EXTRACTED FROM DIRECT FIELD (sendSignOffEmail) ===");
                                                    logger.error("EID Value: {}", eid);
                                                    logger.error("======================================================");
                                                    logger.info("Extracted eid (email-service-id) from direct field: {}", eid);
                                                } else {
                                                    logger.error("=== EID NOT FOUND ANYWHERE (sendSignOffEmail) ===");
                                                    logger.error("Response body does not contain 'eid'/'id' field or 'records' array");
                                                    logger.error("Available top-level keys: {}", responseMap.keySet());
                                                    logger.error("==================================================");
                                                    logger.warn("Response body does not contain 'eid'/'id' field or 'records' array. Available keys: {}", 
                                                        responseMap.keySet());
                                                }
                                            }
                                        } else {
                                            logger.error("Response body is not a Map or is null");
                                        }
                                    } catch (JsonProcessingException e) {
                                        logger.error("Failed to serialize response to JSON: {}", e.getMessage(), e);
                                        logger.warn("Failed to serialize response to JSON: {}", e.getMessage());
                                        emailResponse.setResponseData(body != null ? body.toString() : "{}");
                                    } catch (Exception e) {
                                        logger.error("=== ERROR EXTRACTING EID (sendSignOffEmail) ===");
                                        logger.error("Exception: {}", e.getMessage(), e);
                                        logger.error("==============================================");
                                        logger.error("Error extracting eid from response: {}", e.getMessage());
                                    }
                                } else {
                                    logger.error("Email API returned error status: {}", response.statusCode());
                                    emailResponse.setSuccess(false);
                                    emailResponse.setMessage("Email API returned status: " + response.statusCode());
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(body));
                                    } catch (JsonProcessingException e) {
                                        emailResponse.setResponseData(body != null ? body.toString() : "{}");
                                    }
                                }
                                
                                logger.info("=== EMAIL API CALL END ===");
                                return emailResponse;
                            })
                            .onErrorResume(error -> {
                                logger.error("=== EMAIL API ERROR ===");
                                logger.error("Error parsing response body: {}", error.getMessage());
                                logger.error("Error class: {}", error.getClass().getName());
                                logger.error("Stack trace:", error);
                                
                                EmailResponse errorResponse = new EmailResponse();
                                errorResponse.setSuccess(false);
                                errorResponse.setMessage("Failed to parse response: " + error.getMessage());
                                errorResponse.setResponseData("Error: " + error.getClass().getName() + " - " + error.getMessage());
                                logger.info("=== EMAIL API CALL END (ERROR) ===");
                                return Mono.just(errorResponse);
                            });
                })
                .onErrorResume(error -> {
                    logger.error("=== EMAIL API NETWORK ERROR ===");
                    logger.error("Error sending email request: {}", error.getMessage());
                    logger.error("Error class: {}", error.getClass().getName());
                    logger.error("Error cause: {}", error.getCause() != null ? error.getCause().getMessage() : "N/A");
                    logger.error("Stack trace:", error);
                    
                    EmailResponse errorResponse = new EmailResponse();
                    errorResponse.setSuccess(false);
                    errorResponse.setMessage("Network error: " + error.getMessage());
                    errorResponse.setResponseData("Error: " + error.getClass().getName() + " - " + error.getMessage());
                    logger.info("=== EMAIL API CALL END (NETWORK ERROR) ===");
                    return Mono.just(errorResponse);
                });
    }
    
    /**
     * Fetch unprocessed messages from email service
     * @param emailStatus Status filter (UNPROCESSED, SENT, PROCESSED)
     * @param page Page number (default 1)
     * @param size Page size (default 10)
     * @return Mono with response containing records array
     */
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetchMessages(String emailStatus, int page, int size) {
        logger.info("=== FETCH MESSAGES API CALL ===");
        logger.info("Client Key: {}", clientKey);
        logger.info("Email Status: {}", emailStatus);
        logger.info("Page: {}, Size: {}", page, size);
        
        String baseUrl = emailServiceBaseUrl.endsWith("/") 
            ? emailServiceBaseUrl.substring(0, emailServiceBaseUrl.length() - 1)
            : emailServiceBaseUrl;
        
        String endpoint = fetchEndpoint.startsWith("/") 
            ? fetchEndpoint 
            : "/" + fetchEndpoint;
        
        String requestUrl = baseUrl + endpoint + "/" + clientKey;
        String fullUrl = requestUrl + "?emailStatus=" + emailStatus + "&page=" + page + "&size=" + size;
        
        logger.info("Request URL: {}", fullUrl);
        
        return webClient.get()
                .uri(fullUrl)
                .retrieve()
                .bodyToMono(Map.class)
                .cast(Map.class)
                .map(m -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> result = (Map<String, Object>) m;
                    return result;
                })
                .doOnSuccess(response -> {
                    logger.info("=== FETCH MESSAGES RESPONSE ===");
                    logger.info("Response: {}", response);
                })
                .onErrorResume(error -> {
                    logger.error("Error fetching messages: {}", error.getMessage(), error);
                    return Mono.just(new HashMap<>());
                });
    }
    
    /**
     * Acknowledge a message using its eid
     * @param eid Email ID from email service
     * @return Mono with response
     */
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> acknowledgeMessage(String eid) {
        logger.info("=== ACKNOWLEDGE MESSAGE API CALL ===");
        logger.info("EID: {}", eid);
        
        String baseUrl = emailServiceBaseUrl.endsWith("/") 
            ? emailServiceBaseUrl.substring(0, emailServiceBaseUrl.length() - 1)
            : emailServiceBaseUrl;
        
        String endpoint = acknowledgeEndpoint.startsWith("/") 
            ? acknowledgeEndpoint 
            : "/" + acknowledgeEndpoint;
        
        String requestUrl = baseUrl + endpoint + "/" + eid;
        
        logger.info("Request URL: {}", requestUrl);
        
        return webClient.post()
                .uri(requestUrl)
                .retrieve()
                .bodyToMono(Map.class)
                .cast(Map.class)
                .map(m -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> result = (Map<String, Object>) m;
                    return result;
                })
                .doOnSuccess(response -> {
                    logger.info("=== ACKNOWLEDGE MESSAGE RESPONSE ===");
                    logger.info("Response: {}", response);
                })
                .onErrorResume(error -> {
                    logger.error("Error acknowledging message: {}", error.getMessage(), error);
                    return Mono.just(new HashMap<>());
                });
    }
    
    /**
     * Send approval email with optional attachments
     */
    public Mono<EmailResponse> sendApprovalEmail(String recipientEmail, String projectName, String projectId, 
            String loggedByName, String approvalRequestId, List<String> attachmentPaths) {
        String emailBody = buildApprovalEmailBody(projectName, projectId, loggedByName);
        String emailSubject = "Sign-Off Required: " + projectName;
        
        String baseUrl = emailServiceBaseUrl.endsWith("/") 
            ? emailServiceBaseUrl.substring(0, emailServiceBaseUrl.length() - 1)
            : emailServiceBaseUrl;
        
        String endpoint = sendApprovalEndpoint.startsWith("/") 
            ? sendApprovalEndpoint 
            : "/" + sendApprovalEndpoint;
        
        String requestUrl = baseUrl + endpoint;
        
        logger.error("==========================================");
        logger.error("=== SEND APPROVAL EMAIL API CALL START ===");
        logger.error("Recipient Email: {}", recipientEmail);
        logger.error("Project Name: {}", projectName);
        logger.error("Project ID: {}", projectId);
        logger.error("Logged By: {}", loggedByName);
        logger.error("Approval Request ID: {}", approvalRequestId);
        logger.error("Request URL: {}", requestUrl);
        logger.error("==========================================");
        
        logger.info("Sending approval email to: {}", recipientEmail);
        logger.info("Request URL: {}", requestUrl);
        
        BodyInserters.FormInserter<Object> multipartData = BodyInserters.fromMultipartData("clientKey", clientKey)
                .with("approvalRequestId", approvalRequestId)
                .with("toEmail", recipientEmail)
                .with("subject", emailSubject)
                .with("body", emailBody);
        
        // Add attachments if provided
        if (attachmentPaths != null && !attachmentPaths.isEmpty()) {
            for (String attachmentPath : attachmentPaths) {
                // Note: For file attachments, you'd need to use FilePart
                // This is a simplified version - you may need to adjust based on your file handling
                multipartData = multipartData.with("attachments", (Object) attachmentPath);
            }
        }
        
        return webClient.post()
                .uri(requestUrl)
                .body(multipartData)
                .exchangeToMono(response -> {
                    logger.error("=== EMAIL API RESPONSE RECEIVED (sendApprovalEmail) ===");
                    logger.error("HTTP Status Code: {}", response.statusCode());
                    logger.error("HTTP Status Value: {}", response.statusCode().value());
                    logger.error("======================================================");
                    
                    return response.bodyToMono(Map.class)
                            .map(body -> {
                                logger.error("==========================================");
                                logger.error("=== SEND APPROVAL EMAIL - RAW RESPONSE ===");
                                logger.error("Response Body: {}", body);
                                logger.error("Response Body Type: {}", body != null ? body.getClass().getName() : "NULL");
                                if (body != null && body instanceof Map) {
                                    Map<?, ?> responseMap = (Map<?, ?>) body;
                                    logger.error("Response Map Keys: {}", responseMap.keySet());
                                    logger.error("Response Map Size: {}", responseMap.size());
                                    
                                    // Log all top-level keys and their types
                                    for (Object key : responseMap.keySet()) {
                                        Object value = responseMap.get(key);
                                        logger.error("  Key: '{}' = {} (type: {})", key, value, 
                                            value != null ? value.getClass().getName() : "null");
                                    }
                                }
                                logger.error("==========================================");
                                
                                EmailResponse emailResponse = new EmailResponse();
                                if (response.statusCode().is2xxSuccessful()) {
                                    emailResponse.setSuccess(true);
                                    emailResponse.setMessage("Email sent successfully");
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(body));
                                        logger.error("=== SERIALIZED RESPONSE DATA (sendApprovalEmail) ===");
                                        logger.error("Response Data (JSON): {}", emailResponse.getResponseData());
                                        logger.error("===================================================");
                                        
                                        // Extract eid (email-service-id) from response
                                        // The response structure is: { statusCode, statusMessage, records: [{ id, ... }] }
                                        if (body != null && body instanceof Map) {
                                            Map<?, ?> responseMap = (Map<?, ?>) body;
                                            
                                            logger.error("=== EXTRACTING EID FROM RESPONSE (sendApprovalEmail) ===");
                                            logger.error("Response Map Type: {}", responseMap.getClass().getName());
                                            logger.error("Response Map Keys: {}", responseMap.keySet());
                                            
                                            // Try to get eid from records array
                                            Object recordsObj = responseMap.get("records");
                                            logger.error("Records Object: {} (type: {})", recordsObj, 
                                                recordsObj != null ? recordsObj.getClass().getName() : "null");
                                            
                                            if (recordsObj != null && recordsObj instanceof List) {
                                                List<?> records = (List<?>) recordsObj;
                                                logger.error("Records List Size: {}", records.size());
                                                
                                                if (!records.isEmpty()) {
                                                    Object firstRecordObj = records.get(0);
                                                    logger.error("First Record: {} (type: {})", firstRecordObj, 
                                                        firstRecordObj != null ? firstRecordObj.getClass().getName() : "null");
                                                    
                                                    if (firstRecordObj instanceof Map) {
                                                        Map<?, ?> firstRecord = (Map<?, ?>) firstRecordObj;
                                                        logger.error("First Record Keys: {}", firstRecord.keySet());
                                                        
                                                        // Try both 'id' and 'eid' - send-approval-message uses 'id', fetch-messages uses 'eid'
                                                        Object eidObj = firstRecord.get("id");
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("eid");
                                                        }
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("ID");
                                                        }
                                                        if (eidObj == null) {
                                                            eidObj = firstRecord.get("EID");
                                                        }
                                                        
                                                        logger.error("EID Object: {} (type: {})", eidObj, 
                                                            eidObj != null ? eidObj.getClass().getName() : "null");
                                                        
                                                        if (eidObj != null) {
                                                            String eid = eidObj.toString();
                                                            emailResponse.setEid(eid);
                                                            logger.error("=== EID EXTRACTED SUCCESSFULLY (sendApprovalEmail) ===");
                                                            logger.error("EID Value: {}", eid);
                                                            logger.error("===================================================");
                                                            logger.info("Extracted eid (email-service-id) from records[0]: {}", eid);
                                                            
                                                            // Extract other fields from records[0]
                                                            Object clientKeyObj = firstRecord.get("clientKey");
                                                            if (clientKeyObj != null) {
                                                                emailResponse.setClientKey(clientKeyObj.toString());
                                                                logger.error("Extracted clientKey: {}", clientKeyObj);
                                                            }
                                                            
                                                            Object emailTypeObj = firstRecord.get("emailType");
                                                            if (emailTypeObj != null) {
                                                                emailResponse.setEmailType(emailTypeObj.toString());
                                                                logger.error("Extracted emailType: {}", emailTypeObj);
                                                            }
                                                            
                                                            Object fromEmailObj = firstRecord.get("fromEmail");
                                                            if (fromEmailObj != null) {
                                                                emailResponse.setFromEmail(fromEmailObj.toString());
                                                                logger.error("Extracted fromEmail: {}", fromEmailObj);
                                                            }
                                                            
                                                            Object subjectObj = firstRecord.get("subject");
                                                            if (subjectObj != null) {
                                                                emailResponse.setSubject(subjectObj.toString());
                                                                logger.error("Extracted subject: {}", subjectObj);
                                                            }
                                                            
                                                            Object bodyObj = firstRecord.get("body");
                                                            if (bodyObj != null) {
                                                                emailResponse.setBody(bodyObj.toString());
                                                                logger.error("Extracted body (length): {}", bodyObj.toString().length());
                                                            }
                                                            
                                                            Object replyFromObj = firstRecord.get("replyFrom");
                                                            if (replyFromObj != null) {
                                                                emailResponse.setReplyToEmail(replyFromObj.toString());
                                                                logger.error("Extracted replyFrom: {}", replyFromObj);
                                                            }
                                                        } else {
                                                            logger.error("=== EID EXTRACTION FAILED (sendApprovalEmail) ===");
                                                            logger.error("First record does not contain 'id' or 'eid' field");
                                                            logger.error("Available keys in first record: {}", firstRecord.keySet());
                                                            logger.error("==============================================");
                                                            logger.warn("First record does not contain 'id' or 'eid' field. Available keys: {}", 
                                                                firstRecord.keySet());
                                                        }
                                                    } else {
                                                        logger.error("First record is not a Map, it's: {}", 
                                                            firstRecordObj != null ? firstRecordObj.getClass().getName() : "null");
                                                    }
                                                } else {
                                                    logger.error("Records list is empty!");
                                                }
                                            } else {
                                                logger.error("Records object is not a List or is null");
                                            }
                                            
                                            // Also try direct 'eid' or 'id' field (fallback)
                                            if (emailResponse.getEid() == null) {
                                                logger.error("Trying fallback: looking for direct 'eid' or 'id' field");
                                                Object eidObj = responseMap.get("eid");
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("id");
                                                }
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("EID");
                                                }
                                                if (eidObj == null) {
                                                    eidObj = responseMap.get("ID");
                                                }
                                                if (eidObj != null) {
                                                    String eid = eidObj.toString();
                                                    emailResponse.setEid(eid);
                                                    logger.error("=== EID EXTRACTED FROM DIRECT FIELD (sendApprovalEmail) ===");
                                                    logger.error("EID Value: {}", eid);
                                                    logger.error("======================================================");
                                                    logger.info("Extracted eid (email-service-id) from direct field: {}", eid);
                                                } else {
                                                    logger.error("=== EID NOT FOUND ANYWHERE (sendApprovalEmail) ===");
                                                    logger.error("Response body does not contain 'eid'/'id' field or 'records' array");
                                                    logger.error("Available top-level keys: {}", responseMap.keySet());
                                                    logger.error("==================================================");
                                                    logger.warn("Response body does not contain 'eid'/'id' field or 'records' array. Available keys: {}", 
                                                        responseMap.keySet());
                                                }
                                            }
                                        } else {
                                            logger.error("Response body is not a Map or is null");
                                        }
                                    } catch (JsonProcessingException e) {
                                        logger.error("JSON Processing Error: {}", e.getMessage(), e);
                                        emailResponse.setResponseData(body != null ? body.toString() : "{}");
                                    } catch (Exception e) {
                                        logger.error("=== ERROR EXTRACTING EID (sendApprovalEmail) ===");
                                        logger.error("Exception: {}", e.getMessage(), e);
                                        logger.error("==============================================");
                                        logger.error("Error extracting eid from response: {}", e.getMessage());
                                    }
                                } else {
                                    emailResponse.setSuccess(false);
                                    emailResponse.setMessage("Email API returned status: " + response.statusCode());
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(body));
                                    } catch (JsonProcessingException e) {
                                        emailResponse.setResponseData(body != null ? body.toString() : "{}");
                                    }
                                }
                                return emailResponse;
                            })
                            .onErrorResume(error -> {
                                logger.error("Error parsing response: {}", error.getMessage());
                                EmailResponse errorResponse = new EmailResponse();
                                errorResponse.setSuccess(false);
                                errorResponse.setMessage("Failed to parse response: " + error.getMessage());
                                return Mono.just(errorResponse);
                            });
                })
                .onErrorResume(error -> {
                    logger.error("Network error sending approval email: {}", error.getMessage());
                    EmailResponse errorResponse = new EmailResponse();
                    errorResponse.setSuccess(false);
                    errorResponse.setMessage("Network error: " + error.getMessage());
                    return Mono.just(errorResponse);
                });
    }
    
    /**
     * Send regular notification email (not approval)
     */
    public Mono<EmailResponse> sendNotificationEmail(String recipientEmail, String subject, String body, 
            String fromEmail) {
        String baseUrl = emailServiceBaseUrl.endsWith("/") 
            ? emailServiceBaseUrl.substring(0, emailServiceBaseUrl.length() - 1)
            : emailServiceBaseUrl;
        
        String endpoint = sendMessageEndpoint.startsWith("/") 
            ? sendMessageEndpoint 
            : "/" + sendMessageEndpoint;
        
        String requestUrl = baseUrl + endpoint;
        
        logger.info("Sending notification email to: {}", recipientEmail);
        logger.info("Subject: {}", subject);
        
        BodyInserters.FormInserter<Object> multipartData = BodyInserters.fromMultipartData("clientKey", clientKey)
                .with("toEmail", recipientEmail)
                .with("subject", subject)
                .with("body", body);
        
        if (fromEmail != null && !fromEmail.isEmpty()) {
            multipartData = multipartData.with("fromEmail", (Object) fromEmail);
        }
        
        return webClient.post()
                .uri(requestUrl)
                .body(multipartData)
                .exchangeToMono(response -> {
                    return response.bodyToMono(Map.class)
                            .map(respBody -> {
                                EmailResponse emailResponse = new EmailResponse();
                                if (response.statusCode().is2xxSuccessful()) {
                                    emailResponse.setSuccess(true);
                                    emailResponse.setMessage("Email sent successfully");
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(respBody));
                                    } catch (JsonProcessingException e) {
                                        emailResponse.setResponseData(respBody != null ? respBody.toString() : "{}");
                                    }
                                } else {
                                    emailResponse.setSuccess(false);
                                    emailResponse.setMessage("Email API returned status: " + response.statusCode());
                                    try {
                                        emailResponse.setResponseData(objectMapper.writeValueAsString(respBody));
                                    } catch (JsonProcessingException e) {
                                        emailResponse.setResponseData(respBody != null ? respBody.toString() : "{}");
                                    }
                                }
                                return emailResponse;
                            })
                            .onErrorResume(error -> {
                                logger.error("Error parsing response: {}", error.getMessage());
                                EmailResponse errorResponse = new EmailResponse();
                                errorResponse.setSuccess(false);
                                errorResponse.setMessage("Failed to parse response: " + error.getMessage());
                                return Mono.just(errorResponse);
                            });
                })
                .onErrorResume(error -> {
                    logger.error("Network error sending notification email: {}", error.getMessage());
                    EmailResponse errorResponse = new EmailResponse();
                    errorResponse.setSuccess(false);
                    errorResponse.setMessage("Network error: " + error.getMessage());
                    return Mono.just(errorResponse);
                });
    }
    
    private String buildApprovalEmailBody(String projectName, String projectId, String loggedByName) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Reviewer,\n");
        body.append("\n");
        body.append("You are required to sign off on the following project:\n");
        body.append("\n");
        body.append("• Project Name: ").append(projectName).append("\n");
        body.append("• Project ID: ").append(projectId).append("\n");
        body.append("• Logged By: ").append(loggedByName).append("\n");
        body.append("\n");
        body.append("Next Steps:\n");
        body.append("Please review the project details and respond to this email to complete the sign-off process.\n");
        body.append("\n");
        body.append("Regards,\n");
        body.append("Project Tracking System");
        return body.toString();
    }
    
    public static class EmailResponse {
        private boolean success;
        private String message;
        private String responseData;
        private String eid; // Email service ID (eid)
        private String clientKey;
        private String emailType;
        private String fromEmail;
        private String subject;
        private String body;
        private String replyToEmail; // Maps to replyFrom in API response
        
        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public String getResponseData() { return responseData; }
        public void setResponseData(String responseData) { this.responseData = responseData; }
        public String getEid() { return eid; }
        public void setEid(String eid) { this.eid = eid; }
        public String getClientKey() { return clientKey; }
        public void setClientKey(String clientKey) { this.clientKey = clientKey; }
        public String getEmailType() { return emailType; }
        public void setEmailType(String emailType) { this.emailType = emailType; }
        public String getFromEmail() { return fromEmail; }
        public void setFromEmail(String fromEmail) { this.fromEmail = fromEmail; }
        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getBody() { return body; }
        public void setBody(String body) { this.body = body; }
        public String getReplyToEmail() { return replyToEmail; }
        public void setReplyToEmail(String replyToEmail) { this.replyToEmail = replyToEmail; }
    }
}

