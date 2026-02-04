package com.fnb.tracking.controller;

import com.fnb.tracking.dto.EmailNotificationDTO;
import com.fnb.tracking.dto.ProjectDTO;
import com.fnb.tracking.dto.SignOffRequestDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.UserRepository;
import com.fnb.tracking.security.JwtUtil;
import com.fnb.tracking.service.EmailNotificationService;
import com.fnb.tracking.service.ProjectService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/projects")
@CrossOrigin(origins = "http://localhost:3000")
public class ProjectController {
    
    private static final Logger logger = LoggerFactory.getLogger(ProjectController.class);
    
    @Autowired
    private ProjectService projectService;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private EmailNotificationService emailNotificationService;
    
    private Long getCurrentUserId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new RuntimeException("Missing or invalid authorization header");
        }
        String token = authHeader.substring(7);
        String fNumber = jwtUtil.extractFNumber(token);
        User user = userRepository.findByFNumber(fNumber).orElseThrow();
        return user.getId();
    }
    
    @PostMapping
    public ResponseEntity<?> createProject(@RequestBody ProjectDTO dto, HttpServletRequest request) {
        try {
            Long userId = getCurrentUserId(request);
            String token = request.getHeader("Authorization").substring(7);
            String loggedByName = jwtUtil.extractDisplayName(token);
            ProjectDTO created = projectService.createProject(dto, userId, loggedByName);
            return ResponseEntity.ok(created);
        } catch (RuntimeException e) {
            // Handle duplicate project name error
            if (e.getMessage() != null && e.getMessage().contains("already exists")) {
                return ResponseEntity.status(400)
                    .body(Map.of("message", e.getMessage(), "error", "DUPLICATE_PROJECT_NAME"));
            }
            // Re-throw other exceptions
            throw e;
        }
    }
    
    @GetMapping
    public ResponseEntity<List<ProjectDTO>> getProjects(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        
        List<ProjectDTO> projects;
        if ("ADMIN".equals(role)) {
            projects = projectService.getAllProjects();
        } else {
            Long userId = getCurrentUserId(request);
            projects = projectService.getUserProjects(userId);
        }
        
        return ResponseEntity.ok(projects);
    }
    
    @GetMapping("/my-projects")
    public ResponseEntity<List<ProjectDTO>> getMyProjects(HttpServletRequest request) {
        // Always return user's own projects, regardless of role (for LogProject screen)
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> projects = projectService.getUserProjects(userId);
        return ResponseEntity.ok(projects);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<ProjectDTO> getProject(@PathVariable Long id) {
        ProjectDTO project = projectService.getProjectById(id);
        return ResponseEntity.ok(project);
    }
    
    @GetMapping("/search/{projectId}")
    public ResponseEntity<ProjectDTO> getProjectByProjectId(@PathVariable String projectId) {
        ProjectDTO project = projectService.getProjectByProjectId(projectId);
        return ResponseEntity.ok(project);
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<ProjectDTO> updateProject(@PathVariable Long id, @RequestBody ProjectDTO dto, HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        try {
            ProjectDTO updated = projectService.updateProject(id, dto, userId);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    @PutMapping("/{id}/status")
    public ResponseEntity<ProjectDTO> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateDTO statusUpdate, HttpServletRequest request) {
        logger.info("=== UPDATE PROJECT STATUS ENDPOINT CALLED ===");
        logger.info("Project ID: {}", id);
        logger.info("New Status: {}", statusUpdate.getStatus());
        logger.info("Rejection Reason: {}", statusUpdate.getRejectionReason());
        
        try {
            Long adminId = getCurrentUserId(request);
            logger.info("Admin ID: {}", adminId);
            
            ProjectDTO updated = projectService.updateProjectStatus(id, statusUpdate, adminId);
            
            logger.info("=== PROJECT STATUS UPDATED SUCCESSFULLY ===");
            logger.info("Project ID: {}", updated.getProjectId());
            logger.info("New Status: {}", updated.getStatus());
            
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            logger.error("=== ERROR UPDATING PROJECT STATUS ===");
            logger.error("Project ID: {}", id);
            logger.error("Exception: {}", e.getMessage(), e);
            return ResponseEntity.status(400).body(null);
        } catch (Exception e) {
            logger.error("=== UNEXPECTED ERROR UPDATING PROJECT STATUS ===");
            logger.error("Project ID: {}", id);
            logger.error("Exception: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(null);
        }
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<ProjectDTO> deleteProject(@PathVariable Long id, @RequestBody DeleteProjectRequest deleteRequest, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        if (!"ADMIN".equals(role)) {
            return ResponseEntity.status(403).build();
        }
        Long adminId = getCurrentUserId(request);
        try {
            ProjectDTO deleted = projectService.deleteProject(id, deleteRequest.getDeletionReason(), adminId);
            return ResponseEntity.ok(deleted);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    @GetMapping("/deleted")
    public ResponseEntity<List<ProjectDTO>> getDeletedProjects(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> deletedProjects = projectService.getDeletedProjects(userId, role);
        return ResponseEntity.ok(deletedProjects);
    }
    
    @GetMapping("/my-deleted")
    public ResponseEntity<List<ProjectDTO>> getMyDeletedProjects(HttpServletRequest request) {
        // Always return user's own deleted projects, regardless of role (for LogProject screen)
        Long userId = getCurrentUserId(request);
        List<ProjectDTO> deletedProjects = projectService.getDeletedProjects(userId, "NORMAL_USER");
        return ResponseEntity.ok(deletedProjects);
    }
    
    @PostMapping("/{id}/sign-off")
    public ResponseEntity<?> initiateSignOff(@PathVariable Long id, @RequestBody SignOffRequestDTO request, HttpServletRequest httpRequest) {
        System.err.println("==========================================");
        System.err.println("=== SIGN-OFF ENDPOINT CALLED ===");
        System.err.println("Project ID: " + id);
        System.err.println("Emails: " + request.getEmails());
        System.err.println("==========================================");
        logger.info("==========================================");
        logger.info("=== SIGN-OFF ENDPOINT CALLED ===");
        logger.info("Project ID: {}", id);
        logger.info("Emails: {}", request.getEmails());
        logger.info("==========================================");
        
        try {
            String authHeader = httpRequest.getHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                System.err.println("ERROR: Missing or invalid authorization header");
                logger.info("ERROR: Missing or invalid authorization header");
                return ResponseEntity.status(401).build();
            }
            String token = authHeader.substring(7);
            String role = jwtUtil.extractRole(token);
            System.err.println("User Role: " + role);
            logger.info("User Role: {}", role);
            if (!"ADMIN".equals(role)) {
                System.err.println("ERROR: User is not ADMIN");
                logger.info("ERROR: User is not ADMIN");
                return ResponseEntity.status(403).body(Map.of("message", "Only admins can initiate sign-off"));
            }
            
            Long adminId = getCurrentUserId(httpRequest);
            System.err.println("Admin ID: " + adminId);
            System.err.println("Calling emailNotificationService.createSignOffEmails...");
            logger.info("Admin ID: {}", adminId);
            logger.info("Calling emailNotificationService.createSignOffEmails...");
            logger.info("Email list: {}", request.getEmails());
            
            List<EmailNotificationDTO> notifications = emailNotificationService.createSignOffEmails(id, null, request.getEmails(), adminId);
            
            System.err.println("Sign-off emails created successfully. Count: " + notifications.size());
            logger.info("=== SIGN-OFF EMAILS CREATED SUCCESSFULLY ===");
            logger.info("Total notifications created: {}", notifications.size());
            
            // Log each notification
            for (int i = 0; i < notifications.size(); i++) {
                EmailNotificationDTO notif = notifications.get(i);
                logger.info("Notification {}: recipient={}, status={}, eid={}", 
                    i + 1, notif.getRecipientEmail(), notif.getEmailStatus(), notif.getEmailServiceId());
            }
            
            return ResponseEntity.ok(Map.of(
                "message", "Sign-off emails initiated", 
                "notifications", notifications,
                "success", true
            ));
        } catch (RuntimeException e) {
            System.err.println("ERROR in sign-off endpoint: " + e.getMessage());
            e.printStackTrace();
            logger.error("=== ERROR IN SIGN-OFF ENDPOINT ===");
            logger.error("Project ID: {}", id);
            logger.error("Exception type: {}", e.getClass().getName());
            logger.error("Exception message: {}", e.getMessage());
            logger.error("Stack trace:", e);
            return ResponseEntity.status(400).body(Map.of("message", e.getMessage(), "success", false));
        } catch (Exception e) {
            logger.error("=== UNEXPECTED ERROR IN SIGN-OFF ENDPOINT ===");
            logger.error("Project ID: {}", id);
            logger.error("Exception type: {}", e.getClass().getName());
            logger.error("Exception message: {}", e.getMessage());
            logger.error("Stack trace:", e);
            return ResponseEntity.status(500).body(Map.of("message", "Internal server error: " + e.getMessage(), "success", false));
        }
    }
    
    @GetMapping("/{id}/sign-off/status")
    public ResponseEntity<?> getSignOffStatus(@PathVariable Long id) {
        try {
            boolean isComplete = emailNotificationService.isSignOffComplete(id, null);
            List<EmailNotificationDTO> notifications = emailNotificationService.getEmailNotifications(id, null);
            return ResponseEntity.ok(Map.of("isComplete", isComplete, "notifications", notifications));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("message", "Error checking sign-off status"));
        }
    }
    
    public static class DeleteProjectRequest {
        private String deletionReason;
        
        public String getDeletionReason() {
            return deletionReason;
        }
        
        public void setDeletionReason(String deletionReason) {
            this.deletionReason = deletionReason;
        }
    }
}
