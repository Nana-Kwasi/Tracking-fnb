package com.fnb.tracking.dto;

import java.time.LocalDateTime;

public class EmailNotificationDTO {
    private Long id;
    private Long projectId;
    private Long changeRequestId;
    private String recipientEmail;
    private String emailStatus;
    private LocalDateTime emailSentAt;
    private LocalDateTime emailRespondedAt;
    private String responseData;
    private Integer sequenceNumber;
    private String initiatedByFNumber;
    private String approvalRequestId;
    private String emailServiceId; // eid from email service
    private String replyFromEmail; // Email that actually replied (may differ from recipient_email)
    private String decision; // APPROVED, REJECTED, etc.
    private String decisionReason; // Reason/remark for the decision
    private LocalDateTime acknowledgedAt; // When we acknowledged the message
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    public EmailNotificationDTO() {}
    
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public Long getChangeRequestId() { return changeRequestId; }
    public void setChangeRequestId(Long changeRequestId) { this.changeRequestId = changeRequestId; }
    public String getRecipientEmail() { return recipientEmail; }
    public void setRecipientEmail(String recipientEmail) { this.recipientEmail = recipientEmail; }
    public String getEmailStatus() { return emailStatus; }
    public void setEmailStatus(String emailStatus) { this.emailStatus = emailStatus; }
    public LocalDateTime getEmailSentAt() { return emailSentAt; }
    public void setEmailSentAt(LocalDateTime emailSentAt) { this.emailSentAt = emailSentAt; }
    public LocalDateTime getEmailRespondedAt() { return emailRespondedAt; }
    public void setEmailRespondedAt(LocalDateTime emailRespondedAt) { this.emailRespondedAt = emailRespondedAt; }
    public String getResponseData() { return responseData; }
    public void setResponseData(String responseData) { this.responseData = responseData; }
    public Integer getSequenceNumber() { return sequenceNumber; }
    public void setSequenceNumber(Integer sequenceNumber) { this.sequenceNumber = sequenceNumber; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    
    // New fields for email service integration
    public String getInitiatedByFNumber() { return initiatedByFNumber; }
    public void setInitiatedByFNumber(String initiatedByFNumber) { this.initiatedByFNumber = initiatedByFNumber; }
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
}

