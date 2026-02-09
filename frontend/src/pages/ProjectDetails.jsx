import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import api from '../services/api'
import ChangeRequestModal from '../components/ChangeRequestModal'
import Spinner from '../components/Spinner'
import EmptyState from '../components/EmptyState'
import CopyButton from '../components/CopyButton'
import './ProjectDetails.css'
import '../styles/statusBadges.css'

const ProjectDetails = () => {
  const { projectId } = useParams()
  const navigate = useNavigate()
  const [project, setProject] = useState(null)
  const [changeRequests, setChangeRequests] = useState([])
  const [loading, setLoading] = useState(true)
  const [showChangeRequestModal, setShowChangeRequestModal] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    fetchProjectDetails()
  }, [projectId])

  const fetchProjectDetails = async () => {
    try {
      setLoading(true)
      setError('')
      const [projectRes, changeRequestsRes] = await Promise.all([
        api.get(`/api/projects/search/${projectId}`),
        api.get(`/api/change-requests/project/${projectId}`).catch(() => ({ data: [] }))
      ])
      
      // If project not found by projectId, try to find by ID
      if (!projectRes.data) {
        throw new Error('Project not found')
      }
      
      setProject(projectRes.data)
      
      // Get change requests by project ID (internal ID)
      if (projectRes.data?.id) {
        const crRes = await api.get(`/api/change-requests/project/${projectRes.data.id}`)
        setChangeRequests(crRes.data || [])
      } else {
        setChangeRequests(changeRequestsRes.data || [])
      }
    } catch (err) {
      console.error('Error fetching project details:', err)
      setError('Project not found or failed to load project details')
    } finally {
      setLoading(false)
    }
  }

  const handleChangeRequestCreated = () => {
    setShowChangeRequestModal(false)
    fetchProjectDetails()
  }

  const handleDownloadFile = async (fileId, fileName) => {
    try {
      const response = await api.get(`/api/files/download/${fileId}`, {
        responseType: 'blob'
      })
      const url = window.URL.createObjectURL(new Blob([response.data]))
      const link = document.createElement('a')
      link.href = url
      link.setAttribute('download', fileName)
      document.body.appendChild(link)
      link.click()
      link.remove()
      window.URL.revokeObjectURL(url)
    } catch (error) {
      console.error('Download error:', error)
    }
  }

  const handleViewFile = (fileId) => {
    window.open(`http://localhost:5050/project-tracker/api/files/view/${fileId}`, '_blank')
  }

  if (loading) {
    return (
      <div className="loading-container">
        <Spinner size="medium" />
        <p>Loading project details...</p>
      </div>
    )
  }

  if (error || !project) {
    return (
      <div className="project-details-error">
        <EmptyState
          icon="❌"
          title="Project Not Found"
          message={error || `Project with ID "${projectId}" was not found.`}
        />
        <button className="primary-button" onClick={() => navigate('/dashboard')}>
          Back to Dashboard
        </button>
      </div>
    )
  }

  return (
    <div className="project-details">
      <div className="project-details-header">
        <button className="back-button" onClick={() => navigate('/dashboard')}>
          ← Back to Dashboard
        </button>
        <h1>Project Details</h1>
      </div>

      <div className="project-info-card">
        <div className="project-info-header">
          <div>
            <h2>
              <span>{project.projectId}</span>
              <CopyButton text={project.projectId} size="small" />
            </h2>
            <p className="project-name">{project.projectName}</p>
          </div>
          <span className={`status-badge ${project.status?.toLowerCase()}`}>
            {project.status}
          </span>
        </div>

        <div className="project-info-grid">
          <div className="info-item">
            <label>Department</label>
            <span>{project.department || 'N/A'}</span>
          </div>
          <div className="info-item">
            <label>Branch</label>
            <span>{project.branch || 'N/A'}</span>
          </div>
          <div className="info-item">
            <label>Priority</label>
            <span>{project.priorityLevel || 'N/A'}</span>
          </div>
          <div className="info-item">
            <label>Logged By</label>
            <span>{project.loggedByName || project.loggedBy || 'N/A'}</span>
          </div>
          <div className="info-item">
            <label>Date Created</label>
            <span>{project.createdAt ? new Date(project.createdAt).toLocaleString() : 'N/A'}</span>
          </div>
          {project.updatedBy && (
            <div className="info-item">
              <label>Last Updated By</label>
              <span>{project.updatedBy}</span>
            </div>
          )}
        </div>

        {(project.problemStatement || project.benefit || project.lineManagerName) && (
          <div className="info-item-full">
            {project.problemStatement && (
              <div style={{ marginBottom: '1rem' }}>
                <label>Problem Statement</label>
                <p>{project.problemStatement}</p>
              </div>
            )}
            {project.benefit && (
              <div style={{ marginBottom: '1rem' }}>
                <label>Benefit</label>
                <p>{project.benefit}</p>
              </div>
            )}
            {project.lineManagerName && (
              <div style={{ marginBottom: '1rem' }}>
                <label>Line Manager</label>
                <p>{project.lineManagerName}</p>
              </div>
            )}
          </div>
        )}

        {project.attachments && project.attachments.length > 0 && (
          <div className="info-item-full">
            <label>Attachments</label>
            <div className="files-list">
              {project.attachments.map((file) => (
                <div key={file.id} className="file-link">
                  <span 
                    className="file-name" 
                    onClick={() => handleViewFile(file.id)}
                    title="Click to view"
                  >
                    {file.fileName}
                  </span>
                  <button
                    className="file-download-btn"
                    onClick={() => handleDownloadFile(file.id, file.fileName)}
                    title="Download"
                  >
                    ↓
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      <div className="change-requests-section">
        <div className="section-header">
          <h2>Change Requests ({changeRequests.length})</h2>
          <button 
            className="add-change-request-btn"
            onClick={() => setShowChangeRequestModal(true)}
          >
            + Log Change Request
          </button>
        </div>

        {changeRequests.length === 0 ? (
          <div className="empty-change-requests">
            <EmptyState
              icon="🔄"
              title="No Change Requests"
              message="No change requests have been logged for this project yet."
            />
          </div>
        ) : (
          <div className="change-requests-table">
            <table>
              <thead>
                <tr>
                  <th>Change Request ID</th>
                  <th>Requested Feature</th>
                  <th>Reason for Change</th>
                  <th>Impact Level</th>
                  <th>Status</th>
                  <th>Files</th>
                  <th>Logged By</th>
                  <th>Date</th>
                </tr>
              </thead>
              <tbody>
                {changeRequests.map((cr) => (
                  <tr key={cr.id}>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <span>{cr.changeRequestId || `CR-${cr.id}`}</span>
                        {cr.changeRequestId && <CopyButton text={cr.changeRequestId} size="small" />}
                      </div>
                    </td>
                    <td>{cr.requestedFeature}</td>
                    <td>{cr.reasonForChange || '-'}</td>
                    <td>{cr.impactLevel || '-'}</td>
                    <td>
                      <span className={`status-badge ${cr.status?.toLowerCase()}`}>
                        {cr.status}
                      </span>
                    </td>
                    <td>
                      {cr.attachments && cr.attachments.length > 0 ? (
                        <div className="files-list">
                          {cr.attachments.map((file) => (
                            <div key={file.id} className="file-link">
                              <span 
                                className="file-name" 
                                onClick={() => handleViewFile(file.id)}
                                title="Click to view"
                              >
                                {file.fileName}
                              </span>
                              <button
                                className="file-download-btn"
                                onClick={() => handleDownloadFile(file.id, file.fileName)}
                                title="Download"
                              >
                                ↓
                              </button>
                            </div>
                          ))}
                        </div>
                      ) : (
                        <span style={{ color: '#999' }}>No files</span>
                      )}
                    </td>
                    <td>{cr.loggedByName || cr.loggedBy || 'N/A'}</td>
                    <td>{cr.createdAt ? new Date(cr.createdAt).toLocaleDateString() : 'N/A'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {showChangeRequestModal && (
        <ChangeRequestModal
          projectId={project.id}
          onClose={() => setShowChangeRequestModal(false)}
          onSuccess={handleChangeRequestCreated}
        />
      )}
    </div>
  )
}

export default ProjectDetails
