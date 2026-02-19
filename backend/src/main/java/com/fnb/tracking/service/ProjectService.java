package com.fnb.tracking.service;

import com.fnb.tracking.dto.AttachmentDTO;
import com.fnb.tracking.dto.ProjectDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.Project;
import com.fnb.tracking.model.StatusHistory;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.EmailNotificationRepository;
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

/**
 * Project Service
 * 
 * Handles all business logic related to project management including:
 * - Creating, updating, and deleting projects
 * - Managing project status transitions
 * - Handling project approvals and sign-offs
 * - Converting between entity and DTO objects
 * 
 * This service coordinates between repositories, notification services,
 * and email services to provide complete project management functionality.
 */
@Service
public class ProjectService {
    
    private static final Logger logger = LoggerFactory.getLogger(ProjectService.class);
    
    // ==================== DEPENDENCY INJECTION ====================
    
    @Autowired
    private ProjectRepository projectRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private StatusHistoryRepository statusHistoryRepository;
    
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
     * Generates a unique project ID in the format: FNBPJ + 6-digit random number
     * Example: FNBPJ000123
     * 
     * @return A unique project identifier string
     */
    private String generateProjectId() {
        Random random = new Random();
        int randomDigits = random.nextInt(1000000); // Generates 0 to 999999
        return "FNBPJ" + String.format("%06d", randomDigits);
    }
    
    // ==================== PROJECT CRUD OPERATIONS ====================
    
    /**
     * Creates a new project with the provided details
     * 
     * Validates project name uniqueness, generates a unique project ID,
     * saves the project, logs the action, and sends notification emails.
     * 
     * @param dto Project data transfer object containing project details
     * @param userId ID of the user creating the project
     * @param loggedByName Display name of the user (from LDAP)
     * @return Created project as DTO
     * @throws RuntimeException if project name already exists
     */
    public ProjectDTO createProject(ProjectDTO dto, Long userId, String loggedByName) {
        // Fetch the user who is creating the project
        User user = userRepository.findById(userId).orElseThrow();
        
        // Validate project name uniqueness (case-insensitive exact match)
        if (dto.getProjectName() != null && !dto.getProjectName().trim().isEmpty()) {
            if (projectRepository.existsByProjectNameIgnoreCase(dto.getProjectName().trim())) {
                throw new RuntimeException("A project with this name already exists. Please use a different project name.");
            }
        }
        
        // Generate unique project ID (retry if collision occurs)
        String projectId;
        do {
            projectId = generateProjectId();
        } while (projectRepository.existsByProjectId(projectId));
        
        // Create and populate project entity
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
        project.setStatus("PENDING"); // All new projects start with PENDING status
        project.setLoggedBy(user);
        project.setLoggedByName(loggedByName != null ? loggedByName : user.getFNumber());
        project.setNotificationEmail(dto.getNotificationEmail()); // Optional notification email
        
        // Save project to database
        project = projectRepository.save(project);
        
        // Log the project creation action for audit trail
        logService.logAction(userId, "CREATE_PROJECT", "PROJECT", project.getId(), 
            "Created project: " + projectId, null);
        
        // Send notification email to admin about new project (non-blocking)
        try {
            emailNotificationService.sendNewProjectNotificationToAdmin(project, user);
        } catch (Exception e) {
            // Log error but don't fail project creation if email fails
            logger.error("Failed to send new project notification to admin: {}", e.getMessage());
        }
        
        return convertToDTO(project);
    }
    
    /**
     * Retrieves all projects from the database
     * 
     * @return List of all projects as DTOs
     */
    public List<ProjectDTO> getAllProjects() {
        return projectRepository.findAllWithAttachments().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    /**
     * Retrieves all projects created by a specific user
     * 
     * @param userId ID of the user whose projects to retrieve
     * @return List of user's projects as DTOs
     */
    public List<ProjectDTO> getUserProjects(Long userId) {
        return projectRepository.findByLoggedById(userId).stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    /**
     * Retrieves a project by its database ID
     * 
     * @param projectId Database ID of the project
     * @return Project as DTO
     * @throws RuntimeException if project not found
     */
    public ProjectDTO getProjectById(Long projectId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        
        // Force load attachments (lazy loading trigger)
        if (project.getAttachments() != null) {
            project.getAttachments().size();
        }
        
        return convertToDTO(project);
    }
    
    /**
     * Retrieves a project by its unique project ID (e.g., FNBPJ000123)
     * 
     * @param projectId Unique project identifier string
     * @return Project as DTO
     * @throws RuntimeException if project not found
     */
    public ProjectDTO getProjectByProjectId(String projectId) {
        Project project = projectRepository.findByProjectId(projectId)
            .orElseThrow(() -> new RuntimeException("Project not found with ID: " + projectId));
        
        // Force load attachments (lazy loading trigger)
        if (project.getAttachments() != null) {
            project.getAttachments().size();
        }
        
        return convertToDTO(project);
    }
    
    /**
     * Updates an existing project
     * 
     * Only the project creator can update, and only within 15 minutes of creation.
     * This prevents unauthorized edits and ensures data integrity.
     * 
     * @param projectId Database ID of the project to update
     * @param dto Updated project data
     * @param userId ID of the user attempting to update
     * @return Updated project as DTO
     * @throws RuntimeException if user is not the creator or time limit exceeded
     */
    public ProjectDTO updateProject(Long projectId, ProjectDTO dto, Long userId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        
        // Authorization check: Only the creator can update
        if (!project.getLoggedBy().getId().equals(userId)) {
            throw new RuntimeException("You can only edit your own projects");
        }
        
        // Time limit check: Projects can only be edited within 15 minutes of creation
        LocalDateTime now = LocalDateTime.now();
        Duration duration = Duration.between(project.getCreatedAt(), now);
        if (duration.toMinutes() > 15) {
            throw new RuntimeException("Projects can only be edited within 15 minutes of creation");
        }
        
        // Update project fields
        project.setProjectName(dto.getProjectName());
        project.setDepartment(dto.getDepartment());
        project.setBranch(dto.getBranch());
        project.setDescription(dto.getDescription());
        project.setProblemStatement(dto.getProblemStatement());
        project.setBenefit(dto.getBenefit());
        project.setLineManagerName(dto.getLineManagerName());
        project.setPriorityLevel(Project.PriorityLevel.valueOf(dto.getPriorityLevel()));
        
        // Save updated project
        project = projectRepository.save(project);
        
        // Log the update action
        logService.logAction(userId, "UPDATE_PROJECT", "PROJECT", projectId, 
            "Updated project: " + project.getProjectId(), null);
        
        return convertToDTO(project);
    }
    
    /**
     * Soft deletes a project (marks as deleted, doesn't remove from database)
     * 
     * Only admins can delete projects. The project is marked as deleted with
     * a deletion reason and timestamp. The original creator is notified.
     * 
     * @param projectId Database ID of the project to delete
     * @param deletionReason Reason for deletion (required)
     * @param adminId ID of the admin performing the deletion
     * @return Deleted project as DTO
     * @throws RuntimeException if project is already deleted
     */
    @Transactional
    public ProjectDTO deleteProject(Long projectId, String deletionReason, Long adminId) {
        Project project = projectRepository.findById(projectId).orElseThrow();
        User admin = userRepository.findById(adminId).orElseThrow();
        
        // Check if already deleted
        if (project.getIsDeleted() != null && project.getIsDeleted()) {
            throw new RuntimeException("Project is already deleted");
        }
        
        // Perform soft delete
        project.setIsDeleted(true);
        project.setDeletedAt(LocalDateTime.now());
        project.setDeletedBy(admin);
        project.setDeletionReason(deletionReason);
        
        project = projectRepository.save(project);
        
        // Notify the user who created the project about the deletion
        notificationService.createNotification(
            project.getLoggedBy().getId(),
            project.getId(),
            null,
            "PROJECT_DELETED",
            "Your project " + project.getProjectId() + " has been deleted. Reason: " + deletionReason
        );
        
        // Log the deletion action
        logService.logAction(adminId, "DELETE_PROJECT", "PROJECT", projectId, 
            "Deleted project: " + project.getProjectId() + ". Reason: " + deletionReason, null);
        
        return convertToDTO(project);
    }
    
    /**
     * Retrieves deleted projects
     * 
     * Admins can see all deleted projects, while regular users can only
     * see projects they created that were deleted.
     * 
     * @param userId ID of the requesting user
     * @param role Role of the requesting user (ADMIN or NORMAL_USER)
     * @return List of deleted projects as DTOs
     */
    public List<ProjectDTO> getDeletedProjects(Long userId, String role) {
        List<Project> deletedProjects;
        
        if ("ADMIN".equals(role)) {
            // Admins can see all deleted projects
            deletedProjects = projectRepository.findDeletedProjects();
        } else {
            // Regular users can only see their own deleted projects
            deletedProjects = projectRepository.findDeletedProjectsByUser(userId);
        }
        
        return deletedProjects.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }
    
    // ==================== STATUS MANAGEMENT ====================
    
    /**
     * Updates the status of a project
     * 
     * This is a critical operation that:
     * - Validates sign-off completion before allowing status changes
     * - Records status history for audit trail
     * - Sends notifications to project creator
     * - Handles rejection reasons if status is REJECTED
     * 
     * Sign-off validation: If email approvals exist, they must all be
     * responded to before status can be changed (except for SIGN_OFF status itself).
     * 
     * @param projectId Database ID of the project
     * @param statusUpdate DTO containing new status and optional rejection reason
     * @param adminId ID of the admin updating the status
     * @return Updated project as DTO
     * @throws RuntimeException if sign-off not complete or project not found
     */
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
        
        // Note: Thank you emails are sent automatically when approval responses are received
        // via the scheduled email fetching task, not when project status is updated
        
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
    
    // ==================== DTO CONVERSION ====================
    
    /**
     * Converts a Project entity to a ProjectDTO
     * 
     * This method handles:
     * - Basic field mapping
     * - Attachment conversion
     * - Status history lookup for rejection reasons
     * - Formatting of updatedBy name from email
     * - Status update timestamp retrieval
     * 
     * @param project Project entity to convert
     * @return ProjectDTO with all relevant data
     */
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
        
        // Retrieve rejection reason if project status is REJECTED
        // This looks up the most recent rejection in status history
        if ("REJECTED".equals(project.getStatus())) {
            List<StatusHistory> rejectionHistory = statusHistoryRepository.findRejectionHistoryByProjectId(project.getId());
            if (!rejectionHistory.isEmpty()) {
                dto.setRejectionReason(rejectionHistory.get(0).getRejectionReason());
            }
        }
        
        // Retrieve the latest status update information
        // This includes who updated the status and when it was updated
        List<StatusHistory> latestHistory = statusHistoryRepository.findLatestByProjectId(project.getId());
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
        
        // Convert attachment entities to DTOs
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
        
        // Count email approvals for this project
        Long emailApprovalsCount = emailNotificationRepository.countByProjectId(project.getId());
        dto.setEmailApprovalsCount(emailApprovalsCount != null ? emailApprovalsCount.intValue() : 0);
        
        return dto;
    }
}
