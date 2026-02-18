import { useState, useEffect } from 'react'
import { useAuth } from '../context/AuthContext'
import api from '../services/api'
import Spinner from './Spinner'
import SuccessModal from './SuccessModal'
import './Modal.css'

const ChangeRequestModal = ({ onClose, onSuccess, projectId: preSelectedProjectId }) => {
  const { user } = useAuth()
  const userEmail = user?.email || ''
  const [projects, setProjects] = useState([])
  const [formData, setFormData] = useState({
    projectId: preSelectedProjectId || '',
    requestedFeature: '',
    reasonForChange: '',
    impactLevel: '',
    lineManagerName: '',
    notificationEmail: userEmail || ''
  })
  const [files, setFiles] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [showSuccessModal, setShowSuccessModal] = useState(false)
  const [createdChangeRequestId, setCreatedChangeRequestId] = useState(null)
  
  // Utility function to extract name from LDAP DN
  const extractNameFromDN = (dn) => {
    if (!dn) return ''
    // LDAP DN format: CN=Name,OU=... (name may contain escaped commas like "Dougan\, Kwabena")
    // Match CN= and capture everything until the first unescaped comma
    const match = dn.match(/^CN=((?:[^,\\]|\\.)+)/)
    if (match) {
      // Unescape any escaped characters (e.g., \, becomes ,)
      return match[1].replace(/\\(.)/g, '$1')
    }
    return dn // Return as-is if not in DN format
  }

  // Get logged by values from user context (handle both camelCase and lowercase)
  const loggedBy = user?.fNumber || user?.fnumber || ''
  const loggedByName = user?.displayName || user?.commonName || loggedBy || ''
  const managerName = extractNameFromDN(user?.manager || '')

  useEffect(() => {
    const loadProjects = async () => {
      await fetchProjects()
      // After projects are loaded, set pre-selected project if any
      if (preSelectedProjectId) {
        setFormData(prev => ({ ...prev, projectId: preSelectedProjectId }))
      }
    }
    loadProjects()
    // Pre-populate email when modal opens
    if (userEmail) {
      setFormData(prev => ({
        ...prev,
        notificationEmail: userEmail
      }))
    }
  }, [preSelectedProjectId, userEmail])

  // Populate line manager name immediately when modal opens (from user context or user's project)
  useEffect(() => {
    // First try to use manager from user context
    if (managerName) {
      setFormData(prev => ({ 
        ...prev, 
        lineManagerName: managerName 
      }))
      return
    }
    
    // Fallback: fetch from user's projects
    const populateLineManagerName = async () => {
      if (!loggedBy) return
      
      try {
        // Fetch user's own projects to get their line manager name
        const response = await api.get('/api/projects/my-projects')
        const userProjects = response.data || []
        
        if (userProjects.length > 0) {
          // Find the most recent project or any project with line manager name
          const projectWithLineManager = userProjects.find(p => p.lineManagerName) || userProjects[0]
          
          if (projectWithLineManager && projectWithLineManager.lineManagerName) {
            // Extract name from DN if needed
            const extractedName = extractNameFromDN(projectWithLineManager.lineManagerName)
            // Auto-populate line manager name immediately, just like F-number and name
            setFormData(prev => ({ 
              ...prev, 
              lineManagerName: extractedName 
            }))
          }
        }
      } catch (err) {
        // Don't show error to user, just silently fail
      }
    }
    
    populateLineManagerName()
  }, [loggedBy, managerName])

  useEffect(() => {
    // Auto-populate line manager name when project selection changes
    // Only run after projects are loaded
    if (projects.length > 0 && formData.projectId) {
      const selectedProject = projects.find(
        p => p.id === formData.projectId || p.id === parseInt(formData.projectId)
      )
      
      if (selectedProject && selectedProject.lineManagerName) {
        // Extract name from DN if needed
        const extractedName = extractNameFromDN(selectedProject.lineManagerName)
        // Auto-populate line manager name from selected project, but keep it editable
        setFormData(prev => ({ 
          ...prev, 
          lineManagerName: extractedName 
        }))
      }
    }
  }, [formData.projectId, projects])

  const fetchProjects = async () => {
    try {
      const response = await api.get('/api/projects')
      setProjects(response.data)
    } catch (err) {
    }
  }

  const handleProjectSelect = (projectId) => {
    if (!projectId) {
      setFormData(prev => ({ ...prev, lineManagerName: '' }))
      return
    }
    
    // Find the selected project
    const selectedProject = projects.find(
      p => p.id === projectId || p.id === parseInt(projectId)
    )
    
    if (selectedProject && selectedProject.lineManagerName) {
      // Extract name from DN if needed
      const extractedName = extractNameFromDN(selectedProject.lineManagerName)
      // Auto-populate line manager name from project, but keep it editable
      setFormData(prev => ({ 
        ...prev, 
        lineManagerName: extractedName 
      }))
    } else {
      // Clear if project not found or doesn't have line manager name
      setFormData(prev => ({ ...prev, lineManagerName: '' }))
    }
  }

  const handleFileChange = (e) => {
    const selectedFiles = Array.from(e.target.files)
    setFiles(selectedFiles)
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setLoading(true)
    setError('')
    
    try {
      // Add minimum delay to show spinner
      const [response] = await Promise.all([
        api.post('/api/change-requests', {
          projectId: formData.projectId,
          requestedFeature: formData.requestedFeature,
          reasonForChange: formData.reasonForChange,
          impactLevel: formData.impactLevel,
          lineManagerName: formData.lineManagerName,
          notificationEmail: formData.notificationEmail || null
        }),
        new Promise(resolve => setTimeout(resolve, 1500)) // 1.5 second minimum delay
      ])
      
      // Upload files if any
      if (files.length > 0) {
        const formDataFiles = new FormData()
        files.forEach(file => {
          formDataFiles.append('files', file)
        })
        formDataFiles.append('changeRequestId', response.data.id)
        
        try {
          await api.post('/api/files/upload', formDataFiles, {
            headers: {
              'Content-Type': 'multipart/form-data'
            }
          })
        } catch (fileErr) {
          // Don't fail the whole operation if file upload fails
        }
      }
      
      setLoading(false)
      // Use the project ID instead of change request ID
      const projectId = response.data.projectProjectId || response.data.projectId
      setCreatedChangeRequestId(projectId)
      setShowSuccessModal(true)
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to create change request')
      setLoading(false)
    }
  }

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-content" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Log Change Request</h2>
          <button className="close-button" onClick={onClose}>×</button>
        </div>
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label>Date & Time</label>
            <input type="text" value={new Date().toLocaleString()} readOnly />
          </div>
          <div className="form-group">
            <label>Existing Project *</label>
            <select
              value={formData.projectId}
              onChange={(e) => {
                const selectedProjectId = e.target.value
                setFormData({ ...formData, projectId: selectedProjectId })
                handleProjectSelect(selectedProjectId)
              }}
              required
              disabled={!!preSelectedProjectId}
            >
              <option value="">Select Project</option>
              {projects.map((project) => (
                <option key={project.id} value={project.id}>
                  {project.projectId} - {project.projectName}
                </option>
              ))}
            </select>
          </div>
          <div className="form-group">
            <label>Logged By (Name)</label>
            <input type="text" value={loggedByName} readOnly />
          </div>
          <div className="form-group">
            <label>Logged By (F-Number)</label>
            <input type="text" value={loggedBy} readOnly />
          </div>
          <div className="form-group">
            <label>Line Manager Name *</label>
            <input
              type="text"
              value={formData.lineManagerName}
              onChange={(e) => setFormData({ ...formData, lineManagerName: e.target.value })}
              required
            />
          </div>
          <div className="form-group">
            <label>Requested New Feature / Change Description *</label>
            <textarea
              value={formData.requestedFeature}
              onChange={(e) => setFormData({ ...formData, requestedFeature: e.target.value })}
              required
              rows="4"
            />
          </div>
          <div className="form-group">
            <label>Reason for Change</label>
            <textarea
              value={formData.reasonForChange}
              onChange={(e) => setFormData({ ...formData, reasonForChange: e.target.value })}
              rows="3"
            />
          </div>
          <div className="form-group">
            <label>Impact Level</label>
            <input
              type="text"
              value={formData.impactLevel}
              onChange={(e) => setFormData({ ...formData, impactLevel: e.target.value })}
            />
          </div>
          <div className="form-group">
            <label>Email for Notifications (Optional)</label>
            <input
              type="email"
              value={formData.notificationEmail}
              onChange={(e) => setFormData({ ...formData, notificationEmail: e.target.value })}
              placeholder="your.email@example.com"
            />
            <small style={{ color: '#666', fontSize: '0.85rem', marginTop: '0.25rem', display: 'block' }}>
              Enter your email if you want to receive notifications about this change request
            </small>
          </div>
          <div className="file-upload-group">
            <label>Documents (Optional)</label>
            <div className="file-input-wrapper">
              <input
                type="file"
                multiple
                onChange={handleFileChange}
                accept=".pdf,.doc,.docx,.xls,.xlsx,.txt,.jpg,.jpeg,.png"
              />
            </div>
            {files.length > 0 && (
              <div className="file-list">
                {files.map((file, index) => (
                  <div key={index} className="file-item">
                    <span className="file-item-name">{file.name}</span>
                    <span>({(file.size / 1024).toFixed(2)} KB)</span>
                  </div>
                ))}
              </div>
            )}
          </div>
          {error && <div className="error-message">{error}</div>}
          <div className="modal-actions">
            <button type="button" onClick={onClose}>Cancel</button>
            <button type="submit" disabled={loading}>
              {loading ? (
                <>
                  <Spinner size="small" /> Creating...
                </>
              ) : (
                'Create Change Request'
              )}
            </button>
          </div>
        </form>
      </div>

      {showSuccessModal && createdChangeRequestId && (
        <SuccessModal
          projectId={createdChangeRequestId}
          onClose={() => {
            setShowSuccessModal(false)
            setCreatedChangeRequestId(null)
            onSuccess(createdChangeRequestId)
          }}
        />
      )}
    </div>
  )
}

export default ChangeRequestModal
