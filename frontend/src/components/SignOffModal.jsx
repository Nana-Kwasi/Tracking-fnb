import { useState, useEffect } from 'react'
import api from '../services/api'
import { useToast } from '../context/ToastContext'
import Spinner from './Spinner'
import './Modal.css'

const SignOffModal = ({ id, isChangeRequest, onClose, onSuccess }) => {
  const { showSuccess, showError } = useToast()
  const [emails, setEmails] = useState([''])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [existingNotifications, setExistingNotifications] = useState([])
  const [hasExistingEmails, setHasExistingEmails] = useState(false)
  const [canResend, setCanResend] = useState(false)

  useEffect(() => {
    // Check if emails have already been sent
    const checkExistingEmails = async () => {
      try {
        const endpoint = isChangeRequest
          ? `/api/change-requests/${id}/sign-off/status`
          : `/api/projects/${id}/sign-off/status`
        const response = await api.get(endpoint)
        const notifications = response.data?.notifications || []
        setExistingNotifications(notifications)
        
        if (notifications.length > 0) {
          setHasExistingEmails(true)
          // Check if there are any pending emails (PENDING or SENT status)
          const hasPending = notifications.some(n => 
            n.emailStatus === 'PENDING' || n.emailStatus === 'SENT'
          )
          // Check if all emails failed
          const allFailed = notifications.every(n => n.emailStatus === 'FAILED')
          // Only allow resend if NO pending emails AND ALL emails failed
          setCanResend(!hasPending && allFailed)
        } else {
          setHasExistingEmails(false)
          setCanResend(true)
        }
      } catch (error) {
        // If no sign-off exists, it's fine to send
        setHasExistingEmails(false)
        setCanResend(true)
      }
    }
    
    checkExistingEmails()
  }, [id, isChangeRequest])

  const handleClose = () => {
    setEmails([''])
    setError('')
    setLoading(false)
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
    
    // Prevent re-initiating if emails already exist and are still pending
    if (hasExistingEmails && !canResend) {
      const pendingNotifications = existingNotifications.filter(n => 
        n.emailStatus === 'PENDING' || n.emailStatus === 'SENT'
      )
      const respondedNotifications = existingNotifications.filter(n => 
        n.emailStatus === 'RESPONDED'
      )
      
      if (pendingNotifications.length > 0) {
        setError(`Sign-off emails have already been sent for this ${isChangeRequest ? 'change request' : 'project'}. ${pendingNotifications.length} email(s) are still pending. Please wait for responses.`)
      } else if (respondedNotifications.length > 0) {
        setError(`Cannot re-initiate sign-off emails. Some emails have already been responded to.`)
      } else {
        setError(`Sign-off emails have already been sent. You can only resend if all previous emails failed.`)
      }
      return
    }
    
    setLoading(true)
    setError('')
    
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
    
    try {
      const endpoint = isChangeRequest 
        ? `/api/change-requests/${id}/sign-off`
        : `/api/projects/${id}/sign-off`
      
      await api.post(endpoint, { emails: validEmails })
      
      setLoading(false)
      showSuccess('Sign-off emails sent successfully!')
      onSuccess()
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to send sign-off emails')
      setLoading(false)
    }
  }

  return (
    <div className="modal-overlay" onClick={handleClose}>
      <div className="modal-content" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Sign-Off Request</h2>
          <button className="close-button" onClick={handleClose}>×</button>
        </div>
        <form onSubmit={handleSubmit}>
          {hasExistingEmails && !canResend && (
            <div style={{ 
              padding: '12px', 
              backgroundColor: '#fff3cd', 
              border: '1px solid #ffc107', 
              borderRadius: '4px', 
              marginBottom: '16px',
              color: '#856404'
            }}>
              <strong>⚠️ Sign-off emails have already been sent</strong>
              <p style={{ margin: '8px 0 0 0', fontSize: '13px' }}>
                {existingNotifications.length} email(s) sent. Waiting for responses. 
                You can only resend if all emails failed.
              </p>
            </div>
          )}
          {hasExistingEmails && canResend && (
            <div style={{ 
              padding: '12px', 
              backgroundColor: '#f8d7da', 
              border: '1px solid #dc3545', 
              borderRadius: '4px', 
              marginBottom: '16px',
              color: '#721c24'
            }}>
              <strong>⚠️ Previous emails failed</strong>
              <p style={{ margin: '8px 0 0 0', fontSize: '13px' }}>
                All previous sign-off emails failed. You can resend new emails.
              </p>
            </div>
          )}
          <div className="form-group">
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
                  style={{ flex: 1 }}
                  disabled={hasExistingEmails && !canResend}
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
                      cursor: hasExistingEmails && !canResend ? 'not-allowed' : 'pointer',
                      opacity: hasExistingEmails && !canResend ? 0.5 : 1
                    }}
                    disabled={hasExistingEmails && !canResend}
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
                cursor: hasExistingEmails && !canResend ? 'not-allowed' : 'pointer',
                opacity: hasExistingEmails && !canResend ? 0.5 : 1
              }}
              disabled={hasExistingEmails && !canResend}
            >
              + Add Another Email
            </button>
          </div>
          {error && <div className="error-message">{error}</div>}
          <div className="modal-actions">
            <button type="button" onClick={handleClose}>Cancel</button>
            <button type="submit" disabled={loading || (hasExistingEmails && !canResend)}>
              {loading ? (
                <>
                  <Spinner size="small" /> Sending...
                </>
              ) : (
                'Send Sign-Off Emails'
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}

export default SignOffModal

