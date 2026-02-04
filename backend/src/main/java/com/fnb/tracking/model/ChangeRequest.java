package com.fnb.tracking.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "change_requests")
public class ChangeRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "change_request_id", unique = true, nullable = false, length = 20)
    private String changeRequestId;
    
    @ManyToOne
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;
    
    @Column(name = "requested_feature", nullable = false, columnDefinition = "TEXT")
    private String requestedFeature;
    
    @Column(name = "reason_for_change", columnDefinition = "TEXT")
    private String reasonForChange;
    
    @Column(name = "impact_level")
    private String impactLevel;
    
    @Column(nullable = false)
    private String status = "PENDING";
    
    @ManyToOne
    @JoinColumn(name = "logged_by", nullable = false)
    private User loggedBy;
    
    @Column(name = "logged_by_name")
    private String loggedByName;
    
    @Column(name = "line_manager_name")
    private String lineManagerName;
    
    @Column(name = "notification_email")
    private String notificationEmail; // Optional email for change request notifications
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @OneToMany(mappedBy = "changeRequest", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<Attachment> attachments;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getChangeRequestId() { return changeRequestId; }
    public void setChangeRequestId(String changeRequestId) { this.changeRequestId = changeRequestId; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public String getRequestedFeature() { return requestedFeature; }
    public void setRequestedFeature(String requestedFeature) { this.requestedFeature = requestedFeature; }
    public String getReasonForChange() { return reasonForChange; }
    public void setReasonForChange(String reasonForChange) { this.reasonForChange = reasonForChange; }
    public String getImpactLevel() { return impactLevel; }
    public void setImpactLevel(String impactLevel) { this.impactLevel = impactLevel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public User getLoggedBy() { return loggedBy; }
    public void setLoggedBy(User loggedBy) { this.loggedBy = loggedBy; }
    public String getLoggedByName() { return loggedByName; }
    public void setLoggedByName(String loggedByName) { this.loggedByName = loggedByName; }
    public String getLineManagerName() { return lineManagerName; }
    public void setLineManagerName(String lineManagerName) { this.lineManagerName = lineManagerName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public List<Attachment> getAttachments() { return attachments; }
    public void setAttachments(List<Attachment> attachments) { this.attachments = attachments; }
    public String getNotificationEmail() { return notificationEmail; }
    public void setNotificationEmail(String notificationEmail) { this.notificationEmail = notificationEmail; }
}
