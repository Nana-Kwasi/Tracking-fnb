import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import api from '../services/api'
import StatusUpdateModal from '../components/StatusUpdateModal'
import SignOffModal from '../components/SignOffModal'
import DeleteProjectModal from '../components/DeleteProjectModal'
import DeleteChangeRequestModal from '../components/DeleteChangeRequestModal'
import EmailApprovalsModal from '../components/EmailApprovalsModal'
import RefreshButton from '../components/RefreshButton'
import CopyButton from '../components/CopyButton'
import EmptyState from '../components/EmptyState'
import Spinner from '../components/Spinner'
import jsPDF from 'jspdf'
import { autoTable } from 'jspdf-autotable'
import './Projects.css'
import '../styles/statusBadges.css'

// Component to display email approvals
const EmailApprovalsCell = ({ projectId, changeRequestId, isChangeRequest, onViewDetails }) => {
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const fetchEmailNotifications = async () => {
      try {
        const endpoint = isChangeRequest
          ? `/api/change-requests/${changeRequestId}/sign-off/status`
          : `/api/projects/${projectId}/sign-off/status`
        const response = await api.get(endpoint)
        setNotifications(response.data?.notifications || [])
      } catch (error) {
        setNotifications([])
      } finally {
        setLoading(false)
      }
    }

    if (projectId || changeRequestId) {
      fetchEmailNotifications()
    }
  }, [projectId, changeRequestId, isChangeRequest])

  if (loading) {
    return <span style={{ color: '#999', fontSize: '12px' }}>Loading...</span>
  }

  if (notifications.length === 0) {
    return <span style={{ color: '#999', fontSize: '12px' }}>-</span>
  }

  return (
    <div 
      style={{ fontSize: '12px', maxWidth: '200px', cursor: 'pointer' }}
      onClick={(e) => {
        e.stopPropagation()
        if (onViewDetails) onViewDetails()
      }}
      title="Click to view details"
    >
      {notifications.map((notif, idx) => (
        <div key={idx} style={{ marginBottom: '4px' }}>
          <span>{notif.recipientEmail}</span>
          <span style={{ marginLeft: '6px' }}>
            {notif.emailStatus === 'RESPONDED' ? (
              <span style={{ color: '#28a745', fontWeight: 'bold' }}>(Approved)</span>
            ) : notif.emailStatus === 'FAILED' ? (
              <span style={{ color: '#dc3545', fontWeight: 'bold' }}>(Failed)</span>
            ) : (
              <span style={{ color: '#ffc107', fontWeight: 'bold' }}>(Pending)</span>
            )}
          </span>
        </div>
      ))}
    </div>
  )
}

const Projects = () => {
  const navigate = useNavigate()
  const { user } = useAuth()
  const { showError } = useToast()
  const [projects, setProjects] = useState([])
  const [changeRequests, setChangeRequests] = useState([])
  const [selectedProject, setSelectedProject] = useState(null)
  const [selectedChangeRequest, setSelectedChangeRequest] = useState(null)
  const [showStatusModal, setShowStatusModal] = useState(false)
  const [showDeleteModal, setShowDeleteModal] = useState(false)
  const [showDeleteChangeRequestModal, setShowDeleteChangeRequestModal] = useState(false)
  const [showSignOffModal, setShowSignOffModal] = useState(false)
  const [showEmailApprovalsModal, setShowEmailApprovalsModal] = useState(false)
  const [selectedEmailApprovalsProjectId, setSelectedEmailApprovalsProjectId] = useState(null)
  const [selectedEmailApprovalsChangeRequestId, setSelectedEmailApprovalsChangeRequestId] = useState(null)
  const [isEmailApprovalsChangeRequest, setIsEmailApprovalsChangeRequest] = useState(false)
  const [isChangeRequest, setIsChangeRequest] = useState(false)
  const [updatingStatus, setUpdatingStatus] = useState(null)
  const [signOffStatuses, setSignOffStatuses] = useState({}) // { projectId: { isComplete: boolean } }
  const [projectSearch, setProjectSearch] = useState('')
  const [changeRequestSearch, setChangeRequestSearch] = useState('')
  const [openDropdown, setOpenDropdown] = useState(null)
  const [projectStatusFilter, setProjectStatusFilter] = useState('')
  const [projectPriorityFilter, setProjectPriorityFilter] = useState('')
  const [crStatusFilter, setCrStatusFilter] = useState('')
  const [crDateFrom, setCrDateFrom] = useState('')
  const [crDateTo, setCrDateTo] = useState('')
  const [projectDateFrom, setProjectDateFrom] = useState('')
  const [projectDateTo, setProjectDateTo] = useState('')
  const [filterType, setFilterType] = useState('ALL') // 'ALL', 'PROJECTS', 'CHANGE_REQUESTS'
  const [showFilters, setShowFilters] = useState(false)
  const [exporting, setExporting] = useState(false)
  
  const isAdmin = user?.role === 'ADMIN'

  useEffect(() => {
    fetchData()
  }, [])

  useEffect(() => {
    // Check sign-off statuses for all projects and change requests
    const checkSignOffStatuses = async () => {
      const statuses = {}
      
      // Check projects
      for (const project of projects) {
        try {
          const response = await api.get(`/api/projects/${project.id}/sign-off/status`)
          statuses[`project-${project.id}`] = { isComplete: response.data.isComplete }
        } catch (error) {
          // If no sign-off exists, it's complete (no sign-off required)
          statuses[`project-${project.id}`] = { isComplete: true }
        }
      }
      
      // Check change requests
      for (const cr of changeRequests) {
        try {
          const response = await api.get(`/api/change-requests/${cr.id}/sign-off/status`)
          statuses[`cr-${cr.id}`] = { isComplete: response.data.isComplete }
        } catch (error) {
          // If no sign-off exists, it's complete (no sign-off required)
          statuses[`cr-${cr.id}`] = { isComplete: true }
        }
      }
      
      setSignOffStatuses(statuses)
    }
    
    if (projects.length > 0 || changeRequests.length > 0) {
      checkSignOffStatuses()
    }
  }, [projects, changeRequests])

  const fetchData = async () => {
    try {
      const [projectsRes, changeRequestsRes] = await Promise.all([
        api.get('/api/projects'),
        api.get('/api/change-requests')
      ])
      setProjects(projectsRes.data)
      setChangeRequests(changeRequestsRes.data)
    } catch (error) {
    }
  }

  const handleStatusUpdate = (id, isChangeReq = false) => {
    const key = isChangeReq ? `cr-${id}` : `project-${id}`
    const signOffStatus = signOffStatuses[key]
    const isSignOffComplete = signOffStatus?.isComplete !== false // Default to true if not checked
    
    setUpdatingStatus(id)
    if (isChangeReq) {
      setSelectedChangeRequest(id)
      setIsChangeRequest(true)
    } else {
      setSelectedProject(id)
      setIsChangeRequest(false)
    }
    setShowStatusModal(true)
  }

  const handleSignOff = (id, isChangeReq = false) => {
    setUpdatingStatus(id)
    if (isChangeReq) {
      setSelectedChangeRequest(id)
      setIsChangeRequest(true)
    } else {
      setSelectedProject(id)
      setIsChangeRequest(false)
    }
    setShowSignOffModal(true)
  }

  const handleSignOffSuccess = () => {
    setShowSignOffModal(false)
    setUpdatingStatus(null)
    setSelectedProject(null)
    setSelectedChangeRequest(null)
    fetchData()
  }
  
  const handleStatusUpdated = () => {
    setUpdatingStatus(null)
    setShowStatusModal(false)
    setSelectedProject(null)
    setSelectedChangeRequest(null)
    fetchData()
  }

  const handleDeleteProject = (project) => {
    setSelectedProject(project)
    setShowDeleteModal(true)
  }

  const handleDeleteSuccess = () => {
    setShowDeleteModal(false)
    setSelectedProject(null)
    setOpenDropdown(null)
    fetchData()
  }

  const handleDeleteChangeRequest = (changeRequest) => {
    setSelectedChangeRequest(changeRequest)
    setShowDeleteChangeRequestModal(true)
  }

  const handleDeleteChangeRequestSuccess = () => {
    setShowDeleteChangeRequestModal(false)
    setSelectedChangeRequest(null)
    setOpenDropdown(null)
    fetchData()
  }

  const toggleDropdown = (projectId, event) => {
    event.stopPropagation()
    setOpenDropdown(openDropdown === projectId ? null : projectId)
  }

  useEffect(() => {
    const handleClickOutside = () => {
      setOpenDropdown(null)
    }
    document.addEventListener('click', handleClickOutside)
    return () => document.removeEventListener('click', handleClickOutside)
  }, [])


  const STATUS_OPTIONS = [
    'PENDING', 'SIGN_OFF', 'ACCEPTED', 'REJECTED', 'DISCUSSION', 'DOCUMENTATION',
    'DEVELOPERS_DISCUSSION', 'TESTING', 'INT', 'QA', 'UAT',
    'QA_SIGN_OFF_IN_PROGRESS', 'QA_SIGN_OFF_COMPLETE',
    'RELEASE_NOTES_PREPARED', 'RELEASED_TO_PRODUCTION'
  ]

  const PRIORITY_OPTIONS = ['LOW', 'MEDIUM', 'HIGH']

  // Calculate statistics
  const projectStats = {
    total: projects.length,
    pending: projects.filter(p => p.status === 'PENDING').length,
    accepted: projects.filter(p => p.status === 'ACCEPTED').length,
    rejected: projects.filter(p => p.status === 'REJECTED').length,
    inProgress: projects.filter(p => !['PENDING', 'ACCEPTED', 'REJECTED', 'RELEASED_TO_PRODUCTION'].includes(p.status)).length,
    released: projects.filter(p => p.status === 'RELEASED_TO_PRODUCTION').length
  }

  const crStats = {
    total: changeRequests.length,
    pending: changeRequests.filter(cr => cr.status === 'PENDING').length,
    accepted: changeRequests.filter(cr => cr.status === 'ACCEPTED').length,
    rejected: changeRequests.filter(cr => cr.status === 'REJECTED').length,
    inProgress: changeRequests.filter(cr => !['PENDING', 'ACCEPTED', 'REJECTED'].includes(cr.status)).length
  }

  // Filter functions
  const getFilteredProjects = () => {
    return projects.filter((project) => {
      // Search filter - search by Project ID, Project Name, or Logged By (name AND F-number)
      if (projectSearch) {
        const search = projectSearch.toLowerCase()
        const loggedByName = (project.loggedByName || '').toLowerCase()
        const loggedByFNumber = (project.loggedBy || '').toLowerCase()
        
        // Check if search matches Project ID, Project Name, loggedByName, OR loggedBy (F-number)
        const matchesProjectId = project.projectId?.toLowerCase().includes(search)
        const matchesProjectName = project.projectName?.toLowerCase().includes(search)
        const matchesLoggedByName = loggedByName.includes(search)
        const matchesLoggedByFNumber = loggedByFNumber.includes(search)
        
        if (!matchesProjectId && 
            !matchesProjectName && 
            !matchesLoggedByName && 
            !matchesLoggedByFNumber) {
          return false
        }
      }
      // Status filter
      if (projectStatusFilter && project.status !== projectStatusFilter) {
        return false
      }
      // Priority filter
      if (projectPriorityFilter && project.priorityLevel !== projectPriorityFilter) {
        return false
      }
      // Date range filter (only for projects)
      if (projectDateFrom || projectDateTo) {
        const projectDate = project.createdAt ? new Date(project.createdAt) : null
        if (projectDate) {
          if (projectDateFrom && projectDate < new Date(projectDateFrom)) return false
          if (projectDateTo) {
            const toDate = new Date(projectDateTo)
            toDate.setHours(23, 59, 59, 999)
            if (projectDate > toDate) return false
          }
        }
      }
      return true
    })
  }

  const getFilteredChangeRequests = () => {
    return changeRequests.filter((cr) => {
      // Search filter - search by Change Request ID, Project ID, Feature, or Logged By (name AND F-number)
      if (changeRequestSearch) {
        const search = changeRequestSearch.toLowerCase()
        const loggedByName = (cr.loggedByName || '').toLowerCase()
        const loggedByFNumber = (cr.loggedBy || '').toLowerCase()
        
        // Check if search matches Change Request ID, Project ID, Feature, loggedByName, OR loggedBy (F-number)
        const matchesChangeRequestId = cr.changeRequestId?.toLowerCase().includes(search)
        const matchesProjectId = cr.projectProjectId?.toLowerCase().includes(search)
        const matchesFeature = cr.requestedFeature?.toLowerCase().includes(search)
        const matchesLoggedByName = loggedByName.includes(search)
        const matchesLoggedByFNumber = loggedByFNumber.includes(search)
        
        if (!matchesChangeRequestId && 
            !matchesProjectId && 
            !matchesFeature && 
            !matchesLoggedByName && 
            !matchesLoggedByFNumber) {
          return false
        }
      }
      // Status filter
      if (crStatusFilter && cr.status !== crStatusFilter) {
        return false
      }
      // Date range filter (only for change requests)
      if (crDateFrom || crDateTo) {
        const crDate = cr.createdAt ? new Date(cr.createdAt) : null
        if (crDate) {
          if (crDateFrom && crDate < new Date(crDateFrom)) return false
          if (crDateTo) {
            const toDate = new Date(crDateTo)
            toDate.setHours(23, 59, 59, 999)
            if (crDate > toDate) return false
          }
        }
      }
      return true
    })
  }

  const handleExportPDF = async () => {
    setExporting(true)
    try {
      const filteredProjects = getFilteredProjects()
      const filteredCRs = getFilteredChangeRequests()
      
      const doc = new jsPDF()
      
      // Header - Text on left
      doc.setFontSize(18)
      doc.setTextColor(0, 168, 168)
      doc.text('FNB Project Management System', 14, 25)
      doc.setFontSize(14)
      doc.setTextColor(0, 0, 0)
      doc.text('Projects & Change Requests Report', 14, 35)
      
      // Add logo on right side (try to load, but continue if it fails)
      try {
        const logoResponse = await fetch('/Images/logo.png')
        if (logoResponse.ok) {
          const logoBlob = await logoResponse.blob()
          const logoUrl = URL.createObjectURL(logoBlob)
          const logoImg = new Image()
          await new Promise((resolve) => {
            logoImg.onload = () => {
              const pageWidth = doc.internal.pageSize.getWidth()
              const logoWidth = 30
              const logoHeight = 30
              const logoX = pageWidth - logoWidth - 14 // Right side with 14mm margin
              doc.addImage(logoImg, 'PNG', logoX, 10, logoWidth, logoHeight)
              URL.revokeObjectURL(logoUrl)
              resolve()
            }
            logoImg.onerror = () => {
              URL.revokeObjectURL(logoUrl)
              resolve() // Continue without logo
            }
            logoImg.src = logoUrl
          })
        }
      } catch (logoError) {
        // Continue without logo
      }
      
      // Report info
      doc.setFontSize(10)
      doc.text(`Generated on: ${new Date().toLocaleString()}`, 14, 45)
      doc.text(`Total Projects: ${filteredProjects.length} | Total Change Requests: ${filteredCRs.length}`, 14, 50)
      
      let yPos = 60
      
      // Projects table
      if (filteredProjects.length > 0) {
        const projectsData = filteredProjects.map(p => [
          p.projectId || '',
          p.projectName || '',
          p.department || 'N/A',
          p.branch || 'N/A',
          p.priorityLevel || 'N/A',
          p.status || '',
          p.loggedByName || p.loggedBy || 'N/A',
          p.createdAt ? new Date(p.createdAt).toLocaleDateString() : 'N/A'
        ])
        
        autoTable(doc, {
          startY: yPos,
          head: [['Project ID', 'Project Name', 'Department', 'Branch', 'Priority', 'Status', 'Logged By', 'Date Logged']],
          body: projectsData,
          styles: { fontSize: 7 },
          headStyles: { fillColor: [0, 168, 168] },
          margin: { left: 14, right: 14 }
        })
        
        yPos = doc.lastAutoTable.finalY + 15
      }
      
      // Change Requests table
      if (filteredCRs.length > 0) {
        const crData = filteredCRs.map(cr => [
          cr.changeRequestId || '',
          cr.projectProjectId || '',
          (cr.requestedFeature || '').substring(0, 50),
          cr.impactLevel || 'N/A',
          cr.status || '',
          cr.loggedByName || cr.loggedBy || 'N/A',
          cr.createdAt ? new Date(cr.createdAt).toLocaleDateString() : 'N/A'
        ])
        
        autoTable(doc, {
          startY: yPos,
          head: [['Change Request ID', 'Project ID', 'Requested Feature', 'Impact Level', 'Status', 'Logged By', 'Date Logged']],
          body: crData,
          styles: { fontSize: 7 },
          headStyles: { fillColor: [0, 168, 168] },
          margin: { left: 14, right: 14 }
        })
      }
      
      // Footer
      const pageCount = doc.internal.pages.length - 1
      for (let i = 1; i <= pageCount; i++) {
        doc.setPage(i)
        doc.setFontSize(8)
        doc.text(
          `FNB Project Management System ${new Date().getFullYear()}. All Rights Reserved. Page ${i} of ${pageCount}`,
          14,
          doc.internal.pageSize.height - 10
        )
      }
      
      const filename = `FNB_Projects_Report_${new Date().toISOString().split('T')[0]}.pdf`
      await new Promise(resolve => setTimeout(resolve, 500))
      doc.save(filename)
      setExporting(false)
    } catch (error) {
      showError('Failed to export PDF')
      setExporting(false)
    }
  }

  const clearFilters = () => {
    setProjectStatusFilter('')
    setProjectPriorityFilter('')
    setCrStatusFilter('')
    setProjectDateFrom('')
    setProjectDateTo('')
    setCrDateFrom('')
    setCrDateTo('')
    setProjectSearch('')
    setChangeRequestSearch('')
    setFilterType('ALL')
  }

  const filteredProjects = getFilteredProjects()
  const filteredChangeRequests = getFilteredChangeRequests()

  return (
    <div className="projects-page">
      <div className="page-header">
        <h1>Projects Management</h1>
        <div style={{ display: 'flex', gap: '1rem', alignItems: 'center' }}>
          {isAdmin && (
            <>
              <button
                className="filter-toggle-btn"
                onClick={() => setShowFilters(!showFilters)}
                style={{
                  padding: '0.75rem 1.5rem',
                  background: showFilters ? '#00A8A8' : '#f0f0f0',
                  color: showFilters ? 'white' : '#333',
                  border: 'none',
                  borderRadius: '8px',
                  cursor: 'pointer',
                  fontWeight: 500,
                  transition: 'all 0.2s'
                }}
              >
                {showFilters ? 'Hide Filters' : 'Show Filters'}
              </button>
              <button
                className="export-btn"
                onClick={handleExportPDF}
                disabled={exporting}
                style={{
                  padding: '0.75rem 1.5rem',
                  background: '#28a745',
                  color: 'white',
                  border: 'none',
                  borderRadius: '8px',
                  cursor: exporting ? 'not-allowed' : 'pointer',
                  fontWeight: 500,
                  opacity: exporting ? 0.6 : 1,
                  transition: 'all 0.2s',
                  display: 'flex',
                  alignItems: 'center',
                  gap: '0.5rem'
                }}
              >
                {exporting ? (
                  <>
                    <Spinner size="small" />
                    Exporting PDF...
                  </>
                ) : (
                  'Export PDF'
                )}
              </button>
            </>
          )}
          <RefreshButton onRefresh={fetchData} />
        </div>
      </div>

      {isAdmin && showFilters && (
        <div className="admin-filters">
          <div className="filters-header">
            <h3>Advanced Filters</h3>
            <button className="clear-filters-btn" onClick={clearFilters}>
              Clear All
            </button>
          </div>
          <div className="filter-type-section">
            <label className="filter-label">Filter Type</label>
            <select
              className="filter-select"
              value={filterType}
              onChange={(e) => setFilterType(e.target.value)}
            >
              <option value="ALL">All (Projects & Change Requests)</option>
              <option value="PROJECTS">New Project Requests Only</option>
              <option value="CHANGE_REQUESTS">Change Requests Only</option>
            </select>
          </div>
          <div className="filters-grid">
            {(filterType === 'ALL' || filterType === 'PROJECTS') && (
              <>
                <div className="filter-item">
                  <label className="filter-label">Project Status</label>
                  <select
                    className="filter-select"
                    value={projectStatusFilter}
                    onChange={(e) => setProjectStatusFilter(e.target.value)}
                  >
                    <option value="">All Statuses</option>
                    {STATUS_OPTIONS.map(status => (
                      <option key={status} value={status}>{status}</option>
                    ))}
                  </select>
                </div>
                <div className="filter-item">
                  <label className="filter-label">Priority</label>
                  <select
                    className="filter-select"
                    value={projectPriorityFilter}
                    onChange={(e) => setProjectPriorityFilter(e.target.value)}
                  >
                    <option value="">All Priorities</option>
                    {PRIORITY_OPTIONS.map(priority => (
                      <option key={priority} value={priority}>{priority}</option>
                    ))}
                  </select>
                </div>
                <div className="filter-item">
                  <label className="filter-label">Project Date From</label>
                  <input
                    type="date"
                    className="filter-input"
                    value={projectDateFrom}
                    onChange={(e) => setProjectDateFrom(e.target.value)}
                  />
                </div>
                <div className="filter-item">
                  <label className="filter-label">Project Date To</label>
                  <input
                    type="date"
                    className="filter-input"
                    value={projectDateTo}
                    onChange={(e) => setProjectDateTo(e.target.value)}
                  />
                </div>
              </>
            )}
            {(filterType === 'ALL' || filterType === 'CHANGE_REQUESTS') && (
              <>
                <div className="filter-item">
                  <label className="filter-label">Change Request Status</label>
                  <select
                    className="filter-select"
                    value={crStatusFilter}
                    onChange={(e) => setCrStatusFilter(e.target.value)}
                  >
                    <option value="">All Statuses</option>
                    {STATUS_OPTIONS.map(status => (
                      <option key={status} value={status}>{status}</option>
                    ))}
                  </select>
                </div>
                <div className="filter-item">
                  <label className="filter-label">Change Request Date From</label>
                  <input
                    type="date"
                    className="filter-input"
                    value={crDateFrom}
                    onChange={(e) => setCrDateFrom(e.target.value)}
                  />
                </div>
                <div className="filter-item">
                  <label className="filter-label">Change Request Date To</label>
                  <input
                    type="date"
                    className="filter-input"
                    value={crDateTo}
                    onChange={(e) => setCrDateTo(e.target.value)}
                  />
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {isAdmin && (
        <div className="stats-cards" style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
          gap: '1rem',
          marginBottom: '2rem'
        }}>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>Total Projects</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#00A8A8' }}>{projectStats.total}</div>
          </div>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>Pending</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#ffc107' }}>{projectStats.pending}</div>
          </div>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>In Progress</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#17a2b8' }}>{projectStats.inProgress}</div>
          </div>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>Released</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#28a745' }}>{projectStats.released}</div>
          </div>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>Total Change Requests</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#00A8A8' }}>{crStats.total}</div>
          </div>
          <div style={{ background: 'white', padding: '1.5rem', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0, 0, 0, 0.08)' }}>
            <div style={{ fontSize: '0.875rem', color: '#666', marginBottom: '0.5rem' }}>Pending CRs</div>
            <div style={{ fontSize: '2rem', fontWeight: 600, color: '#ffc107' }}>{crStats.pending}</div>
          </div>
        </div>
      )}

      <div className="tables-section">
        <div className="table-container">
          <div className="table-header-with-search">
            <h2>New Project Requests</h2>
            <input
              type="text"
              placeholder="Search by Project ID, Name, or User Name..."
              className="search-input"
              value={projectSearch}
              onChange={(e) => setProjectSearch(e.target.value)}
            />
          </div>
          <table>
            <thead>
              <tr>
                <th>Project ID</th>
                <th>Project Name</th>
                <th>Department</th>
                <th>Branch</th>
                <th>Priority</th>
                <th>Problem Statement</th>
                <th>Benefit</th>
                <th>Line Manager</th>
                <th>Status</th>
                <th>Email Approvals</th>
                <th>Files</th>
                <th>Logged By</th>
                <th>Date Logged</th>
                <th>Status Updated</th>
                <th>Updated By</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredProjects.length === 0 ? (
                <tr>
                  <td colSpan="16" style={{ textAlign: 'center', padding: '2rem', color: '#999' }}>
                    No projects found matching the filters
                  </td>
                </tr>
              ) : (
                filteredProjects.map((project) => (
                  <tr 
                    key={project.id}
                    onClick={() => navigate(`/project/${project.id}`)}
                    className="clickable-row"
                  >
                  <td onClick={(e) => e.stopPropagation()}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <span>{project.projectId}</span>
                      <CopyButton text={project.projectId} size="small" />
                    </div>
                  </td>
                  <td>{project.projectName}</td>
                  <td>{project.department}</td>
                  <td>{project.branch}</td>
                  <td>{project.priorityLevel}</td>
                  <td style={{ maxWidth: '200px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={project.problemStatement || ''}>
                    {project.problemStatement || '-'}
                  </td>
                  <td style={{ maxWidth: '200px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={project.benefit || ''}>
                    {project.benefit || '-'}
                  </td>
                  <td>{project.lineManagerName || '-'}</td>
                  <td><span className={`status-badge ${project.status.toLowerCase()}`}>{project.status}</span></td>
                  <td>
                    <EmailApprovalsCell 
                      projectId={project.id} 
                      isChangeRequest={false}
                      onViewDetails={() => {
                        setSelectedEmailApprovalsProjectId(project.id)
                        setSelectedEmailApprovalsChangeRequestId(null)
                        setIsEmailApprovalsChangeRequest(false)
                        setShowEmailApprovalsModal(true)
                      }}
                    />
                  </td>
                  <td onClick={(e) => e.stopPropagation()}>
                    {project.attachments && project.attachments.length > 0 ? (
                      <div className="files-list">
                        {project.attachments.map((file) => (
                          <div key={file.id} className="file-link">
                            <span 
                              className="file-name" 
                              onClick={(e) => {
                                e.stopPropagation()
                                window.open(`http://localhost:5050/project-tracker/api/files/view/${file.id}`, '_blank')
                              }}
                              title="Click to view"
                            >
                              {file.fileName}
                            </span>
                            <button
                              className="file-download-btn"
                              onClick={async (e) => {
                                e.stopPropagation()
                                try {
                                  const response = await api.get(`/api/files/download/${file.id}`, {
                                    responseType: 'blob'
                                  })
                                  const url = window.URL.createObjectURL(new Blob([response.data]))
                                  const link = document.createElement('a')
                                  link.href = url
                                  link.setAttribute('download', file.fileName)
                                  document.body.appendChild(link)
                                  link.click()
                                  link.remove()
                                  window.URL.revokeObjectURL(url)
                                } catch (error) {
                                  showError('Failed to download file')
                                }
                              }}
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
                  <td>{project.loggedByName || project.loggedBy || 'N/A'}</td>
                  <td>{project.createdAt ? new Date(project.createdAt).toLocaleDateString() : 'N/A'}</td>
                  <td>{project.statusUpdatedAt ? new Date(project.statusUpdatedAt).toLocaleString() : '-'}</td>
                  <td>{project.updatedBy || '-'}</td>
                  <td onClick={(e) => e.stopPropagation()}>
                    <div className="action-menu-container">
                      <button
                        className="action-menu-trigger"
                        onClick={(e) => toggleDropdown(project.id, e)}
                        title="Actions"
                      >
                        <span className="action-menu-dots">⋯</span>
                      </button>
                      {openDropdown === project.id && (
                        <div className="action-menu-dropdown" onClick={(e) => e.stopPropagation()}>
                          <button
                            className="action-menu-item"
                            onClick={() => {
                              handleStatusUpdate(project.id, false)
                              setOpenDropdown(null)
                            }}
                            disabled={updatingStatus === project.id}
                          >
                            {updatingStatus === project.id ? (
                              <>
                                <Spinner size="small" /> Updating...
                              </>
                            ) : (
                              <>
                                <span className="action-menu-icon">📝</span>
                                Update Status
                              </>
                            )}
                          </button>
                          {isAdmin && (
                            <button
                              className="action-menu-item action-menu-item-danger"
                              onClick={() => {
                                handleDeleteProject(project)
                                setOpenDropdown(null)
                              }}
                            >
                              <span className="action-menu-icon">🗑️</span>
                              Delete
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  </td>
                </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <div className="table-container">
          <div className="table-header-with-search">
            <h2>Change Requests</h2>
            <input
              type="text"
              placeholder="Search by Change Request ID, Project ID, Feature, or User Name..."
              className="search-input"
              value={changeRequestSearch}
              onChange={(e) => setChangeRequestSearch(e.target.value)}
            />
          </div>
          <table>
            <thead>
              <tr>
                <th>Change Request ID</th>
                <th>Project ID</th>
                <th>Requested Feature</th>
                <th>Impact Level</th>
                <th>Line Manager</th>
                <th>Status</th>
                <th>Email Approvals</th>
                <th>Files</th>
                <th>Logged By</th>
                <th>Date Logged</th>
                <th>Status Updated</th>
                <th>Updated By</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredChangeRequests.length === 0 ? (
                <tr>
                  <td colSpan="13" style={{ textAlign: 'center', padding: '2rem', color: '#999' }}>
                    No change requests found matching the filters
                  </td>
                </tr>
              ) : (
                filteredChangeRequests.map((cr) => {
                  // Find the associated project for this change request
                  const associatedProject = projects.find(p => p.projectId === cr.projectProjectId)
                  return (
                  <tr 
                    key={cr.id}
                    onClick={() => {
                      if (associatedProject) {
                        navigate(`/project/${associatedProject.id}`)
                      }
                    }}
                    className={associatedProject ? 'clickable-row' : ''}
                  >
                  <td onClick={(e) => e.stopPropagation()}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <span>{cr.changeRequestId || `CR-${cr.id}`}</span>
                      {cr.changeRequestId && <CopyButton text={cr.changeRequestId} size="small" />}
                    </div>
                  </td>
                  <td onClick={(e) => e.stopPropagation()}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <span>{cr.projectProjectId}</span>
                      <CopyButton text={cr.projectProjectId} size="small" />
                    </div>
                  </td>
                  <td>{cr.requestedFeature}</td>
                  <td>{cr.impactLevel}</td>
                  <td>{cr.lineManagerName || '-'}</td>
                  <td><span className={`status-badge ${cr.status.toLowerCase()}`}>{cr.status}</span></td>
                  <td>
                    <EmailApprovalsCell 
                      changeRequestId={cr.id} 
                      isChangeRequest={true}
                      onViewDetails={() => {
                        setSelectedEmailApprovalsProjectId(null)
                        setSelectedEmailApprovalsChangeRequestId(cr.id)
                        setIsEmailApprovalsChangeRequest(true)
                        setShowEmailApprovalsModal(true)
                      }}
                    />
                  </td>
                  <td onClick={(e) => e.stopPropagation()}>
                    {cr.attachments && cr.attachments.length > 0 ? (
                      <div className="files-list">
                        {cr.attachments.map((file) => (
                          <div key={file.id} className="file-link">
                            <span 
                              className="file-name" 
                              onClick={(e) => {
                                e.stopPropagation()
                                window.open(`http://localhost:5050/project-tracker/api/files/view/${file.id}`, '_blank')
                              }}
                              title="Click to view"
                            >
                              {file.fileName}
                            </span>
                            <button
                              className="file-download-btn"
                              onClick={async (e) => {
                                e.stopPropagation()
                                try {
                                  const response = await api.get(`/api/files/download/${file.id}`, {
                                    responseType: 'blob'
                                  })
                                  const url = window.URL.createObjectURL(new Blob([response.data]))
                                  const link = document.createElement('a')
                                  link.href = url
                                  link.setAttribute('download', file.fileName)
                                  document.body.appendChild(link)
                                  link.click()
                                  link.remove()
                                  window.URL.revokeObjectURL(url)
                                } catch (error) {
                                  showError('Failed to download file')
                                }
                              }}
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
                  <td>{cr.statusUpdatedAt ? new Date(cr.statusUpdatedAt).toLocaleString() : '-'}</td>
                  <td>{cr.updatedBy || '-'}</td>
                  <td onClick={(e) => e.stopPropagation()}>
                    <div className="action-menu-container">
                      <button
                        className="action-menu-trigger"
                        onClick={(e) => toggleDropdown(`cr-${cr.id}`, e)}
                        title="Actions"
                      >
                        <span className="action-menu-dots">⋯</span>
                      </button>
                      {openDropdown === `cr-${cr.id}` && (
                        <div className="action-menu-dropdown" onClick={(e) => e.stopPropagation()}>
                          <button
                            className="action-menu-item"
                            onClick={() => {
                              const key = `cr-${cr.id}`
                              const signOffStatus = signOffStatuses[key]
                              const hasSignOffEmails = signOffStatus && signOffStatuses[key] !== undefined
                              const isSignOffComplete = signOffStatus?.isComplete !== false
                              
                              // If sign-off emails exist but not complete, only allow SIGN_OFF status
                              if (hasSignOffEmails && !isSignOffComplete) {
                                handleSignOff(cr.id, true)
                              } else {
                                handleStatusUpdate(cr.id, true)
                              }
                              setOpenDropdown(null)
                            }}
                            disabled={updatingStatus === cr.id}
                          >
                            {updatingStatus === cr.id ? (
                              <>
                                <Spinner size="small" /> Updating...
                              </>
                            ) : (
                              <>
                                <span className="action-menu-icon">📝</span>
                                Update Status
                              </>
                            )}
                          </button>
                          {isAdmin && (
                            <button
                              className="action-menu-item action-menu-item-danger"
                              onClick={() => {
                                handleDeleteChangeRequest(cr)
                                setOpenDropdown(null)
                              }}
                            >
                              <span className="action-menu-icon">🗑️</span>
                              Delete
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  </td>
                </tr>
                )
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {showStatusModal && (
        <StatusUpdateModal
          id={isChangeRequest ? selectedChangeRequest : selectedProject}
          isChangeRequest={isChangeRequest}
          onClose={() => {
            setShowStatusModal(false)
            setUpdatingStatus(null)
            setSelectedProject(null)
            setSelectedChangeRequest(null)
          }}
          onSuccess={handleStatusUpdated}
          signOffComplete={(() => {
            const id = isChangeRequest ? selectedChangeRequest : selectedProject
            const key = isChangeRequest ? `cr-${id}` : `project-${id}`
            return signOffStatuses[key]?.isComplete !== false
          })()}
        />
      )}

      {showSignOffModal && (
        <SignOffModal
          id={isChangeRequest ? selectedChangeRequest : selectedProject}
          isChangeRequest={isChangeRequest}
          onClose={() => {
            setShowSignOffModal(false)
            setUpdatingStatus(null)
            setSelectedProject(null)
            setSelectedChangeRequest(null)
          }}
          onSuccess={handleSignOffSuccess}
        />
      )}

      {showDeleteModal && selectedProject && (
        <DeleteProjectModal
          project={selectedProject}
          onClose={() => {
            setShowDeleteModal(false)
            setSelectedProject(null)
          }}
          onSuccess={handleDeleteSuccess}
        />
      )}

      {showDeleteChangeRequestModal && selectedChangeRequest && (
        <DeleteChangeRequestModal
          changeRequest={selectedChangeRequest}
          onClose={() => {
            setShowDeleteChangeRequestModal(false)
            setSelectedChangeRequest(null)
          }}
          onSuccess={handleDeleteChangeRequestSuccess}
        />
      )}

      {showEmailApprovalsModal && (
        <EmailApprovalsModal
          projectId={selectedEmailApprovalsProjectId}
          changeRequestId={selectedEmailApprovalsChangeRequestId}
          isChangeRequest={isEmailApprovalsChangeRequest}
          onClose={() => {
            setShowEmailApprovalsModal(false)
            setSelectedEmailApprovalsProjectId(null)
            setSelectedEmailApprovalsChangeRequestId(null)
          }}
        />
      )}
    </div>
  )
}

export default Projects
