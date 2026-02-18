package com.fnb.tracking.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Project Entity
 * 
 * Represents a project request in the system. Each project has:
 * - A unique project ID (e.g., FNBPJ000123)
 * - Project details (name, department, branch, description, etc.)
 * - Status tracking (PENDING, ACCEPTED, REJECTED, etc.)
 * - Priority level (LOW, MEDIUM, HIGH)
 * - Soft delete capability (isDeleted flag)
 * - Relationships to change requests and attachments
 * 
 * Maps to the "projects" table in the database.
 */
@Entity
@Table(name = "projects")
public class Project {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "project_id", unique = true, nullable = false)
    private String projectId;
    
    @Column(name = "project_name", nullable = false)
    private String projectName;
    
    private String department;
    private String branch;
    private String description;
    
    @Column(name = "problem_statement", columnDefinition = "TEXT")
    private String problemStatement;
    
    @Column(name = "benefit", columnDefinition = "TEXT")
    private String benefit;
    
    @Column(name = "line_manager_name")
    private String lineManagerName;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "priority_level")
    private PriorityLevel priorityLevel;
    
    @Column(nullable = false)
    private String status = "PENDING";
    
    @ManyToOne
    @JoinColumn(name = "logged_by", nullable = false)
    private User loggedBy;
    
    @Column(name = "logged_by_name")
    private String loggedByName;
    
    @Column(name = "notification_email")
    private String notificationEmail; // Optional email for project notifications
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @Column(name = "is_deleted")
    private Boolean isDeleted = false;
    
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
    
    @ManyToOne
    @JoinColumn(name = "deleted_by")
    private User deletedBy;
    
    @Column(name = "deletion_reason", columnDefinition = "TEXT")
    private String deletionReason;
    
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL)
    private List<ChangeRequest> changeRequests;
    
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<Attachment> attachments;
    
    // ==================== JPA LIFECYCLE CALLBACKS ====================
    
    /**
     * Automatically sets creation and update timestamps when entity is first persisted
     */
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * Automatically updates the updatedAt timestamp whenever entity is modified
     */
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    // ==================== ENUMS ====================
    
    /**
     * Priority levels for projects
     */
    public enum PriorityLevel {
        LOW,    // Low priority projects
        MEDIUM, // Medium priority projects
        HIGH    // High priority projects
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getProblemStatement() { return problemStatement; }
    public void setProblemStatement(String problemStatement) { this.problemStatement = problemStatement; }
    public String getBenefit() { return benefit; }
    public void setBenefit(String benefit) { this.benefit = benefit; }
    public String getLineManagerName() { return lineManagerName; }
    public void setLineManagerName(String lineManagerName) { this.lineManagerName = lineManagerName; }
    public PriorityLevel getPriorityLevel() { return priorityLevel; }
    public void setPriorityLevel(PriorityLevel priorityLevel) { this.priorityLevel = priorityLevel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public User getLoggedBy() { return loggedBy; }
    public void setLoggedBy(User loggedBy) { this.loggedBy = loggedBy; }
    public String getLoggedByName() { return loggedByName; }
    public void setLoggedByName(String loggedByName) { this.loggedByName = loggedByName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public List<ChangeRequest> getChangeRequests() { return changeRequests; }
    public void setChangeRequests(List<ChangeRequest> changeRequests) { this.changeRequests = changeRequests; }
    public List<Attachment> getAttachments() { return attachments; }
    public void setAttachments(List<Attachment> attachments) { this.attachments = attachments; }
    public Boolean getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Boolean isDeleted) { this.isDeleted = isDeleted; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public User getDeletedBy() { return deletedBy; }
    public void setDeletedBy(User deletedBy) { this.deletedBy = deletedBy; }
    public String getDeletionReason() { return deletionReason; }
    public void setDeletionReason(String deletionReason) { this.deletionReason = deletionReason; }
    public String getNotificationEmail() { return notificationEmail; }
    public void setNotificationEmail(String notificationEmail) { this.notificationEmail = notificationEmail; }
}
