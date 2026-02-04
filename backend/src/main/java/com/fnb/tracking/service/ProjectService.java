package com.fnb.tracking.service;

import com.fnb.tracking.dto.AttachmentDTO;
import com.fnb.tracking.dto.ProjectDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.Project;
import com.fnb.tracking.model.StatusHistory;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.ProjectRepository;
import com.fnb.tracking.repository.StatusHistoryRepository;
import com.fnb.tracking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

@Service
public class ProjectService {
    
    private static final Logger logger = LoggerFactory.getLogger(ProjectService.class);
    
    @Autowired
    private ProjectRepository projectRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private StatusHistoryRepository statusHistoryRepository;
    
    @Autowired
    private NotificationService notificationService;
    
    @Autowired
    private LogService logService;
    
    @Autowired
    private com.fnb.tracking.service.EmailNotificationService emailNotificationService;
    
    private String generateProjectId() {
        Random random = new Random();
        int randomDigits = random.nextInt(1000000); // 0 to 999999
        return "FNBPJ" + String.format("%06d", randomDigits);
    }
    
    public ProjectDTO createProject(ProjectDTO dto, Long userId, String loggedByName) {
        User user = userRepository.findById(userId).orElseThrow();
        
        // Check if project name already exists (case-insensitive exact match)
        if (dto.getProjectName() != null && !dto.getProjectName().trim().isEmpty()) {
            if (projectRepository.existsByProjectNameIgnoreCase(dto.getProjectName().trim())) {
                throw new RuntimeException("A project with this name already exists. Please use a different project name.");
            }
        }
        
        String projectId;
        do {
            projectId = generateProjectId();
        } while (projectRepository.existsByProjectId(projectId));
        
        Project project = new Project();
        project.setProjectId(projectId);
        project.setProjectName(dto.getProjectName());
        project.setDepartment(dto.getDepartment());
        project.setBranch(dto.getBranch());
        project.setDescription(dto.getDescription());
        project.setProblemStatement(dto.getProblemStatement());
        project.setBenefit(dto.getBenefit());
        project.setLineManagerName(dto.getLineManagerName());
        project.setPriorityLevel(Project.PriorityLevel.valueOf(dto.getPriorityLevel()));
        project.setStatus("PENDING");
        project.setLoggedBy(user);
        project.setLoggedByName(loggedByName != null ? loggedByName : user.getFNumber());
        project.setNotificationEmail(dto.getNotificationEmail()); // Save optional notification email
        
        project = projectRepository.save(project);
        logService.logAction(userId, "CREATE_PROJECT", "PROJECT", project.getId(), "Created project: " + projectId, null);
        
        // Send notification email to admin about new project
        try {
            emailNotificationService.sendNewProjectNotificationToAdmin(project, user);
        } catch (Exception e) {
            // Log error but don't fail project creation
            logger.error("Failed to send new project notification to admin: {}", e.getMessage());
        }
        
        return convertToDTO(project);
    }
    
    public List<ProjectDTO> getAllProjects() {
        return projectRepository.findAllWithAttachments().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public List<ProjectDTO> getUserProjects(Long userId) {
        return projectRepository.findByLoggedById(userId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    public ProjectDTO getProjectById(Long projectId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        // Force load attachments
        if (project.getAttachments() != null) {
            project.getAttachments().size(); // Trigger lazy loading
        }
        return convertToDTO(project);
    }
    
    public ProjectDTO getProjectByProjectId(String projectId) {
        Project project = projectRepository.findByProjectId(projectId)
            .orElseThrow(() -> new RuntimeException("Project not found with ID: " + projectId));
        // Force load attachments
        if (project.getAttachments() != null) {
            project.getAttachments().size(); // Trigger lazy loading
        }
        return convertToDTO(project);
    }
    
    public ProjectDTO updateProject(Long projectId, ProjectDTO dto, Long userId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        
        // Check if user is the creator
        if (!project.getLoggedBy().getId().equals(userId)) {
            throw new RuntimeException("You can only edit your own projects");
        }
        
        // Check if within 15 minutes
        LocalDateTime now = LocalDateTime.now();
        Duration duration = Duration.between(project.getCreatedAt(), now);
        if (duration.toMinutes() > 15) {
            throw new RuntimeException("Projects can only be edited within 15 minutes of creation");
        }
        
        project.setProjectName(dto.getProjectName());
        project.setDepartment(dto.getDepartment());
        project.setBranch(dto.getBranch());
        project.setDescription(dto.getDescription());
        project.setProblemStatement(dto.getProblemStatement());
        project.setBenefit(dto.getBenefit());
        project.setLineManagerName(dto.getLineManagerName());
        project.setPriorityLevel(Project.PriorityLevel.valueOf(dto.getPriorityLevel()));
        
        project = projectRepository.save(project);
        logService.logAction(userId, "UPDATE_PROJECT", "PROJECT", projectId, 
            "Updated project: " + project.getProjectId(), null);
        
        return convertToDTO(project);
    }
    
    @Transactional
    public ProjectDTO deleteProject(Long projectId, String deletionReason, Long adminId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        User admin = userRepository.findById(adminId).orElseThrow();
        
        if (project.getIsDeleted() != null && project.getIsDeleted()) {
            throw new RuntimeException("Project is already deleted");
        }
        
        project.setIsDeleted(true);
        project.setDeletedAt(LocalDateTime.now());
        project.setDeletedBy(admin);
        project.setDeletionReason(deletionReason);
        
        project = projectRepository.save(project);
        
        // Notify the user who created the project
        notificationService.createNotification(
            project.getLoggedBy().getId(),
            project.getId(),
            null,
            "PROJECT_DELETED",
            "Your project " + project.getProjectId() + " has been deleted. Reason: " + deletionReason
        );
        
        logService.logAction(adminId, "DELETE_PROJECT", "PROJECT", projectId, 
            "Deleted project: " + project.getProjectId() + ". Reason: " + deletionReason, null);
        
        return convertToDTO(project);
    }
    
    public List<ProjectDTO> getDeletedProjects(Long userId, String role) {
        List<Project> deletedProjects;
        if ("ADMIN".equals(role)) {
            deletedProjects = projectRepository.findDeletedProjects();
        } else {
            deletedProjects = projectRepository.findDeletedProjectsByUser(userId);
        }
        return deletedProjects.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    @Transactional
    public ProjectDTO updateProjectStatus(Long projectId, StatusUpdateDTO statusUpdate, Long adminId) {
        logger.info("=== UPDATE PROJECT STATUS SERVICE CALLED ===");
        logger.info("Project ID: {}", projectId);
        logger.info("New Status: {}", statusUpdate.getStatus());
        logger.info("Rejection Reason: {}", statusUpdate.getRejectionReason());
        logger.info("Admin ID: {}", adminId);
        
        Project project = projectRepository.findById(projectId).orElseThrow(() -> {
            logger.error("Project not found with ID: {}", projectId);
            return new RuntimeException("Project not found");
        });
        User admin = userRepository.findById(adminId).orElseThrow(() -> {
            logger.error("Admin user not found with ID: {}", adminId);
            return new RuntimeException("Admin user not found");
        });
        
        String oldStatus = project.getStatus();
        logger.info("Current Status: {}", oldStatus);
        logger.info("Requested Status: {}", statusUpdate.getStatus());
        
        // Check if sign-off is required and not complete (only for non-SIGN_OFF statuses)
        if (!"SIGN_OFF".equals(statusUpdate.getStatus())) {
            logger.info("Checking sign-off completion status...");
            boolean signOffComplete = emailNotificationService.isSignOffComplete(projectId, null);
            int emailNotificationCount = emailNotificationService.getEmailNotifications(projectId, null).size();
            logger.info("Sign-off complete: {}, Email notifications count: {}", signOffComplete, emailNotificationCount);
            
            if (!signOffComplete && emailNotificationCount > 0) {
                logger.error("Cannot update status - sign-off is not complete");
                throw new RuntimeException("Sign-off must be completed before updating status");
            }
        } else {
            logger.info("Status is SIGN_OFF - skipping sign-off completion check");
        }
        
        project.setStatus(statusUpdate.getStatus());
        logger.info("Project status updated from {} to {}", oldStatus, statusUpdate.getStatus());
        
        StatusHistory history = new StatusHistory();
        history.setProject(project);
        history.setOldStatus(oldStatus);
        history.setNewStatus(statusUpdate.getStatus());
        history.setUpdatedBy(admin);
        if ("REJECTED".equals(statusUpdate.getStatus()) && statusUpdate.getRejectionReason() != null && !statusUpdate.getRejectionReason().trim().isEmpty()) {
            history.setRejectionReason(statusUpdate.getRejectionReason().trim());
        }
        statusHistoryRepository.save(history);
        
        project = projectRepository.save(project);
        
        // Flush to ensure StatusHistory is saved before converting to DTO
        statusHistoryRepository.flush();
        
        notificationService.createNotification(
            project.getLoggedBy().getId(),
            project.getId(),
            null,
            "STATUS_UPDATE",
            "Project " + project.getProjectId() + " status updated to " + statusUpdate.getStatus()
        );
        
        // Send notification email to user about project update (only if status is not SIGN_OFF)
        // SIGN_OFF status update happens after emails are sent, so we skip notification for that
        if (!"SIGN_OFF".equals(statusUpdate.getStatus())) {
            try {
                logger.info("=== SENDING PROJECT UPDATE NOTIFICATION TO USER ===");
                logger.info("Project ID: {}", projectId);
                logger.info("Status changed from {} to {}", oldStatus, statusUpdate.getStatus());
                
                String updateDetails = "Status changed from " + oldStatus + " to " + statusUpdate.getStatus();
                if ("REJECTED".equals(statusUpdate.getStatus()) && statusUpdate.getRejectionReason() != null) {
                    updateDetails += "\nRejection Reason: " + statusUpdate.getRejectionReason();
                }
                emailNotificationService.sendProjectUpdateNotificationToUser(project, admin, updateDetails);
                logger.info("Project update notification sent successfully");
            } catch (Exception e) {
                // Log error but don't fail status update
                logger.error("=== FAILED TO SEND PROJECT UPDATE NOTIFICATION ===");
                logger.error("Project ID: {}", projectId);
                logger.error("Exception: {}", e.getMessage(), e);
            }
        } else {
            logger.info("Skipping project update notification for SIGN_OFF status (emails already sent)");
        }
        
        // If project is approved (status changed to ACCEPTED or similar), send thank you emails
        if (("ACCEPTED".equals(statusUpdate.getStatus()) || "APPROVED".equalsIgnoreCase(statusUpdate.getStatus())) 
                && !oldStatus.equals(statusUpdate.getStatus())) {
            try {
                logger.info("=== SENDING THANK YOU EMAILS TO APPROVERS ===");
                logger.info("Project ID: {}", projectId);
                logger.info("Status changed to: {}", statusUpdate.getStatus());
                emailNotificationService.sendThankYouEmailToApprovers(projectId);
                logger.info("Thank you emails sent successfully");
            } catch (Exception e) {
                // Log error but don't fail status update
                logger.error("=== FAILED TO SEND THANK YOU EMAILS ===");
                logger.error("Project ID: {}", projectId);
                logger.error("Exception: {}", e.getMessage(), e);
            }
        }
        
        logger.info("Logging status update action...");
        logService.logAction(adminId, "UPDATE_STATUS", "PROJECT", projectId, 
            "Updated project status from " + oldStatus + " to " + statusUpdate.getStatus(), null);
        
        logger.info("Converting project to DTO...");
        ProjectDTO result = convertToDTO(project);
        logger.info("=== PROJECT STATUS UPDATE COMPLETED SUCCESSFULLY ===");
        logger.info("Project ID: {}", result.getProjectId());
        logger.info("Final Status: {}", result.getStatus());
        
        return result;
    }
    
    private ProjectDTO convertToDTO(Project project) {
        ProjectDTO dto = new ProjectDTO();
        dto.setId(project.getId());
        dto.setProjectId(project.getProjectId());
        dto.setProjectName(project.getProjectName());
        dto.setDepartment(project.getDepartment());
        dto.setBranch(project.getBranch());
        dto.setDescription(project.getDescription());
        dto.setProblemStatement(project.getProblemStatement());
        dto.setBenefit(project.getBenefit());
        dto.setLineManagerName(project.getLineManagerName());
        dto.setPriorityLevel(project.getPriorityLevel() != null ? project.getPriorityLevel().name() : null);
        dto.setStatus(project.getStatus());
        dto.setLoggedBy(project.getLoggedBy().getFNumber());
        dto.setLoggedById(project.getLoggedBy().getId());
        // Use loggedByName if available, otherwise fallback to F-number
        dto.setLoggedByName(project.getLoggedByName() != null ? project.getLoggedByName() : project.getLoggedBy().getFNumber());
        dto.setNotificationEmail(project.getNotificationEmail());
        dto.setCreatedAt(project.getCreatedAt());
        dto.setUpdatedAt(project.getUpdatedAt());
        dto.setIsDeleted(project.getIsDeleted());
        dto.setDeletedAt(project.getDeletedAt());
        if (project.getDeletedBy() != null) {
            dto.setDeletedBy(project.getDeletedBy().getFNumber());
        }
        dto.setDeletionReason(project.getDeletionReason());
        
        // Get latest rejection reason if status is REJECTED
        if ("REJECTED".equals(project.getStatus())) {
            List<StatusHistory> rejectionHistory = statusHistoryRepository.findRejectionHistoryByProjectId(project.getId());
            if (!rejectionHistory.isEmpty()) {
                dto.setRejectionReason(rejectionHistory.get(0).getRejectionReason());
            }
        }
        
        // Get latest status update to find who updated it and when
        List<StatusHistory> latestHistory = statusHistoryRepository.findLatestByProjectId(project.getId());
        if (!latestHistory.isEmpty()) {
            StatusHistory latest = latestHistory.get(0);
            if (latest.getUpdatedBy() != null) {
                dto.setUpdatedBy(latest.getUpdatedBy().getFNumber());
            }
            dto.setStatusUpdatedAt(latest.getCreatedAt());
        }
        
        // Convert attachments
        List<AttachmentDTO> attachmentDTOs = new ArrayList<>();
        if (project.getAttachments() != null && !project.getAttachments().isEmpty()) {
            attachmentDTOs = project.getAttachments().stream()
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
