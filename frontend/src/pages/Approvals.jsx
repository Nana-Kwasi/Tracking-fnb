import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import api from '../services/api'
import Spinner from '../components/Spinner'
import './Approvals.css'

const Approvals = () => {
  const { user } = useAuth()
  const navigate = useNavigate()
  const { showSuccess, showError } = useToast()
  const [approvals, setApprovals] = useState([])
  const [loading, setLoading] = useState(true)
  const [approving, setApproving] = useState(false)
  const [rejecting, setRejecting] = useState(false)
  const [selectedApproval, setSelectedApproval] = useState(null)
  const [remark, setRemark] = useState('')
  const [showRejectModal, setShowRejectModal] = useState(false)

  useEffect(() => {
    fetchPendingApprovals()
  }, [])

  const fetchPendingApprovals = async () => {
    try {
      setLoading(true)
      const response = await api.get('/api/approvals/pending')
      const pendingApprovals = response.data || []
      setApprovals(pendingApprovals)
      
      // If no pending approvals and user is not admin, redirect to dashboard
      if (pendingApprovals.length === 0 && user?.role !== 'ADMIN') {
        navigate('/dashboard')
      }
    } catch (error) {
      showError('Failed to fetch pending approvals')
      // On error, redirect if not admin
      if (user?.role !== 'ADMIN') {
        navigate('/dashboard')
      }
    } finally {
      setLoading(false)
    }
  }

  const handleApprove = async (approvalId) => {
    if (!remark.trim()) {
      showError('Please provide a decision reason')
      return
    }

    setApproving(true)
    try {
      const response = await api.post(`/api/approvals/${approvalId}/approve`, {
        remark: remark.trim()
      })
      
      if (response.data.success) {
        showSuccess('Project approved successfully')
        setRemark('')
        setSelectedApproval(null)
        fetchPendingApprovals()
      }
    } catch (error) {
      showError(error.response?.data?.error || 'Failed to approve project')
    } finally {
      setApproving(false)
    }
  }

  const handleReject = async () => {
    if (!remark.trim()) {
      showError('Please provide a rejection reason')
      return
    }

    setRejecting(true)
    try {
      const response = await api.post(`/api/approvals/${selectedApproval.id}/reject`, {
        remark: remark.trim()
      })
      
      if (response.data.success) {
        showSuccess('Project rejected successfully')
        setRemark('')
        setSelectedApproval(null)
        setShowRejectModal(false)
        fetchPendingApprovals()
      }
    } catch (error) {
      showError(error.response?.data?.error || 'Failed to reject project')
    } finally {
      setRejecting(false)
    }
  }

  const openRejectModal = (approval) => {
    setSelectedApproval(approval)
    setRemark('')
    setShowRejectModal(true)
  }

  const openApproveModal = (approval) => {
    setSelectedApproval(approval)
    setRemark('')
    setShowRejectModal(false)
  }

  if (loading) {
    return (
      <div className="approvals-container">
        <div className="loading">Loading pending approvals...</div>
      </div>
    )
  }

  return (
    <div className="approvals-container">
      <div className="approvals-header">
        <h1>Pending Approvals</h1>
        <p className="approvals-subtitle">
          Projects and change requests awaiting your approval
        </p>
      </div>

      {approvals.length === 0 ? (
        <div className="no-approvals">
          <p>No pending approvals at this time.</p>
        </div>
      ) : (
        <div className="approvals-list">
          {approvals.map((approval) => (
            <div key={approval.id} className="approval-card">
              <div className="approval-header">
                <h3>
                  {approval.project ? approval.project.title : approval.changeRequest?.title}
                </h3>
                <span className="approval-badge">
                  {approval.project ? 'Project' : 'Change Request'}
                </span>
              </div>
              
              <div className="approval-body">
                <div className="approval-info">
                  <div className="info-row">
                    <span className="info-label">ID:</span>
                    <span className="info-value">
                      {approval.project 
                        ? approval.project.projectId 
                        : approval.changeRequest?.changeRequestId || `CR-${approval.changeRequest?.id}`}
                    </span>
                  </div>
                  
                  {approval.project && (
                    <div className="info-row">
                      <span className="info-label">Status:</span>
                      <span className="info-value">{approval.project.status}</span>
                    </div>
                  )}
                  
                  {approval.changeRequest && (
                    <div className="info-row">
                      <span className="info-label">Status:</span>
                      <span className="info-value">{approval.changeRequest.status}</span>
                    </div>
                  )}
                  
                  <div className="info-row">
                    <span className="info-label">Requested:</span>
                    <span className="info-value">
                      {new Date(approval.createdAt).toLocaleString()}
                    </span>
                  </div>
                </div>

                {approval.project?.description && (
                  <div className="approval-description">
                    <strong>Description:</strong>
                    <p>{approval.project.description}</p>
                  </div>
                )}

                {approval.changeRequest?.description && (
                  <div className="approval-description">
                    <strong>Description:</strong>
                    <p>{approval.changeRequest.description}</p>
                  </div>
                )}
              </div>

              <div className="approval-actions">
                <button
                  className="btn-approve"
                  onClick={() => openApproveModal(approval)}
                >
                  Approve
                </button>
                <button
                  className="btn-reject"
                  onClick={() => openRejectModal(approval)}
                >
                  Reject
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {(selectedApproval || showRejectModal) && (
        <div className="modal-overlay" onClick={() => {
          setSelectedApproval(null)
          setShowRejectModal(false)
          setRemark('')
        }}>
          <div className="modal-content" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2>
                {showRejectModal ? 'Reject' : 'Approve'} Approval
              </h2>
              <button
                className="modal-close"
                onClick={() => {
                  setSelectedApproval(null)
                  setShowRejectModal(false)
                  setRemark('')
                }}
              >
                ×
              </button>
            </div>
            
            <div className="modal-body">
              <p>
                <strong>
                  {selectedApproval?.project 
                    ? selectedApproval.project.title 
                    : selectedApproval?.changeRequest?.title}
                </strong>
              </p>
              
              <div className="form-group">
                <label>
                  Decision Reason *
                </label>
                <textarea
                  value={remark}
                  onChange={(e) => setRemark(e.target.value)}
                  placeholder={showRejectModal 
                    ? 'Please provide a reason for rejection' 
                    : 'Please provide a decision reason (e.g., Approved)'}
                  rows={4}
                  required
                />
              </div>
            </div>
            
            <div className="modal-footer">
              <button
                className="btn-cancel"
                onClick={() => {
                  setSelectedApproval(null)
                  setShowRejectModal(false)
                  setRemark('')
                }}
              >
                Cancel
              </button>
              <button
                className={showRejectModal ? 'btn-reject' : 'btn-approve'}
                onClick={() => {
                  if (showRejectModal) {
                    handleReject()
                  } else {
                    handleApprove(selectedApproval.id)
                  }
                }}
                disabled={approving || rejecting}
              >
                {approving || rejecting ? (
                  <>
                    <Spinner size="small" /> {showRejectModal ? 'Rejecting...' : 'Approving...'}
                  </>
                ) : (
                  showRejectModal ? 'Reject' : 'Approve'
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

export default Approvals

