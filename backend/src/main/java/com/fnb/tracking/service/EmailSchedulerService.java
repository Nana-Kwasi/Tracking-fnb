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
        try {
            // Only fetch UNPROCESSED emails - these are replies that need to be processed
            processMessagesByStatus("UNPROCESSED", true);
        } catch (Exception e) {
            // Silent error handling
        }
    }
    
    /**
     * Fetch and process messages by status
     * @param status Email status to fetch (UNPROCESSED, PROCESSED, SENT, etc.)
     * @param shouldAcknowledge Whether to acknowledge messages after processing
     */
    private void processMessagesByStatus(String status, boolean shouldAcknowledge) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = emailServiceClient.fetchMessages(status, 1, 100)
                    .timeout(Duration.ofSeconds(30))
                    .block();
            
            if (response == null || response.isEmpty()) {
                return;
            }
            
            // Extract records from response
            Object recordsObj = response.get("records");
            if (recordsObj == null) {
                return;
            }
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> records = (List<Map<String, Object>>) recordsObj;
            
            if (records == null || records.isEmpty()) {
                return;
            }
            
            // Process each response
            for (Map<String, Object> record : records) {
                try {
                    processEmailResponse(record, shouldAcknowledge);
                } catch (Exception e) {
                    // Silent error handling
                }
            }
            
        } catch (Exception e) {
            // Silent error handling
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
                return;
            }
            
            // STEP 1: Acknowledge FIRST using eid (before processing)
            if (shouldAcknowledge) {
                // Acknowledge the message using eid
                // This changes status from UNPROCESSED to PROCESSED in the email service
                @SuppressWarnings("unchecked")
                Map<String, Object> ackResponse = emailServiceClient.acknowledgeMessage(eid)
                        .timeout(Duration.ofSeconds(30))
                        .block();
                
                if (ackResponse != null && !ackResponse.isEmpty()) {
                    emailNotificationService.acknowledgeMessage(eid);
                }
            }
            
            // STEP 2: Process the response and update database (extract decision/remark and update status)
            emailNotificationService.processFetchedResponses(List.of(record));
            
        } catch (Exception e) {
            // Silent error handling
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
