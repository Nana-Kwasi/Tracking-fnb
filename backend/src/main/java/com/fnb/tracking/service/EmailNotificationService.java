package com.fnb.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fnb.tracking.dto.EmailNotificationDTO;
import com.fnb.tracking.integration.EmailServiceClient;
import com.fnb.tracking.integration.EmailServiceClient.EmailResponse;
import com.fnb.tracking.model.ChangeRequest;
import com.fnb.tracking.model.EmailNotification;
import com.fnb.tracking.model.Project;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.ChangeRequestRepository;
import com.fnb.tracking.repository.EmailNotificationRepository;
import com.fnb.tracking.repository.ProjectRepository;
import com.fnb.tracking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EmailNotificationService {
    
    private static final Logger logger = LoggerFactory.getLogger(EmailNotificationService.class);
    
    @Autowired
    private EmailNotificationRepository emailNotificationRepository;
    
    @Autowired
    private ProjectRepository projectRepository;
    
    @Autowired
    private ChangeRequestRepository changeRequestRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private EmailServiceClient emailServiceClient;
    
    @Autowired
    private com.fnb.tracking.service.NotificationService notificationService;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Transactional
    public List<EmailNotificationDTO> createSignOffEmails(Long projectId, Long changeRequestId, List<String> emails, Long initiatedByUserId) {
        logger.error("==========================================");
        logger.error("=== CREATE SIGN-OFF EMAILS CALLED ===");
        logger.error("Project ID: {}", projectId);
        logger.error("Change Request ID: {}", changeRequestId);
        logger.error("Emails: {}", emails);
        logger.error("Initiated By User ID: {}", initiatedByUserId);
        logger.error("==========================================");
        
        logger.info("=== CREATE SIGN-OFF EMAILS CALLED ===");
        logger.info("Project ID: {}, Change Request ID: {}, Emails: {}, Initiated By: {}", 
                projectId, changeRequestId, emails, initiatedByUserId);
        
        if (emails == null || emails.isEmpty()) {
            logger.error("ERROR: Email list is empty");
            throw new RuntimeException("Email list cannot be empty");
        }
        
        final Project project;
        final ChangeRequest changeRequest;
        final String projectName;
        final String projectIdentifier;
        final String loggedByName;
        
        logger.error("Looking up user with ID: {}", initiatedByUserId);
        User initiatedBy = userRepository.findById(initiatedByUserId).orElseThrow();
        logger.error("Found user: {}", initiatedBy.getFNumber());
        
        if (projectId != null) {
            project = projectRepository.findById(projectId).orElseThrow();
            changeRequest = null;
            projectName = project.getProjectName();
            projectIdentifier = project.getProjectId();
            loggedByName = project.getLoggedByName() != null ? project.getLoggedByName() : project.getLoggedBy().getFNumber();
        } else if (changeRequestId != null) {
            changeRequest = changeRequestRepository.findById(changeRequestId).orElseThrow();
            project = changeRequest.getProject();
            projectName = project.getProjectName();
            projectIdentifier = changeRequest.getChangeRequestId();
            loggedByName = changeRequest.getLoggedByName() != null ? changeRequest.getLoggedByName() : changeRequest.getLoggedBy().getFNumber();
        } else {
            throw new RuntimeException("Either projectId or changeRequestId must be provided");
        }
        
        // Check if there are existing notifications with pending status
        List<EmailNotification> existingNotifications;
        if (projectId != null) {
            existingNotifications = emailNotificationRepository.findByProjectId(projectId);
        } else {
            existingNotifications = emailNotificationRepository.findByChangeRequestId(changeRequestId);
        }
        
        // Check if there are any pending emails (PENDING or SENT status)
        boolean hasPending = existingNotifications.stream()
            .anyMatch(n -> n.getEmailStatus() == EmailNotification.EmailStatus.PENDING 
                        || n.getEmailStatus() == EmailNotification.EmailStatus.SENT);
        
        if (hasPending) {
            logger.error("Cannot re-initiate sign-off emails. There are pending emails for this {}.",
                    projectId != null ? "project" : "change request");
            throw new RuntimeException("Sign-off emails have already been sent and are pending. Please wait for responses.");
        }
        
        // Only allow if all emails failed or no existing notifications
        boolean allFailed = existingNotifications.isEmpty() || 
            existingNotifications.stream().allMatch(n -> n.getEmailStatus() == EmailNotification.EmailStatus.FAILED);
        
        if (!allFailed && !existingNotifications.isEmpty()) {
            logger.error("Cannot re-initiate sign-off emails. Some emails have already been responded to.");
            throw new RuntimeException("Cannot re-initiate sign-off emails. Some emails have already been responded to.");
        }
        
        // Clear existing notifications only if all failed or if we're allowed to proceed
        if (!existingNotifications.isEmpty()) {
            logger.info("Clearing {} existing failed notifications", existingNotifications.size());
            existingNotifications.forEach(emailNotificationRepository::delete);
        }
        
        // Generate unique approval request ID for this batch
        String approvalRequestId = generateApprovalRequestId(projectId, changeRequestId);
        logger.info("Generated Approval Request ID: {}", approvalRequestId);
        
        // Create email notifications
        List<EmailNotification> notifications = emails.stream()
                .filter(email -> email != null && !email.trim().isEmpty())
                .map(email -> email.trim().toLowerCase())
                .distinct()
                .map(email -> {
                    EmailNotification notification = new EmailNotification();
                    if (projectId != null) {
                        notification.setProject(project);
                    } else {
                        notification.setChangeRequest(changeRequest);
                    }
                    notification.setRecipientEmail(email);
                    notification.setEmailAddress(email); // Also set email_address for compatibility
                    notification.setEmailStatus(EmailNotification.EmailStatus.PENDING);
                    notification.setInitiatedBy(initiatedBy);
                    notification.setApprovalRequestId(approvalRequestId); // Set approval request ID
                    
                    // Set email metadata that we're sending
                    notification.setClientKey("project-tracking-system"); // From application.properties
                    notification.setEmailType("SIGN_OFF"); // This is a sign-off email
                    notification.setSubject("Sign-Off Required: " + projectName);
                    
                    // Build and set email body
                    String emailBody = buildApprovalEmailBodyForNotification(projectName, projectIdentifier, loggedByName);
                    notification.setBody(emailBody);
                    
                    return notification;
                })
                .collect(Collectors.toList());
        
        // Set sequence numbers
        for (int i = 0; i < notifications.size(); i++) {
            notifications.get(i).setSequenceNumber(i + 1);
        }
        
        logger.error("Saving {} email notifications to database...", notifications.size());
        notifications = emailNotificationRepository.saveAll(notifications);
        logger.error("Saved {} notifications successfully", notifications.size());
        
        // Create notification for admin about sign-off emails sent
        String entityType = projectId != null ? "project" : "change request";
        String entityId = projectId != null ? projectId.toString() : changeRequestId.toString();
        String notificationMessage = String.format(
            "Sign-off emails sent for %s %s (%s). %d reviewer(s) notified.",
            entityType, projectName, projectIdentifier, notifications.size()
        );
        notificationService.createNotification(
            initiatedBy.getId(),
            projectId,
            changeRequestId,
            "EMAIL_APPROVAL_SENT",
            notificationMessage
        );
        
        // Send all emails immediately (in parallel)
        if (!notifications.isEmpty()) {
            logger.info("=== SENDING ALL {} EMAILS ===", notifications.size());
            int successCount = 0;
            int failCount = 0;
            
            for (EmailNotification notification : notifications) {
                try {
                    logger.info("--- Sending email {}/{} ---", notification.getSequenceNumber(), notifications.size());
                    logger.info("Recipient: {}", notification.getRecipientEmail());
                    logger.info("Notification ID: {}", notification.getId());
                    logger.info("Approval Request ID: {}", notification.getApprovalRequestId());
                    
                    sendNextEmailInSequence(notification, projectName, projectIdentifier, loggedByName);
                    
                    // Refresh notification from database to get updated status
                    notification = emailNotificationRepository.findById(notification.getId()).orElse(notification);
                    if (notification.getEmailStatus() == EmailNotification.EmailStatus.SENT) {
                        successCount++;
                        logger.info("Email {} sent successfully (eid: {})", 
                            notification.getRecipientEmail(), 
                            notification.getEmailServiceId() != null ? notification.getEmailServiceId() : "N/A");
                    } else {
                        failCount++;
                        logger.error("Email {} failed to send (status: {})", 
                            notification.getRecipientEmail(), 
                            notification.getEmailStatus());
                    }
                } catch (Exception e) {
                    failCount++;
                    logger.error("=== EXCEPTION SENDING EMAIL TO {} ===", notification.getRecipientEmail());
                    logger.error("Exception type: {}", e.getClass().getName());
                    logger.error("Exception message: {}", e.getMessage());
                    logger.error("Stack trace:", e);
                    // Continue sending other emails even if one fails
                }
            }
            
            logger.info("=== EMAIL SENDING SUMMARY ===");
            logger.info("Total emails: {}", notifications.size());
            logger.info("Successfully sent: {}", successCount);
            logger.info("Failed: {}", failCount);
            logger.info("========================================");
        } else {
            logger.error("WARNING: No notifications to send!");
        }
        
        return notifications.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    @Transactional
    public void sendNextEmailInSequence(EmailNotification notification, String projectName, String projectIdentifier, String loggedByName) {
        logger.error("==========================================");
        logger.error("=== SEND EMAIL IN SEQUENCE START ===");
        logger.error("Notification ID: {}", notification.getId());
        logger.error("Current Status: {}", notification.getEmailStatus());
        logger.error("Recipient: {}", notification.getRecipientEmail());
        logger.error("Sequence Number: {}", notification.getSequenceNumber());
        logger.error("Project Name: {}", projectName);
        logger.error("Project ID: {}", projectIdentifier);
        logger.error("Logged By: {}", loggedByName);
        logger.error("==========================================");
        
        logger.info("=== SEND EMAIL IN SEQUENCE START ===");
        logger.info("Notification ID: {}", notification.getId());
        logger.info("Current Status: {}", notification.getEmailStatus());
        logger.info("Recipient: {}", notification.getRecipientEmail());
        logger.info("Sequence Number: {}", notification.getSequenceNumber());
        
        if (notification.getEmailStatus() != EmailNotification.EmailStatus.PENDING) {
            logger.warn("Email notification {} is not pending (status: {}), skipping", notification.getId(), notification.getEmailStatus());
            logger.info("=== SEND EMAIL IN SEQUENCE END (SKIPPED) ===");
            return;
        }
        
        logger.error("About to call email service client...");
        logger.info("Calling email service client to send email...");
        try {
            logger.error("Calling sendSignOffEmail with:");
            logger.error("  Recipient: {}", notification.getRecipientEmail());
            logger.error("  Project Name: {}", projectName);
            logger.error("  Project ID: {}", projectIdentifier);
            logger.error("  Logged By: {}", loggedByName);
            
            logger.error("Calling emailServiceClient.sendSignOffEmail() - this returns a Mono");
            String approvalRequestId = notification.getApprovalRequestId();
            if (approvalRequestId == null || approvalRequestId.isEmpty()) {
                approvalRequestId = generateApprovalRequestId(
                    notification.getProject() != null ? notification.getProject().getId() : null,
                    notification.getChangeRequest() != null ? notification.getChangeRequest().getId() : null
                );
                notification.setApprovalRequestId(approvalRequestId);
            }
            
            Mono<EmailResponse> emailResponseMono = emailServiceClient.sendApprovalEmail(
                    notification.getRecipientEmail(),
                    projectName,
                    projectIdentifier,
                    loggedByName,
                    approvalRequestId,
                    null // attachments - can be added later if needed
            );
            logger.error("Got Mono, now calling .block() with 30 second timeout...");
            
            EmailResponse response = emailResponseMono
                    .timeout(Duration.ofSeconds(30))
                    .doOnError(error -> {
                        logger.error("ERROR in Mono before block: {} - {}", error.getClass().getName(), error.getMessage(), error);
                    })
                    .block(); // Blocking call to send email with timeout
            
            logger.error("Successfully got response from .block()");
            
            logger.error("Email service client returned response");
            
            logger.error("==========================================");
            logger.error("=== EMAIL SERVICE RESPONSE IN SERVICE ===");
            logger.error("Response Success: {}", response.isSuccess());
            logger.error("Response Message: {}", response.getMessage());
            logger.error("Response Data: {}", response.getResponseData());
            logger.error("Email Service ID (eid): {}", response.getEid());
            logger.error("EID is null: {}", response.getEid() == null);
            logger.error("EID is empty: {}", response.getEid() != null && response.getEid().trim().isEmpty());
            logger.error("==========================================");
            
            logger.info("Email service client response received");
            logger.info("=== EMAIL SERVICE RESPONSE DETAILS ===");
            logger.info("Response Success: {}", response.isSuccess());
            logger.info("Response Message: {}", response.getMessage());
            logger.info("Response Data: {}", response.getResponseData());
            logger.info("Email Service ID (eid): {}", response.getEid());
            logger.info("========================================");
            
            if (response.isSuccess()) {
                notification.setEmailStatus(EmailNotification.EmailStatus.SENT);
                notification.setEmailSentAt(LocalDateTime.now());
                
                // Save email-service-id (eid) if present
                if (response.getEid() != null && !response.getEid().trim().isEmpty()) {
                    String eidValue = response.getEid().trim();
                    notification.setEmailServiceId(eidValue);
                    logger.error("=== SAVING EID TO DATABASE ===");
                    logger.error("Notification ID: {}", notification.getId());
                    logger.error("EID Value: {}", eidValue);
                    logger.error("==============================");
                    logger.info("Saved email-service-id (eid) to notification {}: {}", notification.getId(), eidValue);
                } else {
                    logger.error("=== EID IS NULL OR EMPTY ===");
                    logger.error("Cannot save eid - it's null or empty");
                    logger.error("Response.getEid(): {}", response.getEid());
                    logger.error("============================");
                    logger.warn("Email service response did not include eid (email-service-id)");
                }
                
                // Save other fields from EmailResponse object if available
                if (response.getClientKey() != null) {
                    notification.setClientKey(response.getClientKey());
                    logger.error("Saved clientKey from EmailResponse: {}", response.getClientKey());
                }
                if (response.getEmailType() != null) {
                    notification.setEmailType(response.getEmailType());
                    logger.error("Saved emailType from EmailResponse: {}", response.getEmailType());
                }
                if (response.getFromEmail() != null) {
                    notification.setFromEmail(response.getFromEmail());
                    logger.error("Saved fromEmail from EmailResponse: {}", response.getFromEmail());
                }
                if (response.getSubject() != null) {
                    notification.setSubject(response.getSubject());
                    logger.error("Saved subject from EmailResponse: {}", response.getSubject());
                }
                if (response.getBody() != null) {
                    notification.setBody(response.getBody());
                    logger.error("Saved body from EmailResponse (length: {})", response.getBody().length());
                }
                if (response.getReplyToEmail() != null) {
                    notification.setReplyToEmail(response.getReplyToEmail());
                    logger.error("Saved replyToEmail from EmailResponse: {}", response.getReplyToEmail());
                }
                
                // Extract and save additional fields from response data (fallback/backup)
                if (response.getResponseData() != null) {
                    notification.setResponseData(response.getResponseData());
                    
                    // Parse response data to extract additional fields
                    try {
                        Map<?, ?> responseMap = objectMapper.readValue(response.getResponseData(), Map.class);
                        
                        // Extract from records array if present
                        Object recordsObj = responseMap.get("records");
                        if (recordsObj != null && recordsObj instanceof List) {
                            List<?> records = (List<?>) recordsObj;
                            if (!records.isEmpty() && records.get(0) instanceof Map) {
                                Map<?, ?> firstRecord = (Map<?, ?>) records.get(0);
                                
                                // Extract eid if not already set - try both 'id' and 'eid' fields
                                if (notification.getEmailServiceId() == null || notification.getEmailServiceId().isEmpty()) {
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
                                    if (eidObj != null) {
                                        String eidValue = eidObj.toString();
                                        notification.setEmailServiceId(eidValue);
                                        logger.error("=== FALLBACK: EXTRACTED EID FROM RESPONSE DATA ===");
                                        logger.error("EID Value: {}", eidValue);
                                        logger.error("First Record Keys: {}", firstRecord.keySet());
                                        logger.error("==================================================");
                                        logger.info("Extracted and saved eid from records[0]: {}", eidValue);
                                    } else {
                                        logger.error("=== FALLBACK: EID NOT FOUND IN FIRST RECORD ===");
                                        logger.error("First Record Keys: {}", firstRecord.keySet());
                                        logger.error("==============================================");
                                    }
                                }
                                
                                // Extract and save other fields
                                Object clientKeyObj = firstRecord.get("clientKey");
                                if (clientKeyObj != null) {
                                    notification.setClientKey(clientKeyObj.toString());
                                    logger.info("Saved clientKey: {}", clientKeyObj);
                                }
                                
                                Object emailTypeObj = firstRecord.get("emailType");
                                if (emailTypeObj != null) {
                                    notification.setEmailType(emailTypeObj.toString());
                                    logger.info("Saved emailType: {}", emailTypeObj);
                                }
                                
                                Object fromEmailObj = firstRecord.get("fromEmail");
                                if (fromEmailObj != null) {
                                    notification.setFromEmail(fromEmailObj.toString());
                                    logger.info("Saved fromEmail: {}", fromEmailObj);
                                }
                                
                                // Note: toEmail from API response matches recipientEmail, so we don't need to save it separately
                                Object toEmailObj = firstRecord.get("toEmail");
                                if (toEmailObj != null) {
                                    logger.info("API response toEmail: {} (matches recipientEmail: {})", 
                                        toEmailObj, notification.getRecipientEmail());
                                }
                                
                                Object subjectObj = firstRecord.get("subject");
                                if (subjectObj != null) {
                                    notification.setSubject(subjectObj.toString());
                                    logger.info("Saved subject: {}", subjectObj);
                                }
                                
                                // Note: body might not be in the response, it's what we sent
                                // But we can save it if present
                                Object bodyObj = firstRecord.get("body");
                                if (bodyObj != null) {
                                    notification.setBody(bodyObj.toString());
                                    logger.info("Saved body from response");
                                }
                            }
                        }
                    } catch (Exception e) {
                        logger.warn("Failed to parse response data for additional fields: {}", e.getMessage());
                    }
                }
                
                notification = emailNotificationRepository.save(notification);
                
                logger.error("=== FINAL NOTIFICATION STATE AFTER SAVE (send-approval-message) ===");
                logger.error("Notification ID: {}", notification.getId());
                logger.error("Email Service ID (eid): {}", notification.getEmailServiceId());
                logger.error("Email Status: {}", notification.getEmailStatus());
                logger.error("Client Key: {}", notification.getClientKey());
                logger.error("Email Type: {}", notification.getEmailType());
                logger.error("From Email: {}", notification.getFromEmail());
                logger.error("Subject: {}", notification.getSubject());
                logger.error("Body: {} (length: {})", notification.getBody() != null ? "present" : "null", 
                    notification.getBody() != null ? notification.getBody().length() : 0);
                logger.error("Reply To Email: {}", notification.getReplyToEmail());
                logger.error("Response Data: {} (length: {})", notification.getResponseData() != null ? "present" : "null",
                    notification.getResponseData() != null ? notification.getResponseData().length() : 0);
                logger.error("================================================================");
                
                logger.info("Email notification {} updated to SENT status with eid: {}", 
                    notification.getId(), notification.getEmailServiceId());
                logger.info("Email sent successfully to: {}", notification.getRecipientEmail());
            } else {
                logger.error("Email service returned failure response");
                notification.setEmailStatus(EmailNotification.EmailStatus.FAILED);
                notification.setResponseData(response.getResponseData());
                emailNotificationRepository.save(notification);
                logger.error("Email notification {} marked as FAILED", notification.getId());
            }
        } catch (Exception e) {
            logger.error("==========================================");
            logger.error("=== EXCEPTION WHILE SENDING EMAIL ===");
            logger.error("Exception type: {}", e.getClass().getName());
            logger.error("Exception message: {}", e.getMessage());
            logger.error("==========================================");
            logger.error("Stack trace:", e);
            
            logger.error("=== EXCEPTION WHILE SENDING EMAIL ===");
            logger.error("Exception type: {}", e.getClass().getName());
            logger.error("Exception message: {}", e.getMessage());
            logger.error("Stack trace:", e);
            
            notification.setEmailStatus(EmailNotification.EmailStatus.FAILED);
            notification.setResponseData("Exception: " + e.getClass().getName() + " - " + e.getMessage());
            emailNotificationRepository.save(notification);
            logger.error("Email notification {} marked as FAILED due to exception", notification.getId());
            logger.error("Email notification {} marked as FAILED", notification.getId());
        }
        
        logger.info("=== SEND EMAIL IN SEQUENCE END ===");
    }
    
    @Transactional
    public void checkAndProcessEmailResponses() {
        logger.info("Checking email responses...");
        
        // Get all pending or sent notifications
        List<EmailNotification> pendingNotifications = emailNotificationRepository.findPendingNotifications();
        
        for (EmailNotification notification : pendingNotifications) {
            try {
                // Check if email has been responded to
                // Note: This is a placeholder - actual implementation depends on email service API
                // For now, we'll simulate checking by looking at the response data
                if (notification.getEmailStatus() == EmailNotification.EmailStatus.SENT) {
                    // In real implementation, check the email service API for response
                    // For now, we'll mark as responded after a delay (this should be replaced with actual API call)
                    // This is just a placeholder - you'll need to implement actual API integration
                }
            } catch (Exception e) {
                logger.error("Error checking email response for notification {}: {}", notification.getId(), e.getMessage());
            }
        }
    }
    
    @Transactional
    public void markEmailAsResponded(Long notificationId, String responseData) {
        EmailNotification notification = emailNotificationRepository.findById(notificationId).orElseThrow();
        notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
        notification.setEmailRespondedAt(LocalDateTime.now());
        notification.setResponseData(responseData);
        emailNotificationRepository.save(notification);
        
        logger.info("Email notification {} marked as responded", notificationId);
        
        // Send next email in sequence if available
        Long projectId = notification.getProject() != null ? notification.getProject().getId() : null;
        Long changeRequestId = notification.getChangeRequest() != null ? notification.getChangeRequest().getId() : null;
        
        if (projectId != null) {
            sendNextPendingEmail(projectId, null);
        } else if (changeRequestId != null) {
            sendNextPendingEmail(null, changeRequestId);
        }
    }
    
    private void sendNextPendingEmail(Long projectId, Long changeRequestId) {
        List<EmailNotification> pendingEmails;
        Project project = null;
        ChangeRequest changeRequest = null;
        String projectName;
        String projectIdentifier;
        String loggedByName;
        
        if (projectId != null) {
            pendingEmails = emailNotificationRepository.findByProjectIdAndStatus(projectId, EmailNotification.EmailStatus.PENDING);
            project = projectRepository.findById(projectId).orElseThrow();
            projectName = project.getProjectName();
            projectIdentifier = project.getProjectId();
            loggedByName = project.getLoggedByName() != null ? project.getLoggedByName() : project.getLoggedBy().getFNumber();
        } else {
            pendingEmails = emailNotificationRepository.findByChangeRequestIdAndStatus(changeRequestId, EmailNotification.EmailStatus.PENDING);
            changeRequest = changeRequestRepository.findById(changeRequestId).orElseThrow();
            project = changeRequest.getProject();
            projectName = project.getProjectName();
            projectIdentifier = changeRequest.getChangeRequestId();
            loggedByName = changeRequest.getLoggedByName() != null ? changeRequest.getLoggedByName() : changeRequest.getLoggedBy().getFNumber();
        }
        
        if (!pendingEmails.isEmpty()) {
            EmailNotification nextEmail = pendingEmails.get(0);
            sendNextEmailInSequence(nextEmail, projectName, projectIdentifier, loggedByName);
        }
    }
    
    public boolean isSignOffComplete(Long projectId, Long changeRequestId) {
        Long totalCount;
        Long respondedCount;
        
        if (projectId != null) {
            totalCount = emailNotificationRepository.countByProjectId(projectId);
            respondedCount = emailNotificationRepository.countRespondedByProjectId(projectId);
        } else {
            totalCount = emailNotificationRepository.countByChangeRequestId(changeRequestId);
            respondedCount = emailNotificationRepository.countRespondedByChangeRequestId(changeRequestId);
        }
        
        return totalCount > 0 && totalCount.equals(respondedCount);
    }
    
    public List<EmailNotificationDTO> getEmailNotifications(Long projectId, Long changeRequestId) {
        List<EmailNotification> notifications;
        if (projectId != null) {
            notifications = emailNotificationRepository.findByProjectIdOrderBySequence(projectId);
        } else {
            notifications = emailNotificationRepository.findByChangeRequestIdOrderBySequence(changeRequestId);
        }
        
        return notifications.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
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
    
    /**
     * Helper method to parse datetime string from email service API
     * Format: "yyyy-MM-dd HH:mm:ss" (e.g., "2026-02-02 13:30:49")
     */
    private LocalDateTime parseDateTime(String dateTimeStr) {
        if (dateTimeStr == null || dateTimeStr.trim().isEmpty()) {
            return null;
        }
        
        try {
            // Try the standard format first: "yyyy-MM-dd HH:mm:ss"
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            return LocalDateTime.parse(dateTimeStr.trim(), formatter);
        } catch (DateTimeParseException e) {
            try {
                // Try ISO format as fallback
                return LocalDateTime.parse(dateTimeStr.trim());
            } catch (DateTimeParseException e2) {
                logger.warn("Failed to parse datetime string '{}': {}", dateTimeStr, e2.getMessage());
                throw e2;
            }
        }
    }
    
    /**
     * Generate a unique approval request ID
     */
    private String generateApprovalRequestId(Long projectId, Long changeRequestId) {
        String prefix = projectId != null ? "PROJ-" : "CR-";
        String id = projectId != null ? projectId.toString() : changeRequestId.toString();
        String uuid = UUID.randomUUID().toString().substring(0, 8);
        return prefix + id + "-" + uuid;
    }
    
    private EmailNotificationDTO convertToDTO(EmailNotification notification) {
        EmailNotificationDTO dto = new EmailNotificationDTO();
        dto.setId(notification.getId());
        if (notification.getProject() != null) {
            dto.setProjectId(notification.getProject().getId());
        }
        if (notification.getChangeRequest() != null) {
            dto.setChangeRequestId(notification.getChangeRequest().getId());
        }
        dto.setRecipientEmail(notification.getRecipientEmail());
        dto.setEmailStatus(notification.getEmailStatus().name());
        dto.setEmailSentAt(notification.getEmailSentAt());
        dto.setEmailRespondedAt(notification.getEmailRespondedAt());
        dto.setResponseData(notification.getResponseData());
        dto.setSequenceNumber(notification.getSequenceNumber());
        dto.setInitiatedByFNumber(notification.getInitiatedBy() != null ? notification.getInitiatedBy().getFNumber() : null);
        dto.setApprovalRequestId(notification.getApprovalRequestId());
        dto.setEmailServiceId(notification.getEmailServiceId());
        dto.setReplyFromEmail(notification.getReplyFromEmail());
        dto.setDecision(notification.getDecision());
        dto.setDecisionReason(notification.getDecisionReason());
        dto.setAcknowledgedAt(notification.getAcknowledgedAt());
        dto.setCreatedAt(notification.getCreatedAt());
        dto.setUpdatedAt(notification.getUpdatedAt());
        return dto;
    }
    
    /**
     * Process fetched email responses and update notifications
     */
    @Transactional
    public void processFetchedResponses(List<Map<String, Object>> records) {
        logger.info("Processing {} fetched email responses", records.size());
        
        for (Map<String, Object> record : records) {
            try {
                // Log all keys to debug
                logger.info("Record keys: {}", record.keySet());
                logger.info("Full record: {}", record);
                
                // API returns 'eid' not 'id' - try both with case variations
                String eid = getStringValue(record, "eid", "id", "EID", "ID");
                String approvalRequestId = getStringValue(record, "approvalRequestId", "approvalRequestId");
                String toEmail = getStringValue(record, "toEmail", "toemail", "TOEMAIL");
                String replyFrom = getStringValue(record, "replyFrom", "replyfrom", "REPLYFROM");
                String decision = getStringValue(record, "decision", "DECISION");
                String remark = getStringValue(record, "remark", "REMARK");
                // API returns 'emailStatus' not 'status'
                String status = getStringValue(record, "emailStatus", "status", "EMAILSTATUS", "STATUS");
                
                logger.info("Processing response - EID: {}, ApprovalRequestId: {}, ToEmail: {}, ReplyFrom: {}, Decision: {}, Status: {}", 
                    eid, approvalRequestId, toEmail, replyFrom, decision, status);
                
                // Find notification by approvalRequestId and toEmail
                List<EmailNotification> notifications = emailNotificationRepository
                    .findByApprovalRequestIdAndRecipientEmail(approvalRequestId, toEmail);
                
                logger.error("Initial lookup by approvalRequestId '{}' and email '{}': found {} notifications", 
                    approvalRequestId, toEmail, notifications.size());
                
                // Fallback: If not found, try to find by eid (emailServiceId) - this is the most reliable
                if (notifications.isEmpty() && eid != null && !eid.isEmpty()) {
                    logger.error("No notification found by approvalRequestId and email, trying lookup by eid: {}", eid);
                    notifications = emailNotificationRepository.findByEmailServiceId(eid);
                    logger.error("Lookup by eid '{}': found {} notifications", eid, notifications.size());
                    
                    // If still not found, try case-insensitive and trimmed comparison
                    if (notifications.isEmpty()) {
                        logger.error("Trying case-insensitive eid lookup");
                        String eidLower = eid.trim().toLowerCase();
                        List<EmailNotification> allNotifications = emailNotificationRepository.findAll();
                        notifications = allNotifications.stream()
                            .filter(n -> n.getEmailServiceId() != null && 
                                n.getEmailServiceId().trim().toLowerCase().equals(eidLower))
                            .collect(java.util.stream.Collectors.toList());
                        logger.error("Case-insensitive eid lookup: found {} notifications", notifications.size());
                    }
                }
                
                // Another fallback: Try case-insensitive email lookup by approvalRequestId
                if (notifications.isEmpty() && approvalRequestId != null && !approvalRequestId.isEmpty() && toEmail != null && !toEmail.isEmpty()) {
                    logger.error("No notification found by eid either, trying case-insensitive email lookup by approvalRequestId: {}", approvalRequestId);
                    // Try to find by approvalRequestId with case-insensitive email
                    List<EmailNotification> allByApproval = emailNotificationRepository
                        .findByApprovalRequestId(approvalRequestId);
                    logger.error("Found {} notifications with approvalRequestId: {}", allByApproval.size(), approvalRequestId);
                    notifications = allByApproval.stream()
                        .filter(n -> {
                            boolean matches = n.getRecipientEmail() != null && 
                                n.getRecipientEmail().equalsIgnoreCase(toEmail);
                            if (!matches && n.getRecipientEmail() != null) {
                                logger.error("Email mismatch - DB: '{}' vs API: '{}'", n.getRecipientEmail(), toEmail);
                            }
                            return matches;
                        })
                        .collect(java.util.stream.Collectors.toList());
                    logger.error("After email filter: {} notifications match", notifications.size());
                }
                
                // Fallback: Find by email and eid together
                if (notifications.isEmpty() && toEmail != null && !toEmail.isEmpty() && eid != null && !eid.isEmpty()) {
                    logger.error("Trying lookup by email and eid together: email={}, eid={}", toEmail, eid);
                    notifications = emailNotificationRepository.findByRecipientEmailAndEmailServiceId(toEmail, eid);
                    if (notifications.isEmpty()) {
                        // Try case-insensitive
                        List<EmailNotification> allByEmail = emailNotificationRepository.findByRecipientEmailOrderByCreatedAtDesc(toEmail);
                        notifications = allByEmail.stream()
                            .filter(n -> eid.equals(n.getEmailServiceId()))
                            .collect(java.util.stream.Collectors.toList());
                    }
                    logger.error("Found {} notifications by email and eid", notifications.size());
                }
                
                // Final fallback: Find by email only (most recent without response)
                if (notifications.isEmpty() && toEmail != null && !toEmail.isEmpty()) {
                    logger.error("Trying final fallback: find by email only (most recent): {}", toEmail);
                    List<EmailNotification> allByEmail = emailNotificationRepository.findByRecipientEmailOrderByCreatedAtDesc(toEmail);
                    logger.error("Found {} total notifications by email", allByEmail.size());
                    
                    if (!allByEmail.isEmpty()) {
                        // Try to match by eid if available
                        if (eid != null && !eid.isEmpty()) {
                            notifications = allByEmail.stream()
                                .filter(n -> eid.equals(n.getEmailServiceId()))
                                .collect(java.util.stream.Collectors.toList());
                            logger.error("After eid filter: {} notifications match", notifications.size());
                        }
                        // If still empty, use the most recent one that doesn't have a decision yet
                        if (notifications.isEmpty()) {
                            notifications = allByEmail.stream()
                                .filter(n -> n.getDecision() == null || n.getDecision().isEmpty())
                                .limit(1)
                                .collect(java.util.stream.Collectors.toList());
                            if (notifications.isEmpty() && !allByEmail.isEmpty()) {
                                // Use most recent one anyway
                                notifications = List.of(allByEmail.get(0));
                            }
                            logger.error("Using notification: ID={}, ApprovalRequestId={}, EmailServiceId={}", 
                                notifications.isEmpty() ? "NONE" : notifications.get(0).getId(),
                                notifications.isEmpty() ? "NONE" : notifications.get(0).getApprovalRequestId(),
                                notifications.isEmpty() ? "NONE" : notifications.get(0).getEmailServiceId());
                        }
                    }
                }
                
                if (notifications.isEmpty()) {
                    logger.error("=== NO NOTIFICATION FOUND ===");
                    logger.error("ApprovalRequestId: {}", approvalRequestId);
                    logger.error("ToEmail: {}", toEmail);
                    logger.error("EID: {}", eid);
                    logger.error("ReplyFrom: {}", replyFrom);
                    logger.error("Decision: {}", decision);
                    logger.error("Status: {}", status);
                    logger.error("Skipping this record");
                    logger.error("=================================");
                    continue;
                }
                
                EmailNotification notification = notifications.get(0);
                
                logger.error("=== PROCESSING FETCHED RESPONSE ===");
                logger.error("Found notification ID: {}", notification.getId());
                logger.error("EID: {}", eid);
                logger.error("ApprovalRequestId: {}", approvalRequestId);
                logger.error("ToEmail: {}", toEmail);
                logger.error("ReplyFrom: {}", replyFrom);
                logger.error("Decision: {}", decision);
                logger.error("Remark: {}", remark);
                logger.error("Status: {}", status);
                logger.error("==================================");
                
                // Extract timestamp fields
                String acknowledgedMessageAt = getStringValue(record, "acknowledgedMessageAt", "acknowledgedmessageat", "ACKNOWLEDGEDMESSAGEAT");
                String dateCreated = getStringValue(record, "dateCreated", "datecreated", "DATECREATED");
                
                // Update notification with response data
                notification.setEmailServiceId(eid);
                
                // Set replyFrom to both replyFromEmail and replyToEmail (API uses replyFrom)
                if (replyFrom != null && !replyFrom.isEmpty()) {
                    notification.setReplyFromEmail(replyFrom);
                    notification.setReplyToEmail(replyFrom); // Also set replyToEmail
                    logger.error("Set replyFromEmail and replyToEmail: {}", replyFrom);
                }
                
                // Set decision and decision reason
                if (decision != null && !decision.isEmpty()) {
                    notification.setDecision(decision);
                    logger.error("Set decision: {}", decision);
                }
                if (remark != null && !remark.isEmpty()) {
                    notification.setDecisionReason(remark);
                    logger.error("Set decisionReason: {}", remark);
                }
                
                // Parse and set acknowledged_at timestamp
                if (acknowledgedMessageAt != null && !acknowledgedMessageAt.isEmpty()) {
                    try {
                        LocalDateTime acknowledgedAt = parseDateTime(acknowledgedMessageAt);
                        notification.setAcknowledgedAt(acknowledgedAt);
                        logger.error("Set acknowledgedAt: {}", acknowledgedAt);
                    } catch (Exception e) {
                        logger.warn("Failed to parse acknowledgedMessageAt '{}': {}", acknowledgedMessageAt, e.getMessage());
                    }
                }
                
                // Parse and set email_sent_at from dateCreated if not already set
                if (dateCreated != null && !dateCreated.isEmpty() && notification.getEmailSentAt() == null) {
                    try {
                        LocalDateTime sentAt = parseDateTime(dateCreated);
                        notification.setEmailSentAt(sentAt);
                        logger.error("Set emailSentAt from dateCreated: {}", sentAt);
                    } catch (Exception e) {
                        logger.warn("Failed to parse dateCreated '{}': {}", dateCreated, e.getMessage());
                    }
                }
                
                // Update additional fields from API response
                String emailType = getStringValue(record, "emailType", "emailtype", "EMAILTYPE");
                String fromEmail = getStringValue(record, "fromEmail", "fromemail", "FROMEMAIL");
                String subject = getStringValue(record, "subject", "SUBJECT");
                String body = getStringValue(record, "body", "BODY");
                String clientKey = getStringValue(record, "clientKey", "clientkey", "CLIENTKEY");
                
                logger.error("=== EXTRACTED FIELDS FROM FETCH-MESSAGES RESPONSE ===");
                logger.error("EmailType: {}", emailType);
                logger.error("FromEmail: {}", fromEmail);
                logger.error("Subject: {}", subject);
                logger.error("Body: {} (length: {})", body != null ? "present" : "null", body != null ? body.length() : 0);
                logger.error("ClientKey: {}", clientKey);
                logger.error("AcknowledgedMessageAt: {}", acknowledgedMessageAt);
                logger.error("DateCreated: {}", dateCreated);
                logger.error("=====================================================");
                
                if (emailType != null) {
                    notification.setEmailType(emailType);
                    logger.error("Set emailType: {}", emailType);
                }
                if (fromEmail != null) {
                    notification.setFromEmail(fromEmail);
                    logger.error("Set fromEmail: {}", fromEmail);
                }
                if (subject != null) {
                    notification.setSubject(subject);
                    logger.error("Set subject: {}", subject);
                }
                if (body != null) {
                    notification.setBody(body);
                    logger.error("Set body (length: {})", body.length());
                }
                if (clientKey != null) {
                    notification.setClientKey(clientKey);
                    logger.error("Set clientKey: {}", clientKey);
                }
                
                // Check if replyFrom differs from toEmail
                if (replyFrom != null && !replyFrom.equalsIgnoreCase(toEmail)) {
                    logger.info("Reply from different email! ToEmail: {}, ReplyFrom: {}", toEmail, replyFrom);
                }
                
                // Update status based on email service status and decision
                // Status values: UNPROCESSED, PROCESSED, SENT, FAILED, PENDING
                // If there's a decision (APPROVED/REJECTED) or status is PROCESSED, mark as RESPONDED
                if (decision != null && !decision.isEmpty()) {
                    // There's a decision, so email was responded to
                    notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
                    if (notification.getEmailRespondedAt() == null) {
                        notification.setEmailRespondedAt(LocalDateTime.now());
                    }
                    logger.error("Marked notification {} as RESPONDED (decision: {})", notification.getId(), decision);
                } else if ("PROCESSED".equalsIgnoreCase(status)) {
                    // Status is PROCESSED but no decision yet
                    notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
                    if (notification.getEmailRespondedAt() == null) {
                        notification.setEmailRespondedAt(LocalDateTime.now());
                    }
                    logger.error("Marked notification {} as RESPONDED (status: PROCESSED)", notification.getId());
                } else if ("SENT".equalsIgnoreCase(status) && notification.getEmailStatus() == EmailNotification.EmailStatus.PENDING) {
                    // Status is SENT, update from PENDING to SENT
                    notification.setEmailStatus(EmailNotification.EmailStatus.SENT);
                    if (notification.getEmailSentAt() == null) {
                        notification.setEmailSentAt(LocalDateTime.now());
                    }
                    logger.error("Marked notification {} as SENT", notification.getId());
                } else if ("FAILED".equalsIgnoreCase(status)) {
                    notification.setEmailStatus(EmailNotification.EmailStatus.FAILED);
                    logger.error("Marked notification {} as FAILED", notification.getId());
                }
                
                // Save response data as JSON
                try {
                    String responseJson = objectMapper.writeValueAsString(record);
                    notification.setResponseData(responseJson);
                } catch (Exception e) {
                    logger.warn("Failed to serialize response data: {}", e.getMessage());
                    notification.setResponseData(record.toString());
                }
                
                notification = emailNotificationRepository.save(notification);
                
                logger.error("=== FINAL NOTIFICATION STATE AFTER FETCH-MESSAGES UPDATE ===");
                logger.error("Notification ID: {}", notification.getId());
                logger.error("Email Service ID (eid): {}", notification.getEmailServiceId());
                logger.error("Email Status: {}", notification.getEmailStatus());
                logger.error("Client Key: {}", notification.getClientKey());
                logger.error("Email Type: {}", notification.getEmailType());
                logger.error("From Email: {}", notification.getFromEmail());
                logger.error("Subject: {}", notification.getSubject());
                logger.error("Body: {} (length: {})", notification.getBody() != null ? "present" : "null", 
                    notification.getBody() != null ? notification.getBody().length() : 0);
                logger.error("Reply From Email: {}", notification.getReplyFromEmail());
                logger.error("Reply To Email: {}", notification.getReplyToEmail());
                logger.error("Decision: {}", notification.getDecision());
                logger.error("Decision Reason: {}", notification.getDecisionReason());
                logger.error("Acknowledged At: {}", notification.getAcknowledgedAt());
                logger.error("Email Sent At: {}", notification.getEmailSentAt());
                logger.error("Email Responded At: {}", notification.getEmailRespondedAt());
                logger.error("=============================================================");
                
                logger.info("Updated notification {} with response data", notification.getId());
                
                // Create notification when email is responded to
                Long projectId = notification.getProject() != null ? notification.getProject().getId() : null;
                Long changeRequestId = notification.getChangeRequest() != null ? notification.getChangeRequest().getId() : null;
                String projectName = notification.getProject() != null ? notification.getProject().getProjectName() : 
                    (notification.getChangeRequest() != null ? notification.getChangeRequest().getProject().getProjectName() : "Unknown");
                String entityType = projectId != null ? "project" : "change request";
                String entityId = projectId != null ? 
                    notification.getProject().getProjectId() : 
                    notification.getChangeRequest().getChangeRequestId();
                
                String decisionText = "APPROVED".equalsIgnoreCase(decision) ? "approved" : 
                    "REJECTED".equalsIgnoreCase(decision) ? "rejected" : "responded";
                String notificationMessage = String.format(
                    "Email approval %s for %s %s (%s) by %s",
                    decisionText, entityType, projectName, entityId,
                    replyFrom != null ? replyFrom : toEmail
                );
                
                // Notify the admin who initiated the sign-off
                notificationService.createNotification(
                    notification.getInitiatedBy().getId(),
                    projectId,
                    changeRequestId,
                    "EMAIL_APPROVAL_RESPONDED",
                    notificationMessage
                );
                
                // Check if all emails are now responded - if so, create completion notification
                boolean allComplete = isSignOffComplete(projectId, changeRequestId);
                if (allComplete) {
                    String completionMessage = String.format(
                        "All sign-off approvals completed for %s %s (%s). Status can now be updated.",
                        entityType, projectName, entityId
                    );
                    notificationService.createNotification(
                        notification.getInitiatedBy().getId(),
                        projectId,
                        changeRequestId,
                        "EMAIL_APPROVAL_COMPLETE",
                        completionMessage
                    );
                }
                
                // Note: All emails are sent immediately, so no need to trigger next email here
                
            } catch (Exception e) {
                logger.error("Error processing fetched response: {}", e.getMessage(), e);
            }
        }
    }
    
    /**
     * Acknowledge a message by its eid
     */
    @Transactional
    public void acknowledgeMessage(String eid) {
        logger.info("Acknowledging message with EID: {}", eid);
        
        // Find notification by emailServiceId
        List<EmailNotification> notifications = emailNotificationRepository.findByEmailServiceId(eid);
        
        if (notifications.isEmpty()) {
            logger.warn("No notification found for EID: {}", eid);
            return;
        }
        
        EmailNotification notification = notifications.get(0);
        notification.setAcknowledgedAt(LocalDateTime.now());
        emailNotificationRepository.save(notification);
        logger.info("Acknowledged notification {} with EID: {}", notification.getId(), eid);
    }
    
    /**
     * Send notification email to admin when a user logs a new project
     */
    public void sendNewProjectNotificationToAdmin(Project project, User loggedByUser) {
        try {
            // Find all admin users
            List<User> admins = userRepository.findAll().stream()
                    .filter(u -> u.getRole() == User.Role.ADMIN && u.getIsActive())
                    .collect(Collectors.toList());
            
            if (admins.isEmpty()) {
                logger.warn("No admin users found to send new project notification");
                return;
            }
            
            String subject = "New Project Logged: " + project.getProjectName();
            String body = buildNewProjectEmailBody(project, loggedByUser);
            
            // Send email to all admins
            for (User admin : admins) {
                // Try to get admin email from user data or use a default
                // For now, we'll need to add email field to User or use a different approach
                // Assuming admin email can be derived or stored somewhere
                String adminEmail = getAdminEmail(admin);
                if (adminEmail != null && !adminEmail.isEmpty()) {
                    emailServiceClient.sendNotificationEmail(adminEmail, subject, body, null)
                            .timeout(Duration.ofSeconds(30))
                            .subscribe(
                                    response -> {
                                        if (response.isSuccess()) {
                                            logger.info("New project notification sent to admin: {}", adminEmail);
                                        } else {
                                            logger.error("Failed to send new project notification to admin: {}", adminEmail);
                                        }
                                    },
                                    error -> logger.error("Error sending new project notification to admin: {}", error.getMessage())
                            );
                }
            }
        } catch (Exception e) {
            logger.error("Error sending new project notification to admin: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Send notification email to user when admin updates their project
     */
    public void sendProjectUpdateNotificationToUser(Project project, User adminUser, String updateDetails) {
        logger.info("=== SEND PROJECT UPDATE NOTIFICATION TO USER ===");
        logger.info("Project ID: {}", project.getId());
        logger.info("Project Name: {}", project.getProjectName());
        logger.info("Admin User: {}", adminUser.getFNumber());
        logger.info("Update Details: {}", updateDetails);
        
        try {
            // First try project's notification email, then user's email
            String userEmail = project.getNotificationEmail();
            logger.info("Project notification email: {}", userEmail);
            
            if (userEmail == null || userEmail.trim().isEmpty()) {
                User loggedByUser = project.getLoggedBy();
                logger.info("Logged by user: {}", loggedByUser != null ? loggedByUser.getFNumber() : "null");
                userEmail = getUserEmail(loggedByUser);
                logger.info("Email from getUserEmail: {}", userEmail);
            }
            
            if (userEmail == null || userEmail.trim().isEmpty()) {
                logger.warn("=== NO EMAIL FOUND FOR PROJECT NOTIFICATION ===");
                logger.warn("Project ID: {}", project.getProjectId());
                logger.warn("Cannot send project update notification - no email address available");
                return;
            }
            
            String subject = "Project Update: " + project.getProjectName();
            String body = buildProjectUpdateEmailBody(project, adminUser, updateDetails);
            
            logger.info("Sending project update email to: {}", userEmail);
            logger.info("Subject: {}", subject);
            logger.info("Body length: {} characters", body.length());
            
            // Use blocking call to ensure email is sent before continuing
            EmailResponse response = emailServiceClient.sendNotificationEmail(userEmail, subject, body, null)
                    .timeout(Duration.ofSeconds(30))
                    .block();
            
            if (response != null && response.isSuccess()) {
                logger.info("=== PROJECT UPDATE NOTIFICATION SENT SUCCESSFULLY ===");
                logger.info("Recipient: {}", userEmail);
                if (response.getEid() != null) {
                    logger.info("Email Service ID (eid): {}", response.getEid());
                }
            } else {
                logger.error("=== PROJECT UPDATE NOTIFICATION FAILED ===");
                logger.error("Recipient: {}", userEmail);
                logger.error("Response: {}", response != null ? response.getMessage() : "null");
                if (response != null && response.getResponseData() != null) {
                    logger.error("Response Data: {}", response.getResponseData());
                }
            }
        } catch (Exception e) {
            logger.error("=== ERROR SENDING PROJECT UPDATE NOTIFICATION ===");
            logger.error("Project ID: {}", project.getId());
            logger.error("Exception type: {}", e.getClass().getName());
            logger.error("Exception message: {}", e.getMessage());
            logger.error("Stack trace:", e);
        }
    }
    
    /**
     * Send thank you email to all approvers when project is approved
     * Sends to all emails that were entered in the sign-off modal (not just approved ones)
     */
    public void sendThankYouEmailToApprovers(Long projectId) {
        logger.info("=== SEND THANK YOU EMAILS TO APPROVERS ===");
        logger.info("Project ID: {}", projectId);
        
        try {
            // Get ALL email notifications for this project (all emails entered in sign-off modal)
            List<EmailNotification> allNotifications = emailNotificationRepository.findByProjectId(projectId);
            logger.info("Found {} total email notifications for project", allNotifications.size());
            
            if (allNotifications.isEmpty()) {
                logger.warn("No email notifications found for project ID: {}", projectId);
                return;
            }
            
            Project project = projectRepository.findById(projectId).orElse(null);
            if (project == null) {
                logger.error("Project not found for ID: {}", projectId);
                return;
            }
            
            String subject = "Thank You - Project Approved: " + project.getProjectName();
            String body = buildThankYouEmailBody(project);
            
            logger.info("Sending thank you emails to all approvers...");
            logger.info("Subject: {}", subject);
            
            // Send thank you email to each email that was entered in sign-off modal
            int successCount = 0;
            int failCount = 0;
            
            for (EmailNotification notification : allNotifications) {
                // Use replyFromEmail if available (the email that actually responded)
                // Otherwise use recipientEmail (the email that was entered in sign-off)
                String approverEmail = notification.getReplyFromEmail() != null 
                        ? notification.getReplyFromEmail() 
                        : notification.getRecipientEmail();
                
                logger.info("Sending thank you email to: {} (from notification ID: {})", approverEmail, notification.getId());
                
                try {
                    // Use blocking call to ensure emails are sent
                    EmailResponse response = emailServiceClient.sendNotificationEmail(approverEmail, subject, body, null)
                            .timeout(Duration.ofSeconds(30))
                            .block();
                    
                    if (response != null && response.isSuccess()) {
                        logger.info("Thank you email sent successfully to: {}", approverEmail);
                        if (response.getEid() != null) {
                            logger.info("Email Service ID (eid): {}", response.getEid());
                        }
                        successCount++;
                    } else {
                        logger.error("Failed to send thank you email to: {}", approverEmail);
                        logger.error("Response: {}", response != null ? response.getMessage() : "null");
                        failCount++;
                    }
                } catch (Exception e) {
                    logger.error("Exception sending thank you email to {}: {}", approverEmail, e.getMessage(), e);
                    failCount++;
                }
            }
            
            logger.info("=== THANK YOU EMAILS SUMMARY ===");
            logger.info("Total emails: {}", allNotifications.size());
            logger.info("Successfully sent: {}", successCount);
            logger.info("Failed: {}", failCount);
            
        } catch (Exception e) {
            logger.error("=== ERROR SENDING THANK YOU EMAILS ===");
            logger.error("Project ID: {}", projectId);
            logger.error("Exception: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Build approval email body for sign-off requests
     */
    private String buildApprovalEmailBodyForNotification(String projectName, String projectIdentifier, String loggedByName) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Reviewer,\n\n");
        body.append("You are requested to sign off on the following project:\n\n");
        body.append("Project Name: ").append(projectName).append("\n");
        body.append("Project ID: ").append(projectIdentifier).append("\n");
        body.append("Logged By: ").append(loggedByName).append("\n\n");
        body.append("Please review the project details and provide your approval or rejection.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    private String buildNewProjectEmailBody(Project project, User loggedByUser) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Admin,\n\n");
        body.append("A new project has been logged in the system:\n\n");
        body.append("Project Name: ").append(project.getProjectName()).append("\n");
        body.append("Project ID: ").append(project.getProjectId()).append("\n");
        body.append("Department: ").append(project.getDepartment() != null ? project.getDepartment() : "N/A").append("\n");
        body.append("Branch: ").append(project.getBranch() != null ? project.getBranch() : "N/A").append("\n");
        body.append("Priority: ").append(project.getPriorityLevel() != null ? project.getPriorityLevel() : "N/A").append("\n");
        body.append("Logged By: ").append(project.getLoggedByName() != null ? project.getLoggedByName() : loggedByUser.getFNumber()).append("\n");
        if (project.getDescription() != null && !project.getDescription().isEmpty()) {
            body.append("\nDescription:\n").append(project.getDescription()).append("\n");
        }
        body.append("\nPlease review the project details in the system.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    private String buildProjectUpdateEmailBody(Project project, User adminUser, String updateDetails) {
        StringBuilder body = new StringBuilder();
        body.append("Dear ").append(project.getLoggedByName() != null ? project.getLoggedByName() : project.getLoggedBy().getFNumber()).append(",\n\n");
        body.append("Your project has been updated by an administrator:\n\n");
        body.append("Project Name: ").append(project.getProjectName()).append("\n");
        body.append("Project ID: ").append(project.getProjectId()).append("\n");
        body.append("Current Status: ").append(project.getStatus()).append("\n");
        body.append("Updated By: ").append(adminUser.getFNumber()).append("\n");
        if (updateDetails != null && !updateDetails.isEmpty()) {
            body.append("\nUpdate Details:\n").append(updateDetails).append("\n");
        }
        body.append("\nPlease check the project details in the system for more information.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    private String buildThankYouEmailBody(Project project) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Approver,\n\n");
        body.append("Thank you for approving the following project:\n\n");
        body.append("Project Name: ").append(project.getProjectName()).append("\n");
        body.append("Project ID: ").append(project.getProjectId()).append("\n");
        body.append("Status: ").append(project.getStatus()).append("\n");
        body.append("\nYour approval has been recorded and the project is now proceeding to the next stage.\n\n");
        body.append("We appreciate your time and feedback.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    /**
     * Get admin email - use stored email or derive from F-number
     */
    private String getAdminEmail(User admin) {
        // First try stored email
        if (admin.getEmail() != null && !admin.getEmail().trim().isEmpty()) {
            return admin.getEmail().trim();
        }
        // Fallback to F-number pattern
        if (admin.getFNumber() != null && !admin.getFNumber().isEmpty()) {
            return admin.getFNumber().toLowerCase() + "@firstnationalbank.com.gh";
        }
        return null;
    }
    
    /**
     * Get user email - use stored email or derive from F-number
     */
    private String getUserEmail(User user) {
        // First try stored email
        if (user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
            return user.getEmail().trim();
        }
        // Fallback to F-number pattern
        if (user.getFNumber() != null && !user.getFNumber().isEmpty()) {
            return user.getFNumber().toLowerCase() + "@firstnationalbank.com.gh";
        }
        return null;
    }
}

