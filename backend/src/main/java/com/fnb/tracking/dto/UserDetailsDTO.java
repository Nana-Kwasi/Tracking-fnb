package com.fnb.tracking.dto;

import java.time.LocalDateTime;
import java.util.List;

public class UserDetailsDTO {
    private Long id;
    private String fNumber;
    private String name;
    private String role;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    // Statistics
    private Long totalProjects;
    private Long totalChangeRequests;
    private Long totalActivities;
    
    // Last activity
    private LocalDateTime lastLogin;
    private ProjectDTO lastProject;
    private ChangeRequestDTO lastChangeRequest;
    private LocalDateTime lastActivity;
    
    // Lists
    private List<ProjectDTO> recentProjects;
    private List<ChangeRequestDTO> recentChangeRequests;
    private List<ActivityDTO> recentActivities;
    
    public UserDetailsDTO() {}
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFNumber() { return fNumber; }
    public void setFNumber(String fNumber) { this.fNumber = fNumber; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public Long getTotalProjects() { return totalProjects; }
    public void setTotalProjects(Long totalProjects) { this.totalProjects = totalProjects; }
    public Long getTotalChangeRequests() { return totalChangeRequests; }
    public void setTotalChangeRequests(Long totalChangeRequests) { this.totalChangeRequests = totalChangeRequests; }
    public Long getTotalActivities() { return totalActivities; }
    public void setTotalActivities(Long totalActivities) { this.totalActivities = totalActivities; }
    public LocalDateTime getLastLogin() { return lastLogin; }
    public void setLastLogin(LocalDateTime lastLogin) { this.lastLogin = lastLogin; }
    public ProjectDTO getLastProject() { return lastProject; }
    public void setLastProject(ProjectDTO lastProject) { this.lastProject = lastProject; }
    public ChangeRequestDTO getLastChangeRequest() { return lastChangeRequest; }
    public void setLastChangeRequest(ChangeRequestDTO lastChangeRequest) { this.lastChangeRequest = lastChangeRequest; }
    public LocalDateTime getLastActivity() { return lastActivity; }
    public void setLastActivity(LocalDateTime lastActivity) { this.lastActivity = lastActivity; }
    public List<ProjectDTO> getRecentProjects() { return recentProjects; }
    public void setRecentProjects(List<ProjectDTO> recentProjects) { this.recentProjects = recentProjects; }
    public List<ChangeRequestDTO> getRecentChangeRequests() { return recentChangeRequests; }
    public void setRecentChangeRequests(List<ChangeRequestDTO> recentChangeRequests) { this.recentChangeRequests = recentChangeRequests; }
    public List<ActivityDTO> getRecentActivities() { return recentActivities; }
    public void setRecentActivities(List<ActivityDTO> recentActivities) { this.recentActivities = recentActivities; }
    
    public static class ActivityDTO {
        private String actionType;
        private String entityType;
        private String description;
        private LocalDateTime createdAt;
        private String ipAddress;
        
        public ActivityDTO() {}
        
        public String getActionType() { return actionType; }
        public void setActionType(String actionType) { this.actionType = actionType; }
        public String getEntityType() { return entityType; }
        public void setEntityType(String entityType) { this.entityType = entityType; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
        public String getIpAddress() { return ipAddress; }
        public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    }
}

