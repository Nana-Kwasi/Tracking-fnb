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
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EmailNotificationService {
    
    private static final Logger logger = LoggerFactory.getLogger(EmailNotificationService.class);
    
    /**
     * Helper class to hold email sending result
     */
    private static class EmailSendResult {
        final EmailNotification notification;
        final EmailResponse response;
        final Throwable error;
        
        EmailSendResult(EmailNotification notification, EmailResponse response, Throwable error) {
            this.notification = notification;
            this.response = response;
            this.error = error;
        }
    }
    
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
    
    @Autowired
    @org.springframework.context.annotation.Lazy
    private com.fnb.tracking.service.ProjectService projectService;
    
    @Autowired
    @org.springframework.context.annotation.Lazy
    private com.fnb.tracking.service.ChangeRequestService changeRequestService;
    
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
        
        // Create a final copy of notifications list for use in lambda
        final List<EmailNotification> savedNotifications = new java.util.ArrayList<>(notifications);
        final int totalNotifications = savedNotifications.size();
        
        // Create notification for admin about sign-off emails sent
        String entityType = projectId != null ? "project" : "change request";
        String entityId = projectId != null ? projectId.toString() : changeRequestId.toString();
        String notificationMessage = String.format(
            "Sign-off emails sent for %s %s (%s). %d reviewer(s) notified.",
            entityType, projectName, projectIdentifier, totalNotifications
        );
        notificationService.createNotification(
            initiatedBy.getId(),
            projectId,
            changeRequestId,
            "EMAIL_APPROVAL_SENT",
            notificationMessage
        );
        
        // Send all emails immediately (in parallel)
        if (!savedNotifications.isEmpty()) {
            logger.info("=== SENDING ALL {} EMAILS IN PARALLEL ===", totalNotifications);
            
            // Prepare all email sending operations in parallel
            List<Mono<EmailSendResult>> emailMonos = savedNotifications.stream()
                .map(notification -> {
                    logger.info("--- Preparing email {}/{} for parallel send ---", 
                        notification.getSequenceNumber(), totalNotifications);
                    logger.info("Recipient: {}", notification.getRecipientEmail());
                    logger.info("Notification ID: {}", notification.getId());
                    logger.info("Approval Request ID: {}", notification.getApprovalRequestId());
                    
                    String finalApprovalRequestId = notification.getApprovalRequestId();
                    if (finalApprovalRequestId == null || finalApprovalRequestId.isEmpty()) {
                        finalApprovalRequestId = generateApprovalRequestId(
                            notification.getProject() != null ? notification.getProject().getId() : null,
                            notification.getChangeRequest() != null ? notification.getChangeRequest().getId() : null
                        );
                        notification.setApprovalRequestId(finalApprovalRequestId);
                    }
                    
                    final String approvalRequestIdToUse = finalApprovalRequestId;
                    
                    // Create the email sending Mono
                    Mono<EmailResponse> emailResponseMono = emailServiceClient.sendApprovalEmail(
                        notification.getRecipientEmail(),
                        projectName,
                        projectIdentifier,
                        loggedByName,
                        approvalRequestIdToUse,
                        null // attachments - can be added later if needed
                    ).timeout(Duration.ofSeconds(30));
                    
                    // Map the response to include the notification for updating
                    return emailResponseMono
                        .map(response -> new EmailSendResult(notification, response, null))
                        .onErrorResume(error -> {
                            logger.error("=== EXCEPTION SENDING EMAIL TO {} ===", notification.getRecipientEmail());
                            logger.error("Exception type: {}", error.getClass().getName());
                            logger.error("Exception message: {}", error.getMessage());
                            return Mono.just(new EmailSendResult(notification, null, error));
                        });
                })
                .collect(Collectors.toList());
            
            // Wait for all emails to complete (in parallel)
            try {
                logger.info("Waiting for all {} emails to complete in parallel...", emailMonos.size());
                
                // Use Flux.merge to execute all Monos in parallel and collect results
                List<EmailSendResult> results = Flux.merge(emailMonos)
                    .collectList()
                    .timeout(Duration.ofSeconds(60))
                    .block(Duration.ofSeconds(65));
                
                // Process results and update notifications
                int successCount = 0;
                int failCount = 0;
                
                for (EmailSendResult result : results) {
                    EmailNotification notification = result.notification;
                    try {
                        if (result.response != null && result.response.isSuccess()) {
                            notification.setEmailStatus(EmailNotification.EmailStatus.SENT);
                            notification.setEmailSentAt(LocalDateTime.now());
                            
                            // Save email-service-id (eid) and other fields if present
                            if (result.response.getEid() != null && !result.response.getEid().trim().isEmpty()) {
                                notification.setEmailServiceId(result.response.getEid().trim());
                            }
                            if (result.response.getClientKey() != null) {
                                notification.setClientKey(result.response.getClientKey());
                            }
                            if (result.response.getEmailType() != null) {
                                notification.setEmailType(result.response.getEmailType());
                            }
                            if (result.response.getFromEmail() != null) {
                                notification.setFromEmail(result.response.getFromEmail());
                            }
                            if (result.response.getSubject() != null) {
                                notification.setSubject(result.response.getSubject());
                            }
                            if (result.response.getBody() != null) {
                                notification.setBody(result.response.getBody());
                            }
                            if (result.response.getReplyToEmail() != null) {
                                notification.setReplyToEmail(result.response.getReplyToEmail());
                            }
                            if (result.response.getResponseData() != null) {
                                notification.setResponseData(result.response.getResponseData());
                            }
                            
                            emailNotificationRepository.save(notification);
                            successCount++;
                            logger.info("Email {} sent successfully (eid: {})", 
                                notification.getRecipientEmail(), 
                                notification.getEmailServiceId() != null ? notification.getEmailServiceId() : "N/A");
                        } else {
                            notification.setEmailStatus(EmailNotification.EmailStatus.FAILED);
                            emailNotificationRepository.save(notification);
                            failCount++;
                            logger.error("Email {} failed to send", notification.getRecipientEmail());
                            if (result.error != null) {
                                logger.error("Error: {}", result.error.getMessage());
                            }
                        }
                    } catch (Exception e) {
                        failCount++;
                        logger.error("Error updating notification {} after send: {}", 
                            notification.getId(), e.getMessage(), e);
                    }
                }
                
                logger.info("=== EMAIL SENDING SUMMARY ===");
                logger.info("Total emails: {}", totalNotifications);
                logger.info("Successfully sent: {}", successCount);
                logger.info("Failed: {}", failCount);
                logger.info("========================================");
            } catch (Exception e) {
                logger.error("=== ERROR WAITING FOR PARALLEL EMAIL SENDING ===");
                logger.error("Exception: {}", e.getMessage(), e);
                // Mark all as failed if we can't complete
                for (EmailNotification notification : savedNotifications) {
                    if (notification.getEmailStatus() == EmailNotification.EmailStatus.PENDING) {
                        notification.setEmailStatus(EmailNotification.EmailStatus.FAILED);
                        emailNotificationRepository.save(notification);
                    }
                }
            }
        } else {
            logger.error("WARNING: No notifications to send!");
        }
        
        // Refresh notifications from database to get latest status
        List<EmailNotification> refreshedNotifications = notifications.stream()
            .map(n -> emailNotificationRepository.findById(n.getId()).orElse(n))
            .collect(Collectors.toList());
        
        return refreshedNotifications.stream()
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
            logger.info("=== SIGN-OFF COMPLETION CHECK FOR PROJECT {} ===", projectId);
            logger.info("Total approval emails: {}, Responded: {}", totalCount, respondedCount);
        } else {
            totalCount = emailNotificationRepository.countByChangeRequestId(changeRequestId);
            respondedCount = emailNotificationRepository.countRespondedByChangeRequestId(changeRequestId);
            logger.info("=== SIGN-OFF COMPLETION CHECK FOR CHANGE REQUEST {} ===", changeRequestId);
            logger.info("Total approval emails: {}, Responded: {}", totalCount, respondedCount);
        }
        
        boolean isComplete = totalCount > 0 && totalCount.equals(respondedCount);
        logger.info("Sign-off complete: {}", isComplete);
        return isComplete;
    }
    
    /**
     * Get approval status for each individual approver
     * Returns a list of approver statuses showing who has responded and who hasn't
     */
    public List<Map<String, Object>> getApproverStatuses(Long projectId, Long changeRequestId) {
        List<EmailNotification> notifications;
        if (projectId != null) {
            notifications = emailNotificationRepository.findByProjectIdOrderBySequence(projectId);
        } else {
            notifications = emailNotificationRepository.findByChangeRequestIdOrderBySequence(changeRequestId);
        }
        
        // Filter only approval emails (exclude notification emails)
        List<EmailNotification> approvalEmails = notifications.stream()
            .filter(n -> n.getApprovalRequestId() != null || 
                       "SIGN_OFF".equals(n.getEmailType()) || 
                       "APPROVAL".equals(n.getEmailType()) ||
                       "REPLY".equals(n.getEmailType()))
            .collect(java.util.stream.Collectors.toList());
        
        return approvalEmails.stream()
            .map(n -> {
                Map<String, Object> status = new java.util.HashMap<>();
                status.put("recipientEmail", n.getRecipientEmail());
                status.put("replyFromEmail", n.getReplyFromEmail());
                status.put("emailStatus", n.getEmailStatus() != null ? n.getEmailStatus().name() : "UNKNOWN");
                status.put("decision", n.getDecision());
                status.put("decisionReason", n.getDecisionReason());
                status.put("emailSentAt", n.getEmailSentAt());
                status.put("emailRespondedAt", n.getEmailRespondedAt());
                status.put("emailServiceId", n.getEmailServiceId());
                status.put("hasResponded", n.getEmailStatus() == EmailNotification.EmailStatus.RESPONDED && 
                                          (n.getDecision() != null && !n.getDecision().isEmpty()));
                return status;
            })
            .collect(java.util.stream.Collectors.toList());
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
     * Process fetched email responses - simplified version
     * 1. Extract decision and remarks
     * 2. Find project/change request from approvalRequestId
     * 3. Update project/change request status based on decision
     * 4. Update notification record
     */
    @Transactional
    public void processFetchedResponses(List<Map<String, Object>> records) {
        logger.info("Processing {} fetched email responses", records.size());
        
        for (Map<String, Object> record : records) {
            try {
                // Extract key fields
                String eid = getStringValue(record, "eid", "id", "EID", "ID");
                String approvalRequestId = getStringValue(record, "approvalRequestId", "approvalRequestId");
                String toEmail = getStringValue(record, "toEmail", "toemail", "TOEMAIL");
                String replyFrom = getStringValue(record, "replyFrom", "replyfrom", "REPLYFROM");
                String decision = getStringValue(record, "decision", "DECISION");
                String remark = getStringValue(record, "remark", "REMARK");
                
                logger.info("Processing email - EID: {}, ApprovalRequestId: {}, Decision: {}, Remark: {}", 
                    eid, approvalRequestId, decision, remark);
                
                if (approvalRequestId == null || approvalRequestId.isEmpty()) {
                    logger.warn("No approvalRequestId found, skipping record");
                    continue;
                }
                
                // Extract project/change request ID from approvalRequestId (format: PROJ-4-xxx or CR-1-xxx)
                Long projectId = null;
                Long changeRequestId = null;
                if (approvalRequestId.startsWith("PROJ-")) {
                    String[] parts = approvalRequestId.split("-");
                    if (parts.length >= 2) {
                        try {
                            projectId = Long.parseLong(parts[1]);
                        } catch (NumberFormatException e) {
                            logger.error("Invalid project ID in approvalRequestId: {}", approvalRequestId);
                            continue;
                        }
                    }
                } else if (approvalRequestId.startsWith("CR-")) {
                    String[] parts = approvalRequestId.split("-");
                    if (parts.length >= 2) {
                        try {
                            changeRequestId = Long.parseLong(parts[1]);
                        } catch (NumberFormatException e) {
                            logger.error("Invalid change request ID in approvalRequestId: {}", approvalRequestId);
                            continue;
                        }
                    }
                } else {
                    logger.warn("Unknown approvalRequestId format: {}", approvalRequestId);
                    continue;
                }
                
                // Update project/change request status based on decision
                // Note: Status update may fail if not all approvals are complete - that's OK, notification is still updated
                if (decision != null && !decision.isEmpty()) {
                    try {
                        if (projectId != null) {
                            updateProjectStatusFromEmail(projectId, decision, remark);
                        } else if (changeRequestId != null) {
                            updateChangeRequestStatusFromEmail(changeRequestId, decision, remark);
                        }
                    } catch (Exception e) {
                        // Status update failed (likely because not all approvals complete yet) - that's OK
                        // The notification is still updated correctly
                        logger.warn("Status update skipped (will retry when all approvals complete): {}", e.getMessage());
                    }
                }
                
                // Update notification record
                updateNotificationFromEmailResponse(record, eid, approvalRequestId, toEmail, replyFrom, decision, remark);
                
            } catch (Exception e) {
                logger.error("Error processing email response: {}", e.getMessage(), e);
            }
        }
    }
    
    /**
     * Update project status based on email decision
     */
    private void updateProjectStatusFromEmail(Long projectId, String decision, String remark) {
        try {
            Project project = projectRepository.findById(projectId).orElse(null);
            if (project == null) {
                logger.warn("Project not found with ID: {}", projectId);
                return;
            }
            
            String currentStatus = project.getStatus();
            String newStatus = currentStatus;
            
            if ("APPROVED".equalsIgnoreCase(decision)) {
                // Move to next status or keep current if already in sign-off
                if ("SIGN_OFF".equals(currentStatus)) {
                    newStatus = "QA_SIGN_OFF_IN_PROGRESS";
                } else if ("QA_SIGN_OFF_IN_PROGRESS".equals(currentStatus)) {
                    newStatus = "QA_SIGN_OFF_COMPLETE";
                }
                // If already past sign-off, keep current status
            } else if ("REJECTED".equalsIgnoreCase(decision)) {
                newStatus = "REJECTED";
            }
            
            if (!newStatus.equals(currentStatus)) {
                logger.info("Updating project {} status from {} to {} (decision: {})", 
                    projectId, currentStatus, newStatus, decision);
                
                // Create status update DTO
                com.fnb.tracking.dto.StatusUpdateDTO statusUpdate = new com.fnb.tracking.dto.StatusUpdateDTO();
                statusUpdate.setStatus(newStatus);
                if ("REJECTED".equals(newStatus) && remark != null && !remark.isEmpty()) {
                    statusUpdate.setRejectionReason(remark);
                }
                
                // Get admin user (use the first admin or system user)
                User admin = userRepository.findAll().stream()
                    .filter(u -> "ADMIN".equals(u.getRole()))
                    .findFirst()
                    .orElse(userRepository.findById(1L).orElse(null));
                
                if (admin != null) {
                    projectService.updateProjectStatus(projectId, statusUpdate, admin.getId());
                    logger.info("Successfully updated project {} status to {}", projectId, newStatus);
                } else {
                    logger.error("No admin user found to update project status");
                }
            } else {
                logger.info("Project {} status unchanged: {}", projectId, currentStatus);
            }
        } catch (Exception e) {
            logger.error("Error updating project status: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Update change request status based on email decision
     */
    private void updateChangeRequestStatusFromEmail(Long changeRequestId, String decision, String remark) {
        try {
            ChangeRequest changeRequest = changeRequestRepository.findById(changeRequestId).orElse(null);
            if (changeRequest == null) {
                logger.warn("Change request not found with ID: {}", changeRequestId);
                return;
            }
            
            String currentStatus = changeRequest.getStatus();
            String newStatus = currentStatus;
            
            if ("APPROVED".equalsIgnoreCase(decision)) {
                // Move to next status or keep current
                if ("PENDING".equals(currentStatus) || "SIGN_OFF".equals(currentStatus)) {
                    newStatus = "ACCEPTED";
                }
            } else if ("REJECTED".equalsIgnoreCase(decision)) {
                newStatus = "REJECTED";
            }
            
            if (!newStatus.equals(currentStatus)) {
                logger.info("Updating change request {} status from {} to {} (decision: {})", 
                    changeRequestId, currentStatus, newStatus, decision);
                
                // Create status update DTO
                com.fnb.tracking.dto.StatusUpdateDTO statusUpdate = new com.fnb.tracking.dto.StatusUpdateDTO();
                statusUpdate.setStatus(newStatus);
                if ("REJECTED".equals(newStatus) && remark != null && !remark.isEmpty()) {
                    statusUpdate.setRejectionReason(remark);
                }
                
                // Get admin user
                User admin = userRepository.findAll().stream()
                    .filter(u -> "ADMIN".equals(u.getRole()))
                    .findFirst()
                    .orElse(userRepository.findById(1L).orElse(null));
                
                if (admin != null) {
                    changeRequestService.updateChangeRequestStatus(changeRequestId, statusUpdate, admin.getId());
                    logger.info("Successfully updated change request {} status to {}", changeRequestId, newStatus);
                } else {
                    logger.error("No admin user found to update change request status");
                }
            } else {
                logger.info("Change request {} status unchanged: {}", changeRequestId, currentStatus);
            }
        } catch (Exception e) {
            logger.error("Error updating change request status: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Update notification record from email response
     * Uses eid (emailServiceId) to find the exact notification - this is unique per email
     */
    private void updateNotificationFromEmailResponse(Map<String, Object> record, String eid, 
            String approvalRequestId, String toEmail, String replyFrom, String decision, String remark) {
        try {
            EmailNotification notification = null;
            
            // STEP 1: Find by eid (emailServiceId) - this is unique per email
            if (eid != null && !eid.isEmpty()) {
                List<EmailNotification> byEid = emailNotificationRepository.findByEmailServiceId(eid);
                if (!byEid.isEmpty()) {
                    notification = byEid.get(0);
                    logger.info("Found notification {} by EID: {}", notification.getId(), eid);
                }
            }
            
            // STEP 2: If not found by eid, try approvalRequestId + toEmail (exact match)
            if (notification == null && approvalRequestId != null && toEmail != null) {
                List<EmailNotification> byApprovalRequestId = emailNotificationRepository
                    .findByApprovalRequestId(approvalRequestId);
                
                // Find the one that matches the recipient email
                notification = byApprovalRequestId.stream()
                    .filter(n -> toEmail.equalsIgnoreCase(n.getRecipientEmail()))
                    .findFirst()
                    .orElse(null);
                
                if (notification != null) {
                    logger.info("Found notification {} by approvalRequestId + toEmail: {} / {}", 
                        notification.getId(), approvalRequestId, toEmail);
                    // Set the eid so next time we can find it by eid
                    if (eid != null && !eid.isEmpty()) {
                        notification.setEmailServiceId(eid);
                    }
                }
            }
            
            if (notification == null) {
                logger.warn("No notification found for EID: {}, ApprovalRequestId: {}, ToEmail: {}", 
                    eid, approvalRequestId, toEmail);
                return;
            }
            
            // Update notification fields
            if (eid != null && !eid.isEmpty()) {
                notification.setEmailServiceId(eid);
            }
            if (replyFrom != null && !replyFrom.isEmpty()) {
                notification.setReplyFromEmail(replyFrom);
                notification.setReplyToEmail(replyFrom);
            }
            if (decision != null && !decision.isEmpty()) {
                notification.setDecision(decision);
            }
            if (remark != null && !remark.isEmpty()) {
                notification.setDecisionReason(remark);
            }
            
            // Mark as RESPONDED if there's a decision
            if (decision != null && !decision.isEmpty()) {
                notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
                if (notification.getEmailRespondedAt() == null) {
                    notification.setEmailRespondedAt(LocalDateTime.now());
                }
            }
            
            // Parse and set acknowledged_at timestamp from API response
            String acknowledgedMessageAt = getStringValue(record, "acknowledgedMessageAt", "acknowledgedmessageat", "ACKNOWLEDGEDMESSAGEAT");
            if (acknowledgedMessageAt != null && !acknowledgedMessageAt.isEmpty()) {
                try {
                    LocalDateTime acknowledgedAt = parseDateTime(acknowledgedMessageAt);
                    notification.setAcknowledgedAt(acknowledgedAt);
                } catch (Exception e) {
                    logger.warn("Failed to parse acknowledgedMessageAt '{}': {}", acknowledgedMessageAt, e.getMessage());
                }
            }
            
            // Save response data
            try {
                String responseJson = objectMapper.writeValueAsString(record);
                notification.setResponseData(responseJson);
            } catch (Exception e) {
                logger.warn("Failed to serialize response data: {}", e.getMessage());
            }
            
            emailNotificationRepository.save(notification);
            logger.info("Updated notification {} (EID: {}, ToEmail: {}) with decision: {}", 
                notification.getId(), eid, toEmail, decision);
            
        } catch (Exception e) {
            logger.error("Error updating notification: {}", e.getMessage(), e);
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
     * Sends only to emails that actually approved (decision = 'APPROVED' and reply_from_email is populated)
     * Only sends once per project
     * COMMENTED OUT: Thank you email functionality removed
     */
    /*
    public void sendThankYouEmailToApprovers(Long projectId) {
        logger.info("=== SEND THANK YOU EMAILS TO APPROVERS ===");
        logger.info("Project ID: {}", projectId);
        
        try {
            // Get all email notifications for this project
            List<EmailNotification> allNotifications = emailNotificationRepository.findByProjectId(projectId);
            logger.info("Found {} total email notifications for project", allNotifications.size());
            
            if (allNotifications.isEmpty()) {
                logger.warn("No email notifications found for project ID: {}", projectId);
                return;
            }
            
            // Filter to only get notifications where decision is APPROVED and reply_from_email is populated
            List<EmailNotification> approvedNotifications = allNotifications.stream()
                    .filter(n -> n.getDecision() != null && 
                            "APPROVED".equalsIgnoreCase(n.getDecision()) &&
                            n.getReplyFromEmail() != null && 
                            !n.getReplyFromEmail().trim().isEmpty())
                    .collect(Collectors.toList());
            
            logger.info("Found {} approved notifications with reply_from_email", approvedNotifications.size());
            
            if (approvedNotifications.isEmpty()) {
                logger.warn("No approved notifications with reply_from_email found for project ID: {}", projectId);
                return;
            }
            
            // Check if thank you emails have already been sent (by checking if any notification has emailType = 'THANK_YOU')
            boolean alreadySent = allNotifications.stream()
                    .anyMatch(n -> n.getEmailType() != null && "THANK_YOU".equalsIgnoreCase(n.getEmailType()));
            
            if (alreadySent) {
                logger.info("Thank you emails have already been sent for project ID: {}. Skipping.", projectId);
                return;
            }
            
            Project project = projectRepository.findById(projectId).orElse(null);
            if (project == null) {
                logger.error("Project not found for ID: {}", projectId);
                return;
            }
            
            // Get unique email addresses from reply_from_email
            Set<String> approverEmails = approvedNotifications.stream()
                    .map(EmailNotification::getReplyFromEmail)
                    .filter(email -> email != null && !email.trim().isEmpty())
                    .map(String::trim)
                    .map(String::toLowerCase)
                    .collect(Collectors.toSet());
            
            logger.info("Sending thank you emails to {} unique approver email(s): {}", approverEmails.size(), approverEmails);
            
            if (approverEmails.isEmpty()) {
                logger.warn("No valid approver emails found for project ID: {}", projectId);
                return;
            }
            
            String subject = "Thank You - Project Approved: " + project.getProjectName();
            String body = buildThankYouEmailBody(project);
            
            logger.info("Subject: {}", subject);
            
            // Send thank you email to each unique approver email
            int successCount = 0;
            int failCount = 0;
            
            for (String approverEmail : approverEmails) {
                logger.info("Sending thank you email to: {}", approverEmail);
                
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
                        
                        // Create a record in email_notifications to track that thank you email was sent
                        EmailNotification thankYouNotification = new EmailNotification();
                        thankYouNotification.setProject(project);
                        thankYouNotification.setRecipientEmail(approverEmail);
                        thankYouNotification.setEmailType("THANK_YOU");
                        thankYouNotification.setSubject(subject);
                        thankYouNotification.setBody(body);
                        thankYouNotification.setEmailStatus(EmailNotification.EmailStatus.SENT);
                        thankYouNotification.setEmailSentAt(LocalDateTime.now());
                        thankYouNotification.setClientKey("PROJECT-TRACKING-SYSTEM");
                        if (response.getEid() != null) {
                            thankYouNotification.setEmailServiceId(response.getEid());
                        }
                        if (response.getResponseData() != null) {
                            thankYouNotification.setResponseData(response.getResponseData());
                        }
                        emailNotificationRepository.save(thankYouNotification);
                        logger.info("Saved thank you email notification record for: {}", approverEmail);
                        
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
            logger.info("Total approver emails: {}", approverEmails.size());
            logger.info("Successfully sent: {}", successCount);
            logger.info("Failed: {}", failCount);
            
        } catch (Exception e) {
            logger.error("=== ERROR SENDING THANK YOU EMAILS ===");
            logger.error("Project ID: {}", projectId);
            logger.error("Exception: {}", e.getMessage(), e);
        }
    }
    */
    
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
    
    /**
     * Send notification email to admin when a user logs a new change request
     */
    public void sendNewChangeRequestNotificationToAdmin(ChangeRequest changeRequest, User loggedByUser) {
        try {
            logger.info("=== SEND NEW CHANGE REQUEST NOTIFICATION TO ADMIN ===");
            logger.info("Change Request ID: {}", changeRequest.getChangeRequestId());
            logger.info("Project ID: {}", changeRequest.getProject().getProjectId());
            logger.info("Logged By: {}", loggedByUser.getFNumber());
            
            // Find all admin users
            List<User> admins = userRepository.findAll().stream()
                    .filter(u -> u.getRole() == User.Role.ADMIN && u.getIsActive())
                    .collect(Collectors.toList());
            
            if (admins.isEmpty()) {
                logger.warn("No admin users found to send new change request notification");
                return;
            }
            
            String subject = "New Change Request Logged: " + changeRequest.getChangeRequestId();
            String body = buildNewChangeRequestEmailBody(changeRequest, loggedByUser);
            
            logger.info("Sending change request notification to {} admin(s)", admins.size());
            logger.info("Subject: {}", subject);
            logger.info("Body length: {} characters", body.length());
            
            // Send email to all admins
            for (User admin : admins) {
                String adminEmail = getAdminEmail(admin);
                if (adminEmail != null && !adminEmail.isEmpty()) {
                    try {
                        // Use blocking call to ensure emails are sent
                        EmailResponse response = emailServiceClient.sendNotificationEmail(adminEmail, subject, body, null)
                                .timeout(Duration.ofSeconds(30))
                                .block();
                        
                        if (response != null && response.isSuccess()) {
                            logger.info("New change request notification sent successfully to admin: {}", adminEmail);
                            if (response.getEid() != null) {
                                logger.info("Email Service ID (eid): {}", response.getEid());
                            }
                        } else {
                            logger.error("Failed to send new change request notification to admin: {}", adminEmail);
                            logger.error("Response: {}", response != null ? response.getMessage() : "null");
                        }
                    } catch (Exception e) {
                        logger.error("Exception sending new change request notification to admin {}: {}", adminEmail, e.getMessage(), e);
                    }
                } else {
                    logger.warn("No email address found for admin: {}", admin.getFNumber());
                }
            }
        } catch (Exception e) {
            logger.error("Error sending new change request notification to admin: {}", e.getMessage(), e);
        }
    }
    
    /**
     * Send notification email to user when admin updates their change request
     */
    public void sendChangeRequestUpdateNotificationToUser(ChangeRequest changeRequest, User adminUser, String updateDetails) {
        logger.info("=== SEND CHANGE REQUEST UPDATE NOTIFICATION TO USER ===");
        logger.info("Change Request ID: {}", changeRequest.getChangeRequestId());
        logger.info("Project ID: {}", changeRequest.getProject().getProjectId());
        logger.info("Admin User: {}", adminUser.getFNumber());
        logger.info("Update Details: {}", updateDetails);
        
        try {
            // First try change request's notification email, then user's email
            String userEmail = changeRequest.getNotificationEmail();
            logger.info("Change request notification email: {}", userEmail);
            
            if (userEmail == null || userEmail.trim().isEmpty()) {
                User loggedByUser = changeRequest.getLoggedBy();
                logger.info("Logged by user: {}", loggedByUser != null ? loggedByUser.getFNumber() : "null");
                userEmail = getUserEmail(loggedByUser);
                logger.info("Email from getUserEmail: {}", userEmail);
            }
            
            if (userEmail == null || userEmail.trim().isEmpty()) {
                logger.warn("=== NO EMAIL FOUND FOR CHANGE REQUEST NOTIFICATION ===");
                logger.warn("Change Request ID: {}", changeRequest.getChangeRequestId());
                logger.warn("Cannot send change request update notification - no email address available");
                return;
            }
            
            String subject = "Change Request Update: " + changeRequest.getChangeRequestId();
            String body = buildChangeRequestUpdateEmailBody(changeRequest, adminUser, updateDetails);
            
            logger.info("Sending change request update email to: {}", userEmail);
            logger.info("Subject: {}", subject);
            logger.info("Body length: {} characters", body.length());
            
            // Use blocking call to ensure email is sent before continuing
            EmailResponse response = emailServiceClient.sendNotificationEmail(userEmail, subject, body, null)
                    .timeout(Duration.ofSeconds(30))
                    .block();
            
            if (response != null && response.isSuccess()) {
                logger.info("Change request update notification sent successfully to: {}", userEmail);
                if (response.getEid() != null) {
                    logger.info("Email Service ID (eid): {}", response.getEid());
                }
            } else {
                logger.error("Failed to send change request update notification to: {}", userEmail);
                logger.error("Response: {}", response != null ? response.getMessage() : "null");
            }
        } catch (Exception e) {
            logger.error("=== ERROR SENDING CHANGE REQUEST UPDATE NOTIFICATION ===");
            logger.error("Change Request ID: {}", changeRequest.getChangeRequestId());
            logger.error("Exception: {}", e.getMessage(), e);
        }
    }
    
    private String buildNewChangeRequestEmailBody(ChangeRequest changeRequest, User loggedByUser) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Admin,\n\n");
        body.append("A new change request has been logged in the system:\n\n");
        body.append("Change Request ID: ").append(changeRequest.getChangeRequestId()).append("\n");
        body.append("Project: ").append(changeRequest.getProject().getProjectName()).append(" (").append(changeRequest.getProject().getProjectId()).append(")\n");
        body.append("Requested Feature: ").append(changeRequest.getRequestedFeature()).append("\n");
        if (changeRequest.getReasonForChange() != null && !changeRequest.getReasonForChange().isEmpty()) {
            body.append("Reason for Change: ").append(changeRequest.getReasonForChange()).append("\n");
        }
        body.append("Impact Level: ").append(changeRequest.getImpactLevel() != null ? changeRequest.getImpactLevel() : "N/A").append("\n");
        body.append("Logged By: ").append(changeRequest.getLoggedByName() != null ? changeRequest.getLoggedByName() : loggedByUser.getFNumber()).append("\n");
        if (changeRequest.getLineManagerName() != null && !changeRequest.getLineManagerName().isEmpty()) {
            body.append("Line Manager: ").append(changeRequest.getLineManagerName()).append("\n");
        }
        body.append("\nPlease review the change request details in the system.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    private String buildChangeRequestUpdateEmailBody(ChangeRequest changeRequest, User adminUser, String updateDetails) {
        StringBuilder body = new StringBuilder();
        body.append("Dear ").append(changeRequest.getLoggedByName() != null ? changeRequest.getLoggedByName() : changeRequest.getLoggedBy().getFNumber()).append(",\n\n");
        body.append("Your change request has been updated by an administrator:\n\n");
        body.append("Change Request ID: ").append(changeRequest.getChangeRequestId()).append("\n");
        body.append("Project: ").append(changeRequest.getProject().getProjectName()).append(" (").append(changeRequest.getProject().getProjectId()).append(")\n");
        body.append("Requested Feature: ").append(changeRequest.getRequestedFeature()).append("\n");
        body.append("Current Status: ").append(changeRequest.getStatus()).append("\n");
        body.append("Updated By: ").append(adminUser.getFNumber()).append("\n");
        if (updateDetails != null && !updateDetails.isEmpty()) {
            body.append("\nUpdate Details:\n").append(updateDetails).append("\n");
        }
        body.append("\nPlease check the change request details in the system for more information.\n\n");
        body.append("Thank you.");
        return body.toString();
    }
    
    // COMMENTED OUT: Thank you email functionality removed
    /*
    private String buildThankYouEmailBody(Project project) {
        StringBuilder body = new StringBuilder();
        body.append("Dear Approver,\n\n");
        body.append("We would like to express our sincere appreciation for your approval of the following project:\n\n");
        body.append("Project Name: ").append(project.getProjectName()).append("\n");
        body.append("Project ID: ").append(project.getProjectId()).append("\n");
        if (project.getDepartment() != null && !project.getDepartment().isEmpty()) {
            body.append("Department: ").append(project.getDepartment()).append("\n");
        }
        if (project.getBranch() != null && !project.getBranch().isEmpty()) {
            body.append("Branch: ").append(project.getBranch()).append("\n");
        }
        body.append("Status: ").append(project.getStatus()).append("\n\n");
        body.append("Your approval has been recorded and the project is now proceeding to the next stage of development.\n\n");
        body.append("We greatly value your time, expertise, and feedback in this process. Your contribution helps ensure the quality and success of our projects.\n\n");
        body.append("If you have any questions or require further information, please do not hesitate to contact us.\n\n");
        body.append("Regards,\n");
        body.append("Project Tracking System\n");
        body.append("First National Bank Ghana");
        return body.toString();
    }
    */
    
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

