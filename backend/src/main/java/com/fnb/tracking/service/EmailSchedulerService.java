package com.fnb.tracking.service;

import com.fnb.tracking.integration.EmailServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class EmailSchedulerService {
    
    private static final Logger logger = LoggerFactory.getLogger(EmailSchedulerService.class);
    
    @Autowired
    private EmailServiceClient emailServiceClient;
    
    @Autowired
    private EmailNotificationService emailNotificationService;
    
    /**
     * Fetch and process UNPROCESSED email responses every 5 minutes
     * Fixed delay of 300 seconds (300000 milliseconds)
     */
    @Scheduled(fixedDelay = 300000) // 5 minutes = 300000 milliseconds
    public void fetchAndProcessEmailResponses() {
        logger.info("=== SCHEDULED TASK: Fetching UNPROCESSED email responses ===");
        
        try {
            // Only fetch UNPROCESSED emails - these are replies that need to be processed
            logger.info("=== Fetching UNPROCESSED messages ===");
            processMessagesByStatus("UNPROCESSED", true);
            
            logger.info("=== SCHEDULED TASK: Completed processing email responses ===");
            
        } catch (Exception e) {
            logger.error("Error in scheduled email fetch task: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Fetch and process messages by status
     * @param status Email status to fetch (UNPROCESSED, PROCESSED, SENT, etc.)
     * @param shouldAcknowledge Whether to acknowledge messages after processing
     */
    private void processMessagesByStatus(String status, boolean shouldAcknowledge) {
        try {
            logger.error("=== FETCHING {} MESSAGES ===", status);
            
            @SuppressWarnings("unchecked")
            Map<String, Object> response = emailServiceClient.fetchMessages(status, 1, 100)
                    .timeout(Duration.ofSeconds(30))
                    .block();
            
            if (response == null || response.isEmpty()) {
                logger.error("=== NO {} MESSAGES FOUND (response is null or empty) ===", status);
                return;
            }
            
            String statusCode = getStringValue(response, "statusCode", "statuscode", "STATUSCODE");
            String statusMessage = getStringValue(response, "statusMessage", "statusmessage", "STATUSMESSAGE");
            logger.error("Response statusCode: {}, statusMessage: {}", statusCode, statusMessage);
            
            // Extract records from response
            Object recordsObj = response.get("records");
            if (recordsObj == null) {
                logger.error("=== NO RECORDS IN {} RESPONSE ===", status);
                logger.error("Response keys: {}", response.keySet());
                return;
            }
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> records = (List<Map<String, Object>>) recordsObj;
            
            if (records == null || records.isEmpty()) {
                logger.error("=== RECORDS LIST IS EMPTY FOR {} STATUS ===", status);
                return;
            }
            
            logger.error("=== FOUND {} {} EMAIL RESPONSES ===", records.size(), status);
            
            // Log first few records for debugging
            int logCount = Math.min(3, records.size());
            for (int i = 0; i < logCount; i++) {
                Map<String, Object> record = records.get(i);
                String eid = getStringValue(record, "eid", "id", "EID", "ID");
                String toEmail = getStringValue(record, "toEmail", "toemail", "TOEMAIL");
                String approvalRequestId = getStringValue(record, "approvalRequestId", "approvalRequestId");
                logger.error("Record {}: EID={}, ToEmail={}, ApprovalRequestId={}", i+1, eid, toEmail, approvalRequestId);
            }
            
            // Process each response
            for (Map<String, Object> record : records) {
                try {
                    processEmailResponse(record, shouldAcknowledge);
                } catch (Exception e) {
                    logger.error("Error processing individual email response: {}", e.getMessage(), e);
                }
            }
            
        } catch (Exception e) {
            logger.error("Error fetching {} messages: {}", status, e.getMessage(), e);
        }
    }
    
    /**
     * Process a single email response record
     * @param record The email response record from fetch-messages API
     * @param shouldAcknowledge Whether to acknowledge this message after processing
     */
    private void processEmailResponse(Map<String, Object> record, boolean shouldAcknowledge) {
        try {
            // Extract eid (email ID) from response
            String eid = getStringValue(record, "eid", "id", "EID", "ID");
            if (eid == null || eid.isEmpty()) {
                logger.error("No eid found in record, skipping: {}", record);
                return;
            }
            
            String approvalRequestId = getStringValue(record, "approvalRequestId", "approvalRequestId");
            String emailStatus = getStringValue(record, "emailStatus", "status", "EMAILSTATUS", "STATUS");
            
            logger.error("=== PROCESSING EMAIL RESPONSE ===");
            logger.error("EID: {}", eid);
            logger.error("ApprovalRequestId: {}", approvalRequestId);
            logger.error("EmailStatus: {}", emailStatus);
            logger.error("ShouldAcknowledge: {}", shouldAcknowledge);
            
            // STEP 1: Acknowledge FIRST using eid (before processing)
            if (shouldAcknowledge) {
                logger.error("Acknowledging message with EID: {} (FIRST STEP)", eid);
                
                // Acknowledge the message using eid
                // This changes status from UNPROCESSED to PROCESSED in the email service
                @SuppressWarnings("unchecked")
                Map<String, Object> ackResponse = emailServiceClient.acknowledgeMessage(eid)
                        .timeout(Duration.ofSeconds(30))
                        .block();
                
                if (ackResponse != null && !ackResponse.isEmpty()) {
                    logger.error("Successfully acknowledged message with EID: {}", eid);
                    emailNotificationService.acknowledgeMessage(eid);
                } else {
                    logger.error("Failed to acknowledge message with EID: {} - response was null or empty", eid);
                }
            } else {
                logger.error("Skipping acknowledgment for EID: {} (already PROCESSED)", eid);
            }
            
            // STEP 2: Process the response and update database (extract decision/remark and update status)
            emailNotificationService.processFetchedResponses(List.of(record));
            
            logger.error("=== COMPLETED PROCESSING EMAIL RESPONSE ===");
            
        } catch (Exception e) {
            logger.error("Error processing email response: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Helper method to get string value from map with multiple key variations
     */
    private String getStringValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null) {
                return value.toString();
            }
        }
        return null;
    }
}
