package com.fnb.tracking.service;

import com.fnb.tracking.dto.AttachmentDTO;
import com.fnb.tracking.dto.ChangeRequestDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.ChangeRequest;
import com.fnb.tracking.model.Project;
import com.fnb.tracking.model.StatusHistory;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.ChangeRequestRepository;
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

@Service
public class ChangeRequestService {
    private static final Logger logger = LoggerFactory.getLogger(ChangeRequestService.class);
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
    private NotificationService notificationService;
    
    @Autowired
    private LogService logService;
    
    @Autowired
    private com.fnb.tracking.service.EmailNotificationService emailNotificationService;
    
    private String generateChangeRequestId() {
        Random random = new Random();
        int randomDigits = random.nextInt(1000000); // 0 to 999999
        return "CH" + String.format("%06d", randomDigits);
    }
    
    public ChangeRequestDTO createChangeRequest(ChangeRequestDTO dto, Long userId, String loggedByName) {
        User user = userRepository.findById(userId).orElseThrow();
        Project project = projectRepository.findById(dto.getProjectId()).orElseThrow();
        
        // Generate unique change request ID
        String changeRequestId;
        do {
            changeRequestId = generateChangeRequestId();
        } while (changeRequestRepository.existsByChangeRequestId(changeRequestId));
        
        ChangeRequest changeRequest = new ChangeRequest();
        changeRequest.setChangeRequestId(changeRequestId);
        changeRequest.setProject(project);
        changeRequest.setRequestedFeature(dto.getRequestedFeature());
        changeRequest.setReasonForChange(dto.getReasonForChange());
        changeRequest.setImpactLevel(dto.getImpactLevel());
        changeRequest.setStatus("PENDING");
        changeRequest.setLoggedBy(user);
        changeRequest.setLoggedByName(loggedByName != null ? loggedByName : user.getFNumber());
        changeRequest.setLineManagerName(dto.getLineManagerName());
        changeRequest.setNotificationEmail(dto.getNotificationEmail()); // Save optional notification email
        
        changeRequest = changeRequestRepository.save(changeRequest);
        logService.logAction(userId, "CREATE_CHANGE_REQUEST", "CHANGE_REQUEST", changeRequest.getId(), 
            "Created change request: " + changeRequestId + " for project: " + project.getProjectId(), null);
        
        // Send email notification to admin about new change request
        try {
            logger.info("=== SENDING CHANGE REQUEST NOTIFICATION TO ADMIN ===");
            logger.info("Change Request ID: {}", changeRequestId);
            emailNotificationService.sendNewChangeRequestNotificationToAdmin(changeRequest, user);
            logger.info("Change request notification sent successfully");
        } catch (Exception e) {
            // Log error but don't fail change request creation
            logger.error("=== FAILED TO SEND CHANGE REQUEST NOTIFICATION ===");
            logger.error("Change Request ID: {}", changeRequestId);
            logger.error("Exception: {}", e.getMessage(), e);
        }
        
        return convertToDTO(changeRequest);
    }
    
    public List<ChangeRequestDTO> getAllChangeRequests() {
        return changeRequestRepository.findAllWithAttachments().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public List<ChangeRequestDTO> getUserChangeRequests(Long userId) {
        return changeRequestRepository.findByLoggedById(userId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public List<ChangeRequestDTO> getChangeRequestsByProject(Long projectId) {
        return changeRequestRepository.findByProjectId(projectId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public ChangeRequestDTO getChangeRequestByChangeRequestId(String changeRequestId) {
        ChangeRequest changeRequest = changeRequestRepository.findByChangeRequestId(changeRequestId)
            .orElseThrow(() -> new RuntimeException("Change request not found with ID: " + changeRequestId));
        return convertToDTO(changeRequest);
    }
    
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
    
    @Transactional
    public void deleteChangeRequest(Long changeRequestId) {
        ChangeRequest changeRequest = changeRequestRepository.findById(changeRequestId).orElseThrow();
        
        // Delete notifications first (they reference change_request_id)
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
        
        // Get the F-number of the user who last updated the status and timestamp
        List<StatusHistory> latestHistory = statusHistoryRepository.findLatestStatusUpdateByChangeRequestId(changeRequest.getId());
        if (!latestHistory.isEmpty()) {
            StatusHistory latest = latestHistory.get(0);
            if (latest.getUpdatedBy() != null) {
                dto.setUpdatedBy(latest.getUpdatedBy().getFNumber());
            }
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
        
        return dto;
    }
}
