package com.fnb.tracking.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "email_notifications")
public class EmailNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne
    @JoinColumn(name = "project_id")
    private Project project;
    
    @ManyToOne
    @JoinColumn(name = "change_request_id")
    private ChangeRequest changeRequest;
    
    @Column(name = "recipient_email", nullable = false)
    private String recipientEmail;
    
    @Column(name = "email_address")
    private String emailAddress;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "email_status", nullable = false)
    private EmailStatus emailStatus = EmailStatus.PENDING;
    
    @Column(name = "email_sent_at")
    private LocalDateTime emailSentAt;
    
    @Column(name = "email_responded_at")
    private LocalDateTime emailRespondedAt;
    
    @Column(name = "response_data", columnDefinition = "TEXT")
    private String responseData;
    
    @Column(name = "sequence_number", nullable = false)
    private Integer sequenceNumber;
    
    @ManyToOne
    @JoinColumn(name = "initiated_by", nullable = false)
    private User initiatedBy;
    
    // Email service integration fields
    @Column(name = "approval_request_id")
    private String approvalRequestId; // Unique ID for this approval request
    
    @Column(name = "email_service_id")
    private String emailServiceId; // eid from email service response
    
    @Column(name = "reply_from_email")
    private String replyFromEmail; // Email that actually replied (may differ from recipient_email)
    
    @Column(name = "decision")
    private String decision; // APPROVED, REJECTED, etc.
    
    @Column(name = "decision_reason", columnDefinition = "TEXT")
    private String decisionReason; // Reason/remark for the decision
    
    @Column(name = "acknowledged_at")
    private LocalDateTime acknowledgedAt; // When we acknowledged the message
    
    // Additional email API response fields
    @Column(name = "email_type")
    private String emailType; // MESSAGE, SIGN_OFF, etc.
    
    @Column(name = "from_email")
    private String fromEmail; // Sender email from API
    
    @Column(name = "reply_to_email")
    private String replyToEmail; // Reply-to email from API
    
    @Column(name = "subject")
    private String subject; // Email subject
    
    @Column(name = "body", columnDefinition = "TEXT")
    private String body; // Email body
    
    @Column(name = "client_key")
    private String clientKey; // Client key from API response
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    public enum EmailStatus {
        PENDING, SENT, RESPONDED, FAILED
    }
    
    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public ChangeRequest getChangeRequest() { return changeRequest; }
    public void setChangeRequest(ChangeRequest changeRequest) { this.changeRequest = changeRequest; }
    public String getRecipientEmail() { return recipientEmail; }
    public void setRecipientEmail(String recipientEmail) { 
        this.recipientEmail = recipientEmail;
        // Keep email_address in sync if it exists
        if (this.emailAddress == null) {
            this.emailAddress = recipientEmail;
        }
    }
    public String getEmailAddress() { return emailAddress; }
    public void setEmailAddress(String emailAddress) { this.emailAddress = emailAddress; }
    public EmailStatus getEmailStatus() { return emailStatus; }
    public void setEmailStatus(EmailStatus emailStatus) { this.emailStatus = emailStatus; }
    public LocalDateTime getEmailSentAt() { return emailSentAt; }
    public void setEmailSentAt(LocalDateTime emailSentAt) { this.emailSentAt = emailSentAt; }
    public LocalDateTime getEmailRespondedAt() { return emailRespondedAt; }
    public void setEmailRespondedAt(LocalDateTime emailRespondedAt) { this.emailRespondedAt = emailRespondedAt; }
    public String getResponseData() { return responseData; }
    public void setResponseData(String responseData) { this.responseData = responseData; }
    public Integer getSequenceNumber() { return sequenceNumber; }
    public void setSequenceNumber(Integer sequenceNumber) { this.sequenceNumber = sequenceNumber; }
    public User getInitiatedBy() { return initiatedBy; }
    public void setInitiatedBy(User initiatedBy) { this.initiatedBy = initiatedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    
    // Email service integration getters and setters
    public String getApprovalRequestId() { return approvalRequestId; }
    public void setApprovalRequestId(String approvalRequestId) { this.approvalRequestId = approvalRequestId; }
    public String getEmailServiceId() { return emailServiceId; }
    public void setEmailServiceId(String emailServiceId) { this.emailServiceId = emailServiceId; }
    public String getReplyFromEmail() { return replyFromEmail; }
    public void setReplyFromEmail(String replyFromEmail) { this.replyFromEmail = replyFromEmail; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
    public LocalDateTime getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(LocalDateTime acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
    public String getEmailType() { return emailType; }
    public void setEmailType(String emailType) { this.emailType = emailType; }
    public String getFromEmail() { return fromEmail; }
    public void setFromEmail(String fromEmail) { this.fromEmail = fromEmail; }
    public String getReplyToEmail() { return replyToEmail; }
    public void setReplyToEmail(String replyToEmail) { this.replyToEmail = replyToEmail; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getClientKey() { return clientKey; }
    public void setClientKey(String clientKey) { this.clientKey = clientKey; }
}

