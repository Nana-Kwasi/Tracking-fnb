package com.fnb.tracking.controller;

import com.fnb.tracking.model.EmailNotification;
import com.fnb.tracking.model.User;
import com.fnb.tracking.repository.EmailNotificationRepository;
import com.fnb.tracking.repository.UserRepository;
import com.fnb.tracking.security.JwtUtil;
import com.fnb.tracking.service.EmailNotificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/approvals")
@CrossOrigin(origins = "http://localhost:3000")
public class ApprovalController {
    
    private static final Logger logger = LoggerFactory.getLogger(ApprovalController.class);
    
    @Autowired
    private EmailNotificationRepository emailNotificationRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private EmailNotificationService emailNotificationService;
    
    private String getCurrentUserEmail(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new RuntimeException("Missing or invalid authorization header");
        }
        String token = authHeader.substring(7);
        try {
            var claims = jwtUtil.extractAllClaims(token);
            Object emailObj = claims.get("email");
            if (emailObj != null) {
                String email = emailObj.toString().trim();
                return email;
            }
        } catch (Exception e) {
            // Silent error handling
        }
        throw new RuntimeException("Unable to extract user email from token");
    }
    
    @GetMapping("/pending")
    public ResponseEntity<List<Map<String, Object>>> getPendingApprovals(HttpServletRequest request) {
        try {
            String userEmail = getCurrentUserEmail(request);
            
            // Get all notifications for this email (case-insensitive)
            List<EmailNotification> allNotifications = emailNotificationRepository
                .findByRecipientEmailOrderByCreatedAtDesc(userEmail);
            
            // Filter:
            // - pending = decision AND decision_reason are both null/empty
            // - must have a project or change request to approve
            // - must NOT already be marked as RESPONDED (manual/email approval done)
            List<EmailNotification> pendingNotifications = allNotifications.stream()
                .filter(n -> {
                    // Skip already responded notifications
                    if (n.getEmailStatus() == EmailNotification.EmailStatus.RESPONDED) {
                        return false;
                    }
                    
                    String decision = n.getDecision();
                    String reason = n.getDecisionReason();
                    boolean hasDecision = decision != null && !decision.trim().isEmpty();
                    boolean hasReason = reason != null && !reason.trim().isEmpty();
                    boolean isPending = !hasDecision && !hasReason;
                    
                    // Must have a project or change request to approve
                    boolean hasProjectOrCR = n.getProject() != null || n.getChangeRequest() != null;
                    
                    return isPending && hasProjectOrCR;
                })
                .collect(Collectors.toList());
            
            List<Map<String, Object>> approvals = pendingNotifications.stream().map(notif -> {
                Map<String, Object> approval = new HashMap<>();
                approval.put("id", notif.getId());
                approval.put("approvalRequestId", notif.getApprovalRequestId());
                approval.put("recipientEmail", notif.getRecipientEmail());
                approval.put("emailStatus", notif.getEmailStatus().name());
                approval.put("createdAt", notif.getCreatedAt());
                approval.put("emailSentAt", notif.getEmailSentAt());
                
                if (notif.getProject() != null) {
                    Map<String, Object> project = new HashMap<>();
                    project.put("id", notif.getProject().getId());
                    project.put("projectId", notif.getProject().getProjectId());
                    project.put("title", notif.getProject().getProjectName());
                    project.put("description", notif.getProject().getDescription());
                    project.put("status", notif.getProject().getStatus());
                    approval.put("project", project);
                }
                
                if (notif.getChangeRequest() != null) {
                    Map<String, Object> changeRequest = new HashMap<>();
                    changeRequest.put("id", notif.getChangeRequest().getId());
                    changeRequest.put("changeRequestId", notif.getChangeRequest().getChangeRequestId());
                    changeRequest.put("title", notif.getChangeRequest().getRequestedFeature());
                    changeRequest.put("description", notif.getChangeRequest().getReasonForChange());
                    changeRequest.put("status", notif.getChangeRequest().getStatus());
                    approval.put("changeRequest", changeRequest);
                }
                
                return approval;
            }).collect(Collectors.toList());
            
            return ResponseEntity.ok(approvals);
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }
    
    @PostMapping("/{id}/approve")
    public ResponseEntity<Map<String, Object>> approve(@PathVariable Long id, 
                                                         @RequestBody Map<String, String> requestBody,
                                                         HttpServletRequest request) {
        try {
            String userEmail = getCurrentUserEmail(request);
            
            EmailNotification notification = emailNotificationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Notification not found"));
            
            if (!notification.getRecipientEmail().equalsIgnoreCase(userEmail)) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized to approve this notification"));
            }
            
            // Only block if already responded; otherwise allow manual decision
            if (notification.getEmailStatus() == EmailNotification.EmailStatus.RESPONDED) {
                return ResponseEntity.status(400).body(Map.of("error", "Notification has already been responded to"));
            }
            
            // Get decision reason from request (required field)
            String decisionReason = requestBody.getOrDefault("remark", "");
            if (decisionReason == null || decisionReason.trim().isEmpty()) {
                return ResponseEntity.status(400).body(Map.of("error", "Decision reason is required"));
            }
            decisionReason = decisionReason.trim();
            
            notification.setDecision("APPROVED");
            notification.setDecisionReason(decisionReason);
            notification.setReplyFromEmail(userEmail);
            notification.setReplyToEmail(userEmail);
            notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
            notification.setEmailRespondedAt(LocalDateTime.now());
            
            emailNotificationRepository.save(notification);
            
            if (notification.getProject() != null) {
                try {
                    emailNotificationService.updateProjectStatusFromEmail(
                        notification.getProject().getId(), 
                        "APPROVED", 
                        decisionReason
                    );
                } catch (Exception e) {
                    // Silent error handling
                }
            } else if (notification.getChangeRequest() != null) {
                try {
                    emailNotificationService.updateChangeRequestStatusFromEmail(
                        notification.getChangeRequest().getId(), 
                        "APPROVED", 
                        decisionReason
                    );
                } catch (Exception e) {
                    // Silent error handling
                }
            }
            
            return ResponseEntity.ok(Map.of("success", true, "message", "Approval submitted successfully"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
    
    @PostMapping("/{id}/reject")
    public ResponseEntity<Map<String, Object>> reject(@PathVariable Long id, 
                                                       @RequestBody Map<String, String> requestBody,
                                                       HttpServletRequest request) {
        try {
            String userEmail = getCurrentUserEmail(request);
            
            EmailNotification notification = emailNotificationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Notification not found"));
            
            if (!notification.getRecipientEmail().equalsIgnoreCase(userEmail)) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized to reject this notification"));
            }
            
            // Only block if already responded; otherwise allow manual decision
            if (notification.getEmailStatus() == EmailNotification.EmailStatus.RESPONDED) {
                return ResponseEntity.status(400).body(Map.of("error", "Notification has already been responded to"));
            }
            
            // Get decision reason from request (required field for rejection)
            String decisionReason = requestBody.getOrDefault("remark", "");
            if (decisionReason == null || decisionReason.trim().isEmpty()) {
                return ResponseEntity.status(400).body(Map.of("error", "Decision reason is required"));
            }
            decisionReason = decisionReason.trim();
            
            notification.setDecision("REJECTED");
            notification.setDecisionReason(decisionReason);
            notification.setReplyFromEmail(userEmail);
            notification.setReplyToEmail(userEmail);
            notification.setEmailStatus(EmailNotification.EmailStatus.RESPONDED);
            notification.setEmailRespondedAt(LocalDateTime.now());
            
            emailNotificationRepository.save(notification);
            
            if (notification.getProject() != null) {
                try {
                    emailNotificationService.updateProjectStatusFromEmail(
                        notification.getProject().getId(), 
                        "REJECTED", 
                        decisionReason
                    );
                } catch (Exception e) {
                    // Silent error handling
                }
            } else if (notification.getChangeRequest() != null) {
                try {
                    emailNotificationService.updateChangeRequestStatusFromEmail(
                        notification.getChangeRequest().getId(), 
                        "REJECTED", 
                        decisionReason
                    );
                } catch (Exception e) {
                    // Silent error handling
                }
            }
            
            return ResponseEntity.ok(Map.of("success", true, "message", "Rejection submitted successfully"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}

