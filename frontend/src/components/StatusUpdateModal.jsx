import { useState, useEffect } from 'react'
import api from '../services/api'
import { useToast } from '../context/ToastContext'
import Spinner from './Spinner'
import './Modal.css'

const STATUS_OPTIONS = [
  'PENDING', 'SIGN_OFF', 'ACCEPTED', 'REJECTED', 'DISCUSSION', 'DOCUMENTATION',
  'DEVELOPERS_DISCUSSION', 'TESTING', 'INT', 'QA', 'UAT',
  'QA_SIGN_OFF_IN_PROGRESS', 'QA_SIGN_OFF_COMPLETE',
  'RELEASE_NOTES_PREPARED', 'RELEASED_TO_PRODUCTION'
]

const StatusUpdateModal = ({ id, isChangeRequest, onClose, onSuccess, signOffComplete = true }) => {
  const { showSuccess } = useToast()
  const [status, setStatus] = useState('')
  const [rejectionReason, setRejectionReason] = useState('')
  const [emails, setEmails] = useState([''])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [hasPendingEmails, setHasPendingEmails] = useState(false)
  const [emailNotifications, setEmailNotifications] = useState([])
  const [checkingEmails, setCheckingEmails] = useState(true)

  useEffect(() => {
    // Check if email approvals are already initiated
    const checkEmailApprovals = async () => {
      try {
        const endpoint = isChangeRequest
          ? `/api/change-requests/${id}/sign-off/status`
          : `/api/projects/${id}/sign-off/status`
        
        const response = await api.get(endpoint)
        const notifications = response.data?.notifications || []
        setEmailNotifications(notifications)
        
        // Check if there are any pending or sent emails (waiting for approval)
        const hasPending = notifications.some(n => 
          n.emailStatus === 'PENDING' || n.emailStatus === 'SENT'
        )
        setHasPendingEmails(hasPending)
      } catch (error) {
        // If endpoint doesn't exist or returns 404, no emails have been sent yet
        setHasPendingEmails(false)
        setEmailNotifications([])
      } finally {
        setCheckingEmails(false)
      }
    }
    
    if (id) {
      checkEmailApprovals()
    }
  }, [id, isChangeRequest])

  const handleClose = () => {
    setStatus('')
    setRejectionReason('')
    setEmails([''])
    setError('')
    setLoading(false)
    setHasPendingEmails(false)
    setEmailNotifications([])
    onClose()
  }

  const handleEmailChange = (index, value) => {
    const newEmails = [...emails]
    newEmails[index] = value
    setEmails(newEmails)
  }

  const addEmailField = () => {
    setEmails([...emails, ''])
  }

  const removeEmailField = (index) => {
    if (emails.length > 1) {
      const newEmails = emails.filter((_, i) => i !== index)
      setEmails(newEmails)
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    
    // Prevent initiating if emails are already pending
    if (status === 'SIGN_OFF' && hasPendingEmails) {
      setError('Email approvals have already been initiated for this ' + (isChangeRequest ? 'change request' : 'project') + '. Please wait for responses.')
      return
    }
    
    setLoading(true)
    setError('')
    
    try {
      // If SIGN_OFF is selected, send emails first
      if (status === 'SIGN_OFF') {
        // Validate emails
        const validEmails = emails
          .map(email => email.trim())
          .filter(email => email.length > 0)
        
        if (validEmails.length === 0) {
          setError('Please enter at least one email address')
          setLoading(false)
          return
        }

        // Basic email validation
        const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
        const invalidEmails = validEmails.filter(email => !emailRegex.test(email))
        if (invalidEmails.length > 0) {
          setError(`Invalid email addresses: ${invalidEmails.join(', ')}`)
          setLoading(false)
          return
        }
        
        // Send sign-off emails
        const signOffEndpoint = isChangeRequest 
          ? `/api/change-requests/${id}/sign-off`
          : `/api/projects/${id}/sign-off`
        
        const requestPayload = { emails: validEmails };
        
        console.log('========================================');
        console.log('=== FRONTEND: SIGN-OFF API REQUEST ===');
        console.log('========================================');
        console.log('Endpoint:', signOffEndpoint);
        console.log('Method: POST');
        console.log('Request Payload:', JSON.stringify(requestPayload, null, 2));
        console.log('Project/CR ID:', id);
        console.log('Is Change Request:', isChangeRequest);
        console.log('Number of Emails:', validEmails.length);
        console.log('Email List:', validEmails);
        console.log('Timestamp:', new Date().toISOString());
        console.log('========================================');
        
        try {
          const response = await api.post(signOffEndpoint, requestPayload);
          
          console.log('========================================');
          console.log('=== FRONTEND: SIGN-OFF API RESPONSE ===');
          console.log('========================================');
          console.log('Status:', response.status);
          console.log('Status Text:', response.statusText);
          console.log('Response Headers:', response.headers);
          console.log('Response Data:', JSON.stringify(response.data, null, 2));
          
          if (response.data?.notifications) {
            console.log('--- Email Notifications Created ---');
            response.data.notifications.forEach((notif, idx) => {
              console.log(`Notification ${idx + 1}:`, {
                id: notif.id,
                recipientEmail: notif.recipientEmail,
                emailStatus: notif.emailStatus,
                sequenceNumber: notif.sequenceNumber,
                createdAt: notif.createdAt,
                initiatedBy: notif.initiatedByFNumber
              });
            });
          }
          
          console.log('Message:', response.data?.message);
          console.log('Timestamp:', new Date().toISOString());
          console.log('========================================');
          
          // Check sign-off status after a short delay
          setTimeout(async () => {
            try {
              const statusEndpoint = isChangeRequest
                ? `/api/change-requests/${id}/sign-off/status`
                : `/api/projects/${id}/sign-off/status`;
              
              console.log('========================================');
              console.log('=== FRONTEND: CHECKING SIGN-OFF STATUS ===');
              console.log('========================================');
              console.log('Status Endpoint:', statusEndpoint);
              
              const statusResponse = await api.get(statusEndpoint);
              console.log('Sign-Off Status Response:', JSON.stringify(statusResponse.data, null, 2));
              console.log('Is Complete:', statusResponse.data?.isComplete);
              console.log('Total Notifications:', statusResponse.data?.notifications?.length);
              
              if (statusResponse.data?.notifications) {
                console.log('--- Current Email Statuses ---');
                statusResponse.data.notifications.forEach((notif, idx) => {
                  console.log(`Email ${idx + 1} (${notif.recipientEmail}):`, {
                    status: notif.emailStatus,
                    sentAt: notif.emailSentAt,
                    respondedAt: notif.emailRespondedAt,
                    responseData: notif.responseData
                  });
                });
              }
              console.log('========================================');
            } catch (statusError) {
              console.error('Error checking sign-off status:', statusError);
            }
          }, 2000);
          
        } catch (error) {
          console.error('========================================');
          console.error('=== FRONTEND: SIGN-OFF API ERROR ===');
          console.error('========================================');
          console.error('Error Object:', error);
          console.error('Error Message:', error.message);
          console.error('Error Stack:', error.stack);
          console.error('Response Status:', error.response?.status);
          console.error('Response Status Text:', error.response?.statusText);
          console.error('Response Headers:', error.response?.headers);
          console.error('Response Data:', error.response?.data);
          console.error('Request Config:', error.config);
          console.error('Timestamp:', new Date().toISOString());
          console.error('========================================');
          throw error; // Re-throw to be caught by outer catch
        }
        
        // Then update status to SIGN_OFF
        const endpoint = isChangeRequest 
          ? `/api/change-requests/${id}/status`
          : `/api/projects/${id}/status`
        
        const payload = {
          status: 'SIGN_OFF',
          rejectionReason: null
        }
        
        console.log('========================================');
        console.log('=== FRONTEND: STATUS UPDATE REQUEST ===');
        console.log('========================================');
        console.log('Endpoint:', endpoint);
        console.log('Method: PUT');
        console.log('Payload:', JSON.stringify(payload, null, 2));
        console.log('Timestamp:', new Date().toISOString());
        console.log('========================================');
        
        try {
          const statusResponse = await api.put(endpoint, payload);
          console.log('========================================');
          console.log('=== FRONTEND: STATUS UPDATE RESPONSE ===');
          console.log('========================================');
          console.log('Status:', statusResponse.status);
          console.log('Response Data:', JSON.stringify(statusResponse.data, null, 2));
          console.log('Updated Project Status:', statusResponse.data?.status);
          console.log('Updated Project ID:', statusResponse.data?.projectId);
          console.log('Timestamp:', new Date().toISOString());
          console.log('========================================');
          
          if (!statusResponse.data) {
            console.error('WARNING: Status update response has no data!');
            throw new Error('Status update failed - no response data');
          }
        } catch (statusError) {
          console.error('========================================');
          console.error('=== FRONTEND: STATUS UPDATE ERROR ===');
          console.error('========================================');
          console.error('Error:', statusError);
          console.error('Error Message:', statusError.message);
          console.error('Response Status:', statusError.response?.status);
          console.error('Response Data:', statusError.response?.data);
          console.error('========================================');
          throw statusError;
        }
        
        await new Promise(resolve => setTimeout(resolve, 1500))
        
        setLoading(false)
        showSuccess('Sign-off emails sent successfully and status updated!')
        onSuccess()
      } else {
        // Normal status update
        const endpoint = isChangeRequest 
          ? `/api/change-requests/${id}/status`
          : `/api/projects/${id}/status`
        
        const payload = {
          status,
          rejectionReason: status === 'REJECTED' ? (rejectionReason || '').trim() : null
        }
        
        console.log('========================================');
        console.log('=== FRONTEND: NORMAL STATUS UPDATE ===');
        console.log('========================================');
        console.log('Endpoint:', endpoint);
        console.log('Method: PUT');
        console.log('Payload:', JSON.stringify(payload, null, 2));
        console.log('Timestamp:', new Date().toISOString());
        console.log('========================================');
        
        try {
          const response = await api.put(endpoint, payload);
          console.log('Status Update Response:', JSON.stringify(response.data, null, 2));
        } catch (updateError) {
          console.error('Status Update Error:', updateError);
          throw updateError;
        }
        
        await new Promise(resolve => setTimeout(resolve, 1500))
        
        setLoading(false)
        showSuccess(`Status updated successfully to ${status.replace(/_/g, ' ')}!`)
        onSuccess()
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to update status')
      setLoading(false)
    }
  }

  return (
    <div className="modal-overlay" onClick={handleClose}>
      <div className="modal-content" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Update Status</h2>
          <button className="close-button" onClick={handleClose}>×</button>
        </div>
        <form onSubmit={handleSubmit}>
          {checkingEmails ? (
            <div style={{ textAlign: 'center', padding: '2rem' }}>
              <Spinner size="small" />
              <p style={{ marginTop: '1rem', color: '#666' }}>Checking email approval status...</p>
            </div>
          ) : (
            <>
              {hasPendingEmails && (
                <div style={{
                  padding: '16px',
                  backgroundColor: '#e3f2fd',
                  border: '2px solid #2196f3',
                  borderRadius: '8px',
                  marginBottom: '20px',
                  boxShadow: '0 2px 4px rgba(33, 150, 243, 0.2)'
                }}>
                  <div style={{ display: 'flex', alignItems: 'flex-start', gap: '12px' }}>
                    <span style={{ fontSize: '24px', lineHeight: '1' }}>📧</span>
                    <div style={{ flex: 1 }}>
                      <h3 style={{ 
                        margin: '0 0 8px 0', 
                        color: '#1976d2', 
                        fontSize: '16px',
                        fontWeight: '600'
                      }}>
                        Email Approval Already Initiated
                      </h3>
                      <p style={{ 
                        margin: '0', 
                        color: '#424242', 
                        fontSize: '14px',
                        lineHeight: '1.5'
                      }}>
                        Email approval requests have already been sent for this {isChangeRequest ? 'change request' : 'project'}. 
                        {emailNotifications.length > 0 && (
                          <span style={{ display: 'block', marginTop: '8px', fontWeight: '500' }}>
                            {emailNotifications.filter(n => n.emailStatus === 'PENDING' || n.emailStatus === 'SENT').length} email(s) are currently waiting for approval responses.
                          </span>
                        )}
                        <span style={{ display: 'block', marginTop: '8px', fontSize: '13px', color: '#666' }}>
                          Please wait for reviewers to respond before initiating new approval requests.
                        </span>
                      </p>
                    </div>
                  </div>
                </div>
              )}
              <div className="form-group">
                <label>Status *</label>
                <select
                  value={status}
                  onChange={(e) => setStatus(e.target.value)}
                  required
                  disabled={hasPendingEmails && status === ''}
                >
                  <option value="">Select Status</option>
                  {STATUS_OPTIONS.map((opt) => {
                    // If sign-off is not complete, only allow SIGN_OFF status
                    // If sign-off is complete, fade out SIGN_OFF option
                    // If emails are pending, disable SIGN_OFF option
                    const isDisabled = (!signOffComplete && opt !== 'SIGN_OFF') || (hasPendingEmails && opt === 'SIGN_OFF')
                    const isSignOffFaded = signOffComplete && opt === 'SIGN_OFF'
                    return (
                      <option 
                        key={opt} 
                        value={opt}
                        disabled={isDisabled || isSignOffFaded}
                        style={
                          isDisabled 
                            ? { color: '#999', backgroundColor: '#f5f5f5' } 
                            : isSignOffFaded
                            ? { color: '#ccc', backgroundColor: '#f9f9f9', opacity: 0.5 }
                            : {}
                        }
                      >
                        {opt.replace(/_/g, ' ')}
                      </option>
                    )
                  })}
                </select>
                {!signOffComplete && (
                  <p style={{ fontSize: '12px', color: '#ff9800', marginTop: '5px' }}>
                    ⚠️ Sign-off must be completed before updating to other statuses
                  </p>
                )}
                {hasPendingEmails && (
                  <p style={{ fontSize: '12px', color: '#2196f3', marginTop: '5px' }}>
                    ℹ️ Sign-off option is disabled because email approvals are already in progress
                  </p>
                )}
              </div>
                  {status === 'SIGN_OFF' && (
                <div className="form-group">
                  {hasPendingEmails ? (
                    <div style={{
                      padding: '12px',
                      backgroundColor: '#fff3cd',
                      border: '1px solid #ffc107',
                      borderRadius: '4px',
                      marginBottom: '16px'
                    }}>
                      <p style={{ margin: '0', color: '#856404', fontSize: '14px' }}>
                        <strong>⚠️ Cannot initiate new approval emails</strong><br />
                        Email approvals are already in progress. Please wait for responses before sending new requests.
                      </p>
                    </div>
                  ) : (
                    <>
                      <label>Email Addresses *</label>
                      <p style={{ fontSize: '12px', color: '#666', marginBottom: '10px' }}>
                        Enter email addresses of reviewers who need to sign off on this {isChangeRequest ? 'change request' : 'project'}
                      </p>
                      {emails.map((email, index) => (
                        <div key={index} style={{ display: 'flex', gap: '8px', marginBottom: '10px' }}>
                          <input
                            type="email"
                            value={email}
                            onChange={(e) => handleEmailChange(index, e.target.value)}
                            placeholder="reviewer@example.com"
                            style={{ flex: 1, padding: '8px', border: '1px solid #ddd', borderRadius: '4px' }}
                            required={index === 0}
                          />
                          {emails.length > 1 && (
                            <button
                              type="button"
                              onClick={() => removeEmailField(index)}
                              style={{
                                padding: '8px 12px',
                                backgroundColor: '#dc3545',
                                color: 'white',
                                border: 'none',
                                borderRadius: '4px',
                                cursor: 'pointer'
                              }}
                            >
                              Remove
                            </button>
                          )}
                        </div>
                      ))}
                      <button
                        type="button"
                        onClick={addEmailField}
                        style={{
                          marginTop: '10px',
                          padding: '8px 16px',
                          backgroundColor: '#00A8A8',
                          color: 'white',
                          border: 'none',
                          borderRadius: '4px',
                          cursor: 'pointer'
                        }}
                      >
                        + Add Another Email
                      </button>
                    </>
                  )}
                </div>
              )}
          {status === 'REJECTED' && (
            <div className="form-group">
              <label>Reason for Rejection *</label>
              <textarea
                value={rejectionReason}
                onChange={(e) => setRejectionReason(e.target.value)}
                required
                rows="4"
                placeholder="Please provide a reason for rejection"
              />
            </div>
          )}
              {error && <div className="error-message">{error}</div>}
              <div className="modal-actions">
                <button type="button" onClick={handleClose}>Cancel</button>
                <button 
                  type="submit" 
                  disabled={loading || (hasPendingEmails && status === 'SIGN_OFF')}
                >
                  {loading ? (
                    <>
                      <Spinner size="small" /> Updating...
                    </>
                  ) : (
                    'Update Status'
                  )}
                </button>
              </div>
            </>
          )}
        </form>
      </div>
    </div>
  )
}

export default StatusUpdateModal
