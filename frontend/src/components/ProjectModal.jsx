import { useState, useEffect } from 'react'
import { useAuth } from '../context/AuthContext'
import api from '../services/api'
import Spinner from './Spinner'
import SuccessModal from './SuccessModal'
import './Modal.css'

const BRANCHES = [
  '3003 – ACCRA BRANCH – 330102',
  '4126 – MAKOLA BRANCH – 330111',
  '6824 – TEMA BRANCH (COMM) – 330120',
  '6735 – AIRPORT BRANCH – 330119',
  '6822 – MARKET CIRCLE – 330401 (Takoradi)',
  '6753 – ADUM BRANCH – 330601 (Kumasi)',
  '3012 – WEST HILLS MALL – 330108',
  '3002 – JUNCTION SHOPPING CENTRE BRANCH – 330101',
  '4127 – TEMA BRANCH (COMM) – 330112',
  '3006 – ACCRA MALL BRANCH – 330106',
  '4128 – KEJETIA BRANCH – 330602'
]

const ProjectModal = ({ onClose, onSuccess, project = null, isEdit = false }) => {
  const { user } = useAuth()
  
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
  const userEmail = user?.email || ''
  
  const [formData, setFormData] = useState({
    projectName: '',
    department: '',
    branch: '',
    problemStatement: '',
    benefit: '',
    lineManagerName: managerName || '',
    priorityLevel: 'MEDIUM',
    notificationEmail: userEmail || ''
  })
  const [files, setFiles] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [showSuccessModal, setShowSuccessModal] = useState(false)
  const [createdProjectId, setCreatedProjectId] = useState('')

  useEffect(() => {
    if (isEdit && project) {
      setFormData({
        projectName: project.projectName || '',
        department: project.department || '',
        branch: project.branch || '',
        problemStatement: project.problemStatement || '',
        benefit: project.benefit || '',
        lineManagerName: project.lineManagerName || managerName || '',
        priorityLevel: project.priorityLevel || 'MEDIUM',
        notificationEmail: project.notificationEmail || userEmail || ''
      })
    } else if (!isEdit) {
      // Pre-populate for new projects
      setFormData(prev => ({
        ...prev,
        lineManagerName: managerName || prev.lineManagerName,
        notificationEmail: userEmail || prev.notificationEmail
      }))
    }
  }, [isEdit, project, managerName, userEmail])

  const handleFileChange = (e) => {
    const selectedFiles = Array.from(e.target.files)
    setFiles(selectedFiles)
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setLoading(true)
    setError('')
    
    const payload = {
      projectName: formData.projectName,
      department: formData.department,
      branch: formData.branch,
      problemStatement: formData.problemStatement,
      benefit: formData.benefit,
      lineManagerName: formData.lineManagerName,
      priorityLevel: formData.priorityLevel,
      notificationEmail: formData.notificationEmail || null
    }

    try {
      // Add minimum delay to show spinner
      const [response] = await Promise.all([
        isEdit 
          ? api.put(`/api/projects/${project.id}`, payload)
          : api.post('/api/projects', payload),
        new Promise(resolve => setTimeout(resolve, 1500)) // 1.5 second minimum delay
      ])
      
      let projectId
      if (isEdit) {
        projectId = response.data.projectId
      } else {
        projectId = response.data.projectId
        setCreatedProjectId(projectId)
        
        // Upload files if any
        if (files.length > 0) {
          const formDataFiles = new FormData()
          files.forEach(file => {
            formDataFiles.append('files', file)
          })
          formDataFiles.append('projectId', response.data.id)
          
          try {
            await api.post('/api/files/upload', formDataFiles, {
              headers: {
                'Content-Type': 'multipart/form-data'
              }
            })
          } catch (fileErr) {
            console.error('File upload error:', fileErr)
            // Don't fail the whole operation if file upload fails
          }
        }
        
        setShowSuccessModal(true)
        setLoading(false)
        return
      }
      
      setLoading(false)
      onSuccess()
    } catch (err) {
      setError(err.response?.data?.message || err.message || 'Failed to create project')
      setLoading(false)
    }
  }

  const handleSuccessModalClose = () => {
    setShowSuccessModal(false)
    onSuccess()
  }

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-content" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Log New Project Request</h2>
          <button className="close-button" onClick={onClose}>×</button>
        </div>
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label>Date & Time</label>
            <input type="text" value={new Date().toLocaleString()} readOnly />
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
              readOnly
              required
            />
          </div>
          <div className="form-group">
            <label>Project Name *</label>
            <input
              type="text"
              value={formData.projectName}
              onChange={(e) => setFormData({ ...formData, projectName: e.target.value })}
              required
            />
          </div>
          <div className="form-group">
            <label>Department</label>
            <input
              type="text"
              value={formData.department}
              onChange={(e) => setFormData({ ...formData, department: e.target.value })}
            />
          </div>
          <div className="form-group">
            <label>Branch</label>
            <select
              value={formData.branch}
              onChange={(e) => setFormData({ ...formData, branch: e.target.value })}
            >
              <option value="">Select Branch</option>
              {BRANCHES.map((branch) => (
                <option key={branch} value={branch}>{branch}</option>
              ))}
            </select>
          </div>
          <div className="form-group">
            <label>Problem Statement *</label>
            <textarea
              value={formData.problemStatement}
              onChange={(e) => setFormData({ ...formData, problemStatement: e.target.value })}
              required
              rows="4"
            />
          </div>
          <div className="form-group">
            <label>Benefit *</label>
            <textarea
              value={formData.benefit}
              onChange={(e) => setFormData({ ...formData, benefit: e.target.value })}
              required
              rows="3"
            />
          </div>
          <div className="form-group">
            <label>Priority Level *</label>
            <select
              value={formData.priorityLevel}
              onChange={(e) => setFormData({ ...formData, priorityLevel: e.target.value })}
              required
            >
              <option value="LOW">Low</option>
              <option value="MEDIUM">Medium</option>
              <option value="HIGH">High</option>
            </select>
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
              Enter your email if you want to receive notifications about this project. You can clear this field if you don't want notifications.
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
                  <Spinner size="small" /> {isEdit ? 'Updating...' : 'Creating...'}
                </>
              ) : (
                isEdit ? 'Update Project' : 'Create Project'
              )}
            </button>
          </div>
        </form>
      </div>
      {showSuccessModal && (
        <SuccessModal
          projectId={createdProjectId}
          onClose={handleSuccessModalClose}
        />
      )}
    </div>
  )
}

export default ProjectModal
