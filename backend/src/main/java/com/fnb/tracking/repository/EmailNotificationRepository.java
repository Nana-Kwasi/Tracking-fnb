package com.fnb.tracking.repository;

import com.fnb.tracking.model.EmailNotification;
import com.fnb.tracking.model.EmailNotification.EmailStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmailNotificationRepository extends JpaRepository<EmailNotification, Long> {
    
    List<EmailNotification> findByProjectId(Long projectId);
    
    List<EmailNotification> findByChangeRequestId(Long changeRequestId);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.project.id = :projectId ORDER BY e.sequenceNumber ASC")
    List<EmailNotification> findByProjectIdOrderBySequence(@Param("projectId") Long projectId);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.changeRequest.id = :changeRequestId ORDER BY e.sequenceNumber ASC")
    List<EmailNotification> findByChangeRequestIdOrderBySequence(@Param("changeRequestId") Long changeRequestId);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.project.id = :projectId AND e.emailStatus = :status ORDER BY e.sequenceNumber ASC")
    List<EmailNotification> findByProjectIdAndStatus(@Param("projectId") Long projectId, @Param("status") EmailStatus status);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.changeRequest.id = :changeRequestId AND e.emailStatus = :status ORDER BY e.sequenceNumber ASC")
    List<EmailNotification> findByChangeRequestIdAndStatus(@Param("changeRequestId") Long changeRequestId, @Param("status") EmailStatus status);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.project.id = :projectId AND e.sequenceNumber = :sequenceNumber")
    Optional<EmailNotification> findByProjectIdAndSequence(@Param("projectId") Long projectId, @Param("sequenceNumber") Integer sequenceNumber);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.changeRequest.id = :changeRequestId AND e.sequenceNumber = :sequenceNumber")
    Optional<EmailNotification> findByChangeRequestIdAndSequence(@Param("changeRequestId") Long changeRequestId, @Param("sequenceNumber") Integer sequenceNumber);
    
    // Count only SIGN_OFF approval emails that have been responded to
    @Query("SELECT COUNT(e) FROM EmailNotification e WHERE e.project.id = :projectId AND e.emailStatus = 'RESPONDED' AND (e.emailType = 'SIGN_OFF' OR e.emailType = 'APPROVAL' OR e.emailType = 'REPLY' OR e.approvalRequestId IS NOT NULL)")
    Long countRespondedByProjectId(@Param("projectId") Long projectId);
    
    @Query("SELECT COUNT(e) FROM EmailNotification e WHERE e.changeRequest.id = :changeRequestId AND e.emailStatus = 'RESPONDED' AND (e.emailType = 'SIGN_OFF' OR e.emailType = 'APPROVAL' OR e.emailType = 'REPLY' OR e.approvalRequestId IS NOT NULL)")
    Long countRespondedByChangeRequestId(@Param("changeRequestId") Long changeRequestId);
    
    // Count only SIGN_OFF approval emails (exclude notification emails like MESSAGE, THANK_YOU)
    @Query("SELECT COUNT(e) FROM EmailNotification e WHERE e.project.id = :projectId AND (e.emailType = 'SIGN_OFF' OR e.emailType = 'APPROVAL' OR e.emailType = 'REPLY' OR e.approvalRequestId IS NOT NULL)")
    Long countByProjectId(@Param("projectId") Long projectId);
    
    @Query("SELECT COUNT(e) FROM EmailNotification e WHERE e.changeRequest.id = :changeRequestId AND (e.emailType = 'SIGN_OFF' OR e.emailType = 'APPROVAL' OR e.emailType = 'REPLY' OR e.approvalRequestId IS NOT NULL)")
    Long countByChangeRequestId(@Param("changeRequestId") Long changeRequestId);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.emailStatus IN ('PENDING', 'SENT') ORDER BY e.createdAt ASC")
    List<EmailNotification> findPendingNotifications();
    
    @Query("SELECT e FROM EmailNotification e WHERE e.approvalRequestId = :approvalRequestId AND e.recipientEmail = :recipientEmail")
    List<EmailNotification> findByApprovalRequestIdAndRecipientEmail(@Param("approvalRequestId") String approvalRequestId, @Param("recipientEmail") String recipientEmail);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.emailServiceId = :emailServiceId")
    List<EmailNotification> findByEmailServiceId(@Param("emailServiceId") String emailServiceId);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.approvalRequestId = :approvalRequestId")
    List<EmailNotification> findByApprovalRequestId(@Param("approvalRequestId") String approvalRequestId);
    
    @Query("SELECT e FROM EmailNotification e WHERE lower(trim(e.recipientEmail)) = lower(trim(:email)) ORDER BY e.createdAt DESC")
    List<EmailNotification> findByRecipientEmailOrderByCreatedAtDesc(@Param("email") String email);
    
    @Query("SELECT e FROM EmailNotification e WHERE e.recipientEmail = :email AND e.emailServiceId = :emailServiceId")
    List<EmailNotification> findByRecipientEmailAndEmailServiceId(@Param("email") String email, @Param("emailServiceId") String emailServiceId);
    
    @Query("SELECT COUNT(e) FROM EmailNotification e WHERE e.recipientEmail = :email AND e.emailStatus = :status")
    long countByRecipientEmailAndEmailStatus(@Param("email") String email, @Param("status") EmailStatus status);
}

