import { useState, useEffect } from 'react'
import api from '../services/api'
import Spinner from './Spinner'
import './Modal.css'

const EmailApprovalsModal = ({ projectId, changeRequestId, isChangeRequest, onClose }) => {
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [projectName, setProjectName] = useState('')

  useEffect(() => {
    fetchEmailApprovals()
  }, [projectId, changeRequestId])

  const fetchEmailApprovals = async () => {
    setLoading(true)
    setError('')
    try {
      const endpoint = isChangeRequest
        ? `/api/change-requests/${changeRequestId}/sign-off/status`
        : `/api/projects/${projectId}/sign-off/status`
      
      const response = await api.get(endpoint)
      setNotifications(response.data?.notifications || [])
      
      // Fetch project name for display
      if (projectId) {
        try {
          const projectResponse = await api.get(`/api/projects/${projectId}`)
          setProjectName(projectResponse.data?.projectName || '')
        } catch (e) {
          console.error('Failed to fetch project name:', e)
        }
      } else if (changeRequestId) {
        try {
          const crResponse = await api.get(`/api/change-requests/${changeRequestId}`)
          setProjectName(crResponse.data?.projectProjectId || '')
        } catch (e) {
          console.error('Failed to fetch change request name:', e)
        }
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to fetch email approvals')
      setNotifications([])
    } finally {
      setLoading(false)
    }
  }

  const getStatusBadge = (status) => {
    switch (status) {
      case 'RESPONDED':
        return <span style={{ color: '#28a745', fontWeight: 'bold' }}>✓ Approved</span>
      case 'SENT':
        return <span style={{ color: '#ffc107', fontWeight: 'bold' }}>⏳ Pending</span>
      case 'FAILED':
        return <span style={{ color: '#dc3545', fontWeight: 'bold' }}>✗ Failed</span>
      case 'PENDING':
        return <span style={{ color: '#6c757d', fontWeight: 'bold' }}>⏸ Not Sent</span>
      default:
        return <span>{status}</span>
    }
  }

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-content" style={{ maxWidth: '800px', maxHeight: '90vh', overflow: 'auto' }} onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Email Approvals - {projectName || (isChangeRequest ? 'Change Request' : 'Project')}</h2>
          <button className="close-button" onClick={onClose}>×</button>
        </div>
        <div className="modal-body">
          {loading ? (
            <div style={{ textAlign: 'center', padding: '2rem' }}>
              <Spinner size="medium" />
              <p>Loading email approvals...</p>
            </div>
          ) : error ? (
            <div style={{ textAlign: 'center', padding: '2rem', color: '#dc3545' }}>
              <p>{error}</p>
            </div>
          ) : notifications.length === 0 ? (
            <div style={{ textAlign: 'center', padding: '2rem', color: '#999' }}>
              <p>No email approvals found for this {isChangeRequest ? 'change request' : 'project'}.</p>
            </div>
          ) : (
            <div>
              <div style={{ marginBottom: '1rem', padding: '1rem', backgroundColor: '#f8f9fa', borderRadius: '4px' }}>
                <strong>Total Emails:</strong> {notifications.length} | 
                <strong style={{ marginLeft: '1rem' }}>Approved:</strong> {notifications.filter(n => n.emailStatus === 'RESPONDED').length} | 
                <strong style={{ marginLeft: '1rem' }}>Pending:</strong> {notifications.filter(n => n.emailStatus === 'SENT' || n.emailStatus === 'PENDING').length} |
                <strong style={{ marginLeft: '1rem' }}>Failed:</strong> {notifications.filter(n => n.emailStatus === 'FAILED').length}
              </div>
              <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                <thead>
                  <tr style={{ backgroundColor: '#f8f9fa', borderBottom: '2px solid #dee2e6' }}>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>#</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Email Address</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Status</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Decision</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Reply From</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Sent At</th>
                    <th style={{ padding: '12px', textAlign: 'left', borderBottom: '1px solid #dee2e6' }}>Responded At</th>
                  </tr>
                </thead>
                <tbody>
                  {notifications.map((notif, idx) => (
                    <tr key={notif.id} style={{ borderBottom: '1px solid #dee2e6' }}>
                      <td style={{ padding: '12px' }}>{notif.sequenceNumber || idx + 1}</td>
                      <td style={{ padding: '12px' }}>{notif.recipientEmail}</td>
                      <td style={{ padding: '12px' }}>{getStatusBadge(notif.emailStatus)}</td>
                      <td style={{ padding: '12px' }}>
                        {notif.decision ? (
                          <span style={{ 
                            color: notif.decision === 'APPROVED' ? '#28a745' : '#dc3545',
                            fontWeight: 'bold'
                          }}>
                            {notif.decision}
                          </span>
                        ) : '-'}
                      </td>
                      <td style={{ padding: '12px' }}>
                        {notif.replyFromEmail ? (
                          <span title={notif.replyFromEmail !== notif.recipientEmail ? 'Different person approved' : ''}>
                            {notif.replyFromEmail}
                            {notif.replyFromEmail !== notif.recipientEmail && ' ⚠️'}
                          </span>
                        ) : '-'}
                      </td>
                      <td style={{ padding: '12px' }}>
                        {notif.emailSentAt ? new Date(notif.emailSentAt).toLocaleString() : '-'}
                      </td>
                      <td style={{ padding: '12px' }}>
                        {notif.emailRespondedAt ? new Date(notif.emailRespondedAt).toLocaleString() : '-'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {notifications.some(n => n.decisionReason) && (
                <div style={{ marginTop: '1rem', padding: '1rem', backgroundColor: '#f8f9fa', borderRadius: '4px' }}>
                  <h4 style={{ marginBottom: '0.5rem' }}>Decision Reasons:</h4>
                  {notifications
                    .filter(n => n.decisionReason)
                    .map((notif, idx) => (
                      <div key={idx} style={{ marginBottom: '0.5rem' }}>
                        <strong>{notif.recipientEmail}:</strong> {notif.decisionReason}
                      </div>
                    ))}
                </div>
              )}
            </div>
          )}
        </div>
        <div className="modal-actions" style={{ padding: '1rem', borderTop: '1px solid #dee2e6' }}>
          <button onClick={onClose} style={{ padding: '8px 16px', backgroundColor: '#6c757d', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>
            Close
          </button>
        </div>
      </div>
    </div>
  )
}

export default EmailApprovalsModal

