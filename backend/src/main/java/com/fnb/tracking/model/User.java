package com.fnb.tracking.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * User Entity
 * 
 * Represents a user account in the system. Each user has:
 * - A unique F-number (employee identifier)
 * - A role (ADMIN, NORMAL_USER, or REVIEWER)
 * - Email address (optional, used for notifications)
 * - Active status flag
 * 
 * The REVIEWER role is dynamically assigned based on pending email approvals
 * and is not permanently stored in the database.
 * 
 * Maps to the "users" table in the database.
 */
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "f_number", unique = true, nullable = false)
    private String fNumber;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
    
    @Column(name = "is_active")
    private Boolean isActive = true;
    
    @Column(name = "email")
    private String email;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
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
     * User roles in the system
     * - ADMIN: Full system access
     * - NORMAL_USER: Can create and view own projects
     * - REVIEWER: Can approve/reject projects (dynamically assigned)
     */
    public enum Role {
        ADMIN,        // Administrator with full access
        NORMAL_USER,  // Regular user who can create projects
        REVIEWER      // User with pending approvals (dynamically assigned)
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFNumber() { return fNumber; }
    public void setFNumber(String fNumber) { this.fNumber = fNumber; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
