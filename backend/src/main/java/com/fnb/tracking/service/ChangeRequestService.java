package com.fnb.tracking.service;

import com.fnb.tracking.dto.AttachmentDTO;
import com.fnb.tracking.dto.ChangeRequestDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.ChangeRequest;
import com.fnb.tracking.model.Project;
import com.fnb.tracking.model.StatusHistory;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.ChangeRequestRepository;
import com.fnb.tracking.repository.EmailNotificationRepository;
import com.fnb.tracking.repository.NotificationRepository;
import com.fnb.tracking.repository.ProjectRepository;
import com.fnb.tracking.repository.StatusHistoryRepository;
import com.fnb.tracking.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Change Request Service
 * 
 * Handles all business logic related to change request management including:
 * - Creating, updating, and deleting change requests
 * - Managing change request status transitions
 * - Handling change request approvals and sign-offs
 * - Converting between entity and DTO objects
 * 
 * Change requests are linked to existing projects and represent feature
 * modifications or additions requested for those projects.
 */
@Service
public class ChangeRequestService {
    
    private static final Logger logger = LoggerFactory.getLogger(ChangeRequestService.class);
    
    // ==================== DEPENDENCY INJECTION ====================
    
    @Autowired
    private ChangeRequestRepository changeRequestRepository;
    
    @Autowired
    private ProjectRepository projectRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private StatusHistoryRepository statusHistoryRepository;
    
    @Autowired
    private NotificationRepository notificationRepository;
    
    @Autowired
    private EmailNotificationRepository emailNotificationRepository;
    
    @Autowired
    private NotificationService notificationService;
    
    @Autowired
    private LogService logService;
    
    @Autowired
    private com.fnb.tracking.service.EmailNotificationService emailNotificationService;
    
    // ==================== UTILITY METHODS ====================
    
    /**
     * Generates a unique change request ID in the format: CH + 6-digit random number
     * Example: CH000123
     * 
     * @return A unique change request identifier string
     */
    private String generateChangeRequestId() {
        Random random = new Random();
        int randomDigits = random.nextInt(1000000); // Generates 0 to 999999
        return "CH" + String.format("%06d", randomDigits);
    }
    
    // ==================== CHANGE REQUEST CRUD OPERATIONS ====================
    
    /**
     * Creates a new change request for an existing project
     * 
     * Validates that the project exists, generates a unique change request ID,
     * saves the change request, logs the action, and sends notification emails.
     * 
     * @param dto Change request data transfer object containing change request details
     * @param userId ID of the user creating the change request
     * @param loggedByName Display name of the user (from LDAP)
     * @return Created change request as DTO
     * @throws RuntimeException if project not found
     */
    public ChangeRequestDTO createChangeRequest(ChangeRequestDTO dto, Long userId, String loggedByName) {
        // Fetch the user and project
        User user = userRepository.findById(userId).orElseThrow();
        Project project = projectRepository.findById(dto.getProjectId()).orElseThrow();
        
        // Generate unique change request ID (retry if collision occurs)
        String changeRequestId;
        do {
            changeRequestId = generateChangeRequestId();
        } while (changeRequestRepository.existsByChangeRequestId(changeRequestId));
        
        // Create and populate change request entity
        ChangeRequest changeRequest = new ChangeRequest();
        changeRequest.setChangeRequestId(changeRequestId);
        changeRequest.setProject(project);
        changeRequest.setRequestedFeature(dto.getRequestedFeature());
        changeRequest.setReasonForChange(dto.getReasonForChange());
        changeRequest.setImpactLevel(dto.getImpactLevel());
        changeRequest.setStatus("PENDING"); // All new change requests start with PENDING status
        changeRequest.setLoggedBy(user);
        changeRequest.setLoggedByName(loggedByName != null ? loggedByName : user.getFNumber());
        changeRequest.setLineManagerName(dto.getLineManagerName());
        changeRequest.setNotificationEmail(dto.getNotificationEmail()); // Optional notification email
        
        // Save change request to database
        changeRequest = changeRequestRepository.save(changeRequest);
        
        // Log the change request creation action for audit trail
        logService.logAction(userId, "CREATE_CHANGE_REQUEST", "CHANGE_REQUEST", changeRequest.getId(), 
            "Created change request: " + changeRequestId + " for project: " + project.getProjectId(), null);
        
        // Send notification email to admin about new change request (non-blocking)
        try {
            logger.info("=== SENDING CHANGE REQUEST NOTIFICATION TO ADMIN ===");
            logger.info("Change Request ID: {}", changeRequestId);
            emailNotificationService.sendNewChangeRequestNotificationToAdmin(changeRequest, user);
            logger.info("Change request notification sent successfully");
        } catch (Exception e) {
            // Log error but don't fail change request creation if email fails
            logger.error("=== FAILED TO SEND CHANGE REQUEST NOTIFICATION ===");
            logger.error("Change Request ID: {}", changeRequestId);
            logger.error("Exception: {}", e.getMessage(), e);
        }
        
        return convertToDTO(changeRequest);
    }
    
    /**
     * Retrieves all change requests from the database
     * 
     * @return List of all change requests as DTOs
     */
    public List<ChangeRequestDTO> getAllChangeRequests() {
        return changeRequestRepository.findAllWithAttachments().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    /**
     * Retrieves all change requests created by a specific user
     * 
     * @param userId ID of the user whose change requests to retrieve
     * @return List of user's change requests as DTOs
     */
    public List<ChangeRequestDTO> getUserChangeRequests(Long userId) {
        return changeRequestRepository.findByLoggedById(userId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    /**
     * Retrieves all change requests for a specific project
     * 
     * @param projectId Database ID of the project
     * @return List of change requests for the project as DTOs
     */
    public List<ChangeRequestDTO> getChangeRequestsByProject(Long projectId) {
        return changeRequestRepository.findByProjectId(projectId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    /**
     * Retrieves a change request by its unique change request ID (e.g., CH000123)
     * 
     * @param changeRequestId Unique change request identifier string
     * @return Change request as DTO
     * @throws RuntimeException if change request not found
     */
    public ChangeRequestDTO getChangeRequestByChangeRequestId(String changeRequestId) {
        ChangeRequest changeRequest = changeRequestRepository.findByChangeRequestId(changeRequestId)
            .orElseThrow(() -> new RuntimeException("Change request not found with ID: " + changeRequestId));
        return convertToDTO(changeRequest);
    }
    
    // ==================== STATUS MANAGEMENT ====================
    
    /**
     * Updates the status of a change request
     * 
     * This is a critical operation that:
     * - Validates sign-off completion before allowing status changes
     * - Records status history for audit trail
     * - Sends notifications to change request creator
     * - Handles rejection reasons if status is REJECTED
     * 
     * Sign-off validation: If email approvals exist, they must all be
     * responded to before status can be changed (except for SIGN_OFF status itself).
     * 
     * @param changeRequestId Database ID of the change request
     * @param statusUpdate DTO containing new status and optional rejection reason
     * @param adminId ID of the admin updating the status
     * @return Updated change request as DTO
     * @throws RuntimeException if sign-off not complete or change request not found
     */
    @Transactional
    public ChangeRequestDTO updateChangeRequestStatus(Long changeRequestId, StatusUpdateDTO statusUpdate, Long adminId) {
        ChangeRequest changeRequest = changeRequestRepository.findById(changeRequestId).orElseThrow();
        User admin = userRepository.findById(adminId).orElseThrow();
        
        // Check if sign-off is required and not complete
        if (!"SIGN_OFF".equals(statusUpdate.getStatus())) {
            boolean signOffComplete = emailNotificationService.isSignOffComplete(null, changeRequestId);
            if (!signOffComplete && emailNotificationService.getEmailNotifications(null, changeRequestId).size() > 0) {
                throw new RuntimeException("Sign-off must be completed before updating status");
            }
        }
        
        String oldStatus = changeRequest.getStatus();
        changeRequest.setStatus(statusUpdate.getStatus());
        
        StatusHistory history = new StatusHistory();
        history.setChangeRequest(changeRequest);
        history.setOldStatus(oldStatus);
        history.setNewStatus(statusUpdate.getStatus());
        history.setUpdatedBy(admin);
        if ("REJECTED".equals(statusUpdate.getStatus()) && statusUpdate.getRejectionReason() != null) {
            history.setRejectionReason(statusUpdate.getRejectionReason());
        }
        statusHistoryRepository.save(history);
        
        changeRequest = changeRequestRepository.save(changeRequest);
        
        notificationService.createNotification(
            changeRequest.getLoggedBy().getId(),
            null,
            changeRequest.getId(),
            "STATUS_UPDATE",
            "Change request for project " + changeRequest.getProject().getProjectId() + " status updated to " + statusUpdate.getStatus()
        );
        
        // Send notification email to user about change request update (only if status is not SIGN_OFF)
        // SIGN_OFF status update happens after emails are sent, so we skip notification for that
        if (!"SIGN_OFF".equals(statusUpdate.getStatus())) {
            try {
                logger.info("=== SENDING CHANGE REQUEST UPDATE NOTIFICATION TO USER ===");
                logger.info("Change Request ID: {}", changeRequestId);
                logger.info("Status changed from {} to {}", oldStatus, statusUpdate.getStatus());
                
                String updateDetails = "Status changed from " + oldStatus + " to " + statusUpdate.getStatus();
                if ("REJECTED".equals(statusUpdate.getStatus()) && statusUpdate.getRejectionReason() != null) {
                    updateDetails += "\nRejection Reason: " + statusUpdate.getRejectionReason();
                }
                emailNotificationService.sendChangeRequestUpdateNotificationToUser(changeRequest, admin, updateDetails);
                logger.info("Change request update notification sent successfully");
            } catch (Exception e) {
                // Log error but don't fail status update
                logger.error("=== FAILED TO SEND CHANGE REQUEST UPDATE NOTIFICATION ===");
                logger.error("Change Request ID: {}", changeRequestId);
                logger.error("Exception: {}", e.getMessage(), e);
            }
        } else {
            logger.info("Skipping change request update notification for SIGN_OFF status (emails already sent)");
        }
        
        logService.logAction(adminId, "UPDATE_STATUS", "CHANGE_REQUEST", changeRequestId, 
            "Updated change request status from " + oldStatus + " to " + statusUpdate.getStatus(), null);
        
        return convertToDTO(changeRequest);
    }
    
    /**
     * Permanently deletes a change request and all related data
     * 
     * This performs a hard delete (not soft delete like projects). All related
     * data is removed including:
     * - Associated notifications
     * - Status history records
     * - Attachments (via cascade delete)
     * 
     * @param changeRequestId Database ID of the change request to delete
     * @throws RuntimeException if change request not found
     */
    @Transactional
    public void deleteChangeRequest(Long changeRequestId) {
        ChangeRequest changeRequest = changeRequestRepository.findById(changeRequestId).orElseThrow();
        
        // Delete related notifications first (they reference change_request_id)
        List<com.fnb.tracking.model.Notification> notifications = notificationRepository.findByChangeRequestId(changeRequestId);
        if (!notifications.isEmpty()) {
            notificationRepository.deleteAll(notifications);
        }
        
        // Delete status history records (they reference change_request_id)
        List<StatusHistory> statusHistories = statusHistoryRepository.findByChangeRequestId(changeRequestId);
        if (!statusHistories.isEmpty()) {
            statusHistoryRepository.deleteAll(statusHistories);
        }
        
        // Delete the change request (attachments will be deleted via cascade)
        changeRequestRepository.delete(changeRequest);
    }
    
    // ==================== DTO CONVERSION ====================
    
    /**
     * Converts a ChangeRequest entity to a ChangeRequestDTO
     * 
     * This method handles:
     * - Basic field mapping
     * - Attachment conversion
     * - Status history lookup for updatedBy information
     * - Formatting of updatedBy name from email
     * - Status update timestamp retrieval
     * 
     * @param changeRequest ChangeRequest entity to convert
     * @return ChangeRequestDTO with all relevant data
     */
    private ChangeRequestDTO convertToDTO(ChangeRequest changeRequest) {
        ChangeRequestDTO dto = new ChangeRequestDTO();
        dto.setId(changeRequest.getId());
        dto.setChangeRequestId(changeRequest.getChangeRequestId());
        dto.setProjectId(changeRequest.getProject().getId());
        dto.setProjectName(changeRequest.getProject().getProjectName());
        dto.setProjectProjectId(changeRequest.getProject().getProjectId());
        dto.setRequestedFeature(changeRequest.getRequestedFeature());
        dto.setReasonForChange(changeRequest.getReasonForChange());
        dto.setImpactLevel(changeRequest.getImpactLevel());
        dto.setStatus(changeRequest.getStatus());
        dto.setLoggedBy(changeRequest.getLoggedBy().getFNumber());
        dto.setLoggedById(changeRequest.getLoggedBy().getId());
        // Use loggedByName if available, otherwise fallback to F-number
        dto.setLoggedByName(changeRequest.getLoggedByName() != null ? changeRequest.getLoggedByName() : changeRequest.getLoggedBy().getFNumber());
        
        // Retrieve the latest status update information
        // This includes who updated the status and when it was updated
        List<StatusHistory> latestHistory = statusHistoryRepository.findLatestStatusUpdateByChangeRequestId(changeRequest.getId());
        if (!latestHistory.isEmpty()) {
            StatusHistory latest = latestHistory.get(0);
            
            // Format the "Updated By" field to show user name instead of F-number
            if (latest.getUpdatedBy() != null) {
                User updatedByUser = latest.getUpdatedBy();
                
                // Default to F-number, but try to extract name from email
                String updatedByName = updatedByUser.getFNumber();
                
                // If user has an email, extract and format the name
                // Example: "francis.kontoh@firstnationalbank.com.gh" -> "Francis Kontoh"
                if (updatedByUser.getEmail() != null && updatedByUser.getEmail().contains("@")) {
                    String emailUsername = updatedByUser.getEmail().split("@")[0];
                    String[] nameParts = emailUsername.split("\\.");
                    
                    // Format each part with proper capitalization
                    if (nameParts.length >= 2) {
                        StringBuilder formattedName = new StringBuilder();
                        for (String part : nameParts) {
                            if (!part.isEmpty()) {
                                if (formattedName.length() > 0) {
                                    formattedName.append(" ");
                                }
                                // Capitalize first letter, lowercase the rest
                                formattedName.append(part.substring(0, 1).toUpperCase())
                                           .append(part.substring(1).toLowerCase());
                            }
                        }
                        updatedByName = formattedName.toString();
                    }
                }
                
                dto.setUpdatedBy(updatedByName);
            }
            
            // Set the timestamp of the last status update
            dto.setStatusUpdatedAt(latest.getCreatedAt());
        }
        
        dto.setLineManagerName(changeRequest.getLineManagerName());
        dto.setNotificationEmail(changeRequest.getNotificationEmail());
        dto.setCreatedAt(changeRequest.getCreatedAt());
        dto.setUpdatedAt(changeRequest.getUpdatedAt());
        
        // Convert attachments
        List<AttachmentDTO> attachmentDTOs = new ArrayList<>();
        if (changeRequest.getAttachments() != null && !changeRequest.getAttachments().isEmpty()) {
            attachmentDTOs = changeRequest.getAttachments().stream()
                .map(att -> {
                    AttachmentDTO attDTO = new AttachmentDTO();
                    attDTO.setId(att.getId());
                    attDTO.setFileName(att.getFileName());
                    attDTO.setFileSize(att.getFileSize());
                    attDTO.setUploadedBy(att.getUploadedBy().getFNumber());
                    return attDTO;
                })
                .collect(Collectors.toList());
        }
        dto.setAttachments(attachmentDTOs);
        
        // Count email approvals for this change request
        Long emailApprovalsCount = emailNotificationRepository.countByChangeRequestId(changeRequest.getId());
        dto.setEmailApprovalsCount(emailApprovalsCount != null ? emailApprovalsCount.intValue() : 0);
        
        return dto;
    }
}
