package com.fnb.tracking.controller;

import com.fnb.tracking.dto.ChangeRequestDTO;
import com.fnb.tracking.dto.EmailNotificationDTO;
import com.fnb.tracking.dto.SignOffRequestDTO;
import com.fnb.tracking.dto.StatusUpdateDTO;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.UserRepository;
import com.fnb.tracking.security.JwtUtil;
import com.fnb.tracking.service.ChangeRequestService;
import com.fnb.tracking.service.EmailNotificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/change-requests")
@CrossOrigin(origins = "http://localhost:3000")
public class ChangeRequestController {
    
    private static final Logger logger = LoggerFactory.getLogger(ChangeRequestController.class);
    
    @Autowired
    private ChangeRequestService changeRequestService;
    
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
    public ResponseEntity<ChangeRequestDTO> createChangeRequest(@RequestBody ChangeRequestDTO dto, HttpServletRequest request) {
        Long userId = getCurrentUserId(request);
        String token = request.getHeader("Authorization").substring(7);
        String loggedByName = jwtUtil.extractDisplayName(token);
        ChangeRequestDTO created = changeRequestService.createChangeRequest(dto, userId, loggedByName);
        return ResponseEntity.ok(created);
    }
    
    @GetMapping
    public ResponseEntity<List<ChangeRequestDTO>> getChangeRequests(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        
        List<ChangeRequestDTO> changeRequests;
        if ("ADMIN".equals(role)) {
            changeRequests = changeRequestService.getAllChangeRequests();
        } else {
            Long userId = getCurrentUserId(request);
            changeRequests = changeRequestService.getUserChangeRequests(userId);
        }
        
        return ResponseEntity.ok(changeRequests);
    }
    
    @GetMapping("/my-change-requests")
    public ResponseEntity<List<ChangeRequestDTO>> getMyChangeRequests(HttpServletRequest request) {
        // Always return user's own change requests, regardless of role (for LogProject screen)
        Long userId = getCurrentUserId(request);
        List<ChangeRequestDTO> changeRequests = changeRequestService.getUserChangeRequests(userId);
        return ResponseEntity.ok(changeRequests);
    }
    
    @GetMapping("/project/{projectId}")
    public ResponseEntity<List<ChangeRequestDTO>> getChangeRequestsByProject(@PathVariable Long projectId) {
        List<ChangeRequestDTO> changeRequests = changeRequestService.getChangeRequestsByProject(projectId);
        return ResponseEntity.ok(changeRequests);
    }
    
    @GetMapping("/search/{changeRequestId}")
    public ResponseEntity<ChangeRequestDTO> getChangeRequestByChangeRequestId(@PathVariable String changeRequestId) {
        ChangeRequestDTO changeRequest = changeRequestService.getChangeRequestByChangeRequestId(changeRequestId);
        return ResponseEntity.ok(changeRequest);
    }
    
    @PutMapping("/{id}/status")
    public ResponseEntity<ChangeRequestDTO> updateStatus(@PathVariable Long id, @RequestBody StatusUpdateDTO statusUpdate, HttpServletRequest request) {
        Long adminId = getCurrentUserId(request);
        ChangeRequestDTO updated = changeRequestService.updateChangeRequestStatus(id, statusUpdate, adminId);
        return ResponseEntity.ok(updated);
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteChangeRequest(@PathVariable Long id, @RequestBody(required = false) DeleteChangeRequestRequest deleteRequest, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }
        String token = authHeader.substring(7);
        String role = jwtUtil.extractRole(token);
        if (!"ADMIN".equals(role)) {
            return ResponseEntity.status(403).build();
        }
        try {
            changeRequestService.deleteChangeRequest(id);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    @PostMapping("/{id}/sign-off")
    public ResponseEntity<?> initiateSignOff(@PathVariable Long id, @RequestBody SignOffRequestDTO request, HttpServletRequest httpRequest) {
        logger.error("==========================================");
        logger.error("=== CHANGE REQUEST SIGN-OFF ENDPOINT CALLED ===");
        logger.error("Change Request ID: {}", id);
        logger.error("Emails: {}", request.getEmails());
        logger.error("==========================================");
        
        try {
            String authHeader = httpRequest.getHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                logger.error("ERROR: Missing or invalid authorization header");
                return ResponseEntity.status(401).build();
            }
            String token = authHeader.substring(7);
            String role = jwtUtil.extractRole(token);
            logger.error("User Role: {}", role);
            if (!"ADMIN".equals(role)) {
                logger.error("ERROR: User is not ADMIN");
                return ResponseEntity.status(403).body(java.util.Map.of("message", "Only admins can initiate sign-off"));
            }
            
            Long adminId = getCurrentUserId(httpRequest);
            logger.error("Admin ID: {}", adminId);
            logger.error("Calling emailNotificationService.createSignOffEmails...");
            List<EmailNotificationDTO> notifications = emailNotificationService.createSignOffEmails(null, id, request.getEmails(), adminId);
            logger.error("Sign-off emails created successfully. Count: {}", notifications.size());
            return ResponseEntity.ok(java.util.Map.of("message", "Sign-off emails initiated", "notifications", notifications));
        } catch (RuntimeException e) {
            logger.error("ERROR in change request sign-off endpoint: {}", e.getMessage(), e);
            return ResponseEntity.status(400).body(java.util.Map.of("message", e.getMessage()));
        }
    }
    
    @GetMapping("/{id}/sign-off/status")
    public ResponseEntity<?> getSignOffStatus(@PathVariable Long id) {
        try {
            boolean isComplete = emailNotificationService.isSignOffComplete(null, id);
            List<EmailNotificationDTO> notifications = emailNotificationService.getEmailNotifications(null, id);
            return ResponseEntity.ok(java.util.Map.of("isComplete", isComplete, "notifications", notifications));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(java.util.Map.of("message", "Error checking sign-off status"));
        }
    }
    
    public static class DeleteChangeRequestRequest {
        private String deletionReason;
        
        public String getDeletionReason() {
            return deletionReason;
        }
        
        public void setDeletionReason(String deletionReason) {
            this.deletionReason = deletionReason;
        }
    }
}
