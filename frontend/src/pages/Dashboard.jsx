import { useEffect, useState } from 'react'
import { useAuth } from '../context/AuthContext'
import api from '../services/api'
import { Pie, Bar } from 'react-chartjs-2'
import {
  Chart as ChartJS,
  ArcElement,
  Tooltip,
  Legend,
  CategoryScale,
  LinearScale,
  BarElement,
  Title
} from 'chart.js'
import EmptyState from '../components/EmptyState'
import EmailApprovalsModal from '../components/EmailApprovalsModal'
import ProjectModal from '../components/ProjectModal'
import ChangeRequestModal from '../components/ChangeRequestModal'
import SuccessModal from '../components/SuccessModal'
import { useToast } from '../context/ToastContext'
import Spinner from '../components/Spinner'
import './Dashboard.css'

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
        // If no sign-off exists, set empty array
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
    return <span style={{ color: '#999' }}>Loading...</span>
  }

  if (notifications.length === 0) {
    return <span style={{ color: '#999' }}>-</span>
  }

  return (
    <div 
      style={{ fontSize: '12px', maxWidth: '200px', cursor: onViewDetails ? 'pointer' : 'default' }}
      onClick={(e) => {
        e.stopPropagation()
        if (onViewDetails) onViewDetails()
      }}
      title={onViewDetails ? "Click to view details" : ""}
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

ChartJS.register(
  ArcElement,
  Tooltip,
  Legend,
  CategoryScale,
  LinearScale,
  BarElement,
  Title
)

const Dashboard = () => {
  const { user } = useAuth()
  const { showSuccess } = useToast()
  const [stats, setStats] = useState(null)
  const [loading, setLoading] = useState(true)
  const [shownNotificationIds, setShownNotificationIds] = useState(new Set())
  const [showFabDropdown, setShowFabDropdown] = useState(false)
  const [showProjectModal, setShowProjectModal] = useState(false)
  const [showChangeRequestModal, setShowChangeRequestModal] = useState(false)
  const [showSuccessModal, setShowSuccessModal] = useState(false)
  const [successProjectId, setSuccessProjectId] = useState(null)
  const [successChangeRequestId, setSuccessChangeRequestId] = useState(null)
  const [selectedEmailApprovalsProjectId, setSelectedEmailApprovalsProjectId] = useState(null)
  const [selectedEmailApprovalsChangeRequestId, setSelectedEmailApprovalsChangeRequestId] = useState(null)
  const [isEmailApprovalsChangeRequest, setIsEmailApprovalsChangeRequest] = useState(false)
  const [showEmailApprovalsModal, setShowEmailApprovalsModal] = useState(false)

  useEffect(() => {
    fetchDashboard()
    
    // Listen for refresh event from Layout
    const handleRefresh = () => {
      fetchDashboard()
    }
    window.addEventListener('refresh-dashboard', handleRefresh)
    return () => window.removeEventListener('refresh-dashboard', handleRefresh)
  }, [])


  const fetchDashboard = async () => {
    try {
      const response = await api.get('/api/dashboard')
      console.log('Status map:', response.data?.projectsByStatusMap)
      console.log('Department map:', response.data?.projectsByDepartmentMap)
      console.log('Priority map:', response.data?.projectsByPriorityMap)
      setStats(response.data)
    } catch (error) {
      console.error('Failed to fetch dashboard:', error)
    } finally {
      setLoading(false)
    }
  }


  const handleProjectCreated = (projectId) => {
    setShowProjectModal(false)
    setShowFabDropdown(false)
    setSuccessProjectId(projectId)
    setShowSuccessModal(true)
    fetchDashboard()
  }

  const handleChangeRequestCreated = (changeRequestId) => {
    setShowChangeRequestModal(false)
    setShowFabDropdown(false)
    setSuccessChangeRequestId(changeRequestId)
    setShowSuccessModal(true)
    fetchDashboard()
  }

  const handleFabClick = () => {
    setShowFabDropdown(!showFabDropdown)
  }

  const handleLogProject = () => {
    setShowFabDropdown(false)
    setShowProjectModal(true)
  }

  const handleLogChangeRequest = () => {
    setShowFabDropdown(false)
    setShowChangeRequestModal(true)
  }

  // Close dropdown when clicking outside
  useEffect(() => {
    const handleClickOutside = (event) => {
      if (showFabDropdown && !event.target.closest('.fab-container')) {
        setShowFabDropdown(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [showFabDropdown])

  if (loading) {
    return (
      <div className="loading-container">
        <Spinner size="medium" />
        <p>Loading dashboard...</p>
      </div>
    )
  }

  
  const statusColors = {
    PENDING: '#ffc107',                    // Yellow/Amber
    SIGN_OFF: '#00A8A8',                   // Teal (brand color)
    ACCEPTED: '#28a745',                   // Green
    REJECTED: '#dc3545',                   // Red
    DISCUSSION: '#6f42c1',                 // Purple
    DOCUMENTATION: '#17a2b8',              // Cyan
    DEVELOPERS_DISCUSSION: '#20c997',      // Teal green
    TESTING: '#fd7e14',                    // Orange
    INT: '#e83e8c',                        // Pink
    QA: '#007bff',                         // Blue
    UAT: '#6610f2',                        // Indigo
    QA_SIGN_OFF_IN_PROGRESS: '#00B3B3',    // Light teal
    QA_SIGN_OFF_COMPLETE: '#20c997',       // Teal green
    RELEASE_NOTES_PREPARED: '#ffc107',     // Yellow
    RELEASED_TO_PRODUCTION: '#28a745',     // Green
    IN_PROGRESS: '#17a2b8',                // Cyan (fallback)
    COMPLETED: '#6c757d'                   // Gray (fallback)
  }

  // Generate unique colors for each status
  const getStatusColor = (status, index) => {
    // First check if we have a predefined color
    if (statusColors[status]) {
      return statusColors[status]
    }
    // If not, generate a unique color based on status name hash
    // This ensures same status always gets same color
    const colors = [
      '#FF6B6B', '#4ECDC4', '#45B7D1', '#FFA07A', '#98D8C8',
      '#F7DC6F', '#BB8FCE', '#85C1E2', '#F8B739', '#52BE80',
      '#EC7063', '#5DADE2', '#F4D03F', '#58D68D', '#F1948A',
      '#7FB3D3', '#F5B041', '#82E0AA', '#F1948A', '#85C1E9'
    ]
    // Use hash of status string to get consistent color
    let hash = 0
    for (let i = 0; i < status.length; i++) {
      hash = status.charCodeAt(i) + ((hash << 5) - hash)
    }
    return colors[Math.abs(hash) % colors.length]
  }

  const statusData = {
    labels: stats?.projectsByStatusMap ? Object.keys(stats.projectsByStatusMap) : [],
    datasets: [{
      label: 'Projects by Status',
      data: stats?.projectsByStatusMap ? Object.values(stats.projectsByStatusMap) : [],
      backgroundColor: stats?.projectsByStatusMap ? Object.keys(stats.projectsByStatusMap).map((status, index) => 
        getStatusColor(status, index)
      ) : [],
      borderColor: '#fff',
      borderWidth: 2
    }]
  }

  const departmentData = {
    labels: stats?.projectsByDepartmentMap ? Object.keys(stats.projectsByDepartmentMap) : [],
    datasets: [{
      label: 'Projects by Department',
      data: stats?.projectsByDepartmentMap ? Object.values(stats.projectsByDepartmentMap) : [],
      backgroundColor: '#00A8A8',
      borderColor: '#008080',
      borderWidth: 1
    }]
  }

  const priorityData = {
    labels: stats?.projectsByPriorityMap ? Object.keys(stats.projectsByPriorityMap) : [],
    datasets: [{
      label: 'Projects by Priority',
      data: stats?.projectsByPriorityMap ? Object.values(stats.projectsByPriorityMap) : [],
      backgroundColor: ['#28a745', '#ffc107', '#dc3545'],
      borderColor: '#fff',
      borderWidth: 1
    }]
  }

  const chartOptions = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
      legend: {
        position: 'bottom',
        labels: {
          padding: 15,
          font: {
            size: 12
          }
        }
      },
      tooltip: {
        padding: 10
      }
    }
  }

  const barOptions = {
    ...chartOptions,
    scales: {
      y: {
        beginAtZero: true,
        ticks: {
          stepSize: 1
        }
      }
    }
  }

  return (
    <div className="dashboard">
      <div className="stats-grid">
        <div className="stat-card">
          <div className="stat-card-header">
            <h3>Total Projects</h3>
            <div className="stat-card-icon">📊</div>
          </div>
          <p className="stat-value">{(stats?.newProjectRequests || 0) + (stats?.changeRequests || 0)}</p>
          <div className="stat-card-footer">All Projects</div>
        </div>
        <div className="stat-card">
          <div className="stat-card-header">
            <h3>New Project Requests</h3>
            <div className="stat-card-icon">📝</div>
          </div>
          <p className="stat-value">{stats?.newProjectRequests || 0}</p>
          <div className="stat-card-footer">Active Requests</div>
        </div>
        <div className="stat-card">
          <div className="stat-card-header">
            <h3>Change Requests</h3>
            <div className="stat-card-icon">🔄</div>
          </div>
          <p className="stat-value">{stats?.changeRequests || 0}</p>
          <div className="stat-card-footer">Pending Changes</div>
        </div>
      </div>

      <div className="tables-section">
        <div className="table-container">
          <h2>New Project Requests</h2>
          <table>
            <thead>
              <tr>
                <th>Project ID</th>
                <th>Project Name</th>
                <th>Department</th>
                <th>Status</th>
                {/* <th>Email Approvals</th> */}
                <th>Logged By</th>
                <th>Date</th>
              </tr>
            </thead>
            <tbody>
              {stats?.newProjectRequestsList?.map((project) => (
                <tr key={project.id}>
                  <td>{project.projectId}</td>
                  <td>{project.projectName}</td>
                  <td>{project.department}</td>
                  <td><span className={`status-badge ${project.status.toLowerCase()}`}>{project.status}</span></td>
               
                  <td>{project.loggedByName || project.loggedBy}</td>
                  <td>{new Date(project.createdAt).toLocaleDateString()}</td>
                </tr>
              ))}
              {(!stats?.newProjectRequestsList || stats.newProjectRequestsList.length === 0) && (
                <tr>
                  <td colSpan="7">
                    <EmptyState
                      icon="📋"
                      title="No Projects"
                      message="No project requests found. Start by logging a new project request."
                    />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        <div className="table-container">
          <h2>Change Requests</h2>
          <table>
            <thead>
              <tr>
                <th>Change Request ID</th>
                <th>Project ID</th>
                <th>Requested Feature</th>
                <th>Impact Level</th>
                <th>Status</th>
                <th>Email Approvals</th>
                <th>Logged By</th>
                <th>Date</th>
                <th>Status Updated</th>
              </tr>
            </thead>
            <tbody>
              {stats?.changeRequestsList?.map((cr) => (
                <tr key={cr.id}>
                  <td>{cr.changeRequestId || `CR-${cr.id}`}</td>
                  <td>{cr.projectProjectId}</td>
                  <td>{cr.requestedFeature}</td>
                  <td>{cr.impactLevel}</td>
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
                  <td>{cr.loggedByName || cr.loggedBy}</td>
                  <td>{new Date(cr.createdAt).toLocaleDateString()}</td>
                  <td>{cr.statusUpdatedAt ? new Date(cr.statusUpdatedAt).toLocaleString() : '-'}</td>
                </tr>
              ))}
              {(!stats?.changeRequestsList || stats.changeRequestsList.length === 0) && (
                <tr>
                  <td colSpan="9">
                    <EmptyState
                      icon="🔄"
                      title="No Change Requests"
                      message="No change requests found. Start by logging a new change request."
                    />
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      <div className="charts-section">
        <div className="chart-container">
          <h2>Projects by Status</h2>
          <div className="chart-wrapper">
            {stats?.projectsByStatusMap && Object.keys(stats.projectsByStatusMap).length > 0 ? (
              <Pie data={statusData} options={chartOptions} />
            ) : (
              <div className="no-data">No data available</div>
            )}
          </div>
        </div>

        <div className="chart-container">
          <h2>Projects by Department</h2>
          <div className="chart-wrapper">
            {stats?.projectsByDepartmentMap && Object.keys(stats.projectsByDepartmentMap).length > 0 ? (
              <Bar data={departmentData} options={barOptions} />
            ) : (
              <div className="no-data">No data available</div>
            )}
          </div>
        </div>

        <div className="chart-container">
          <h2>Projects by Priority</h2>
          <div className="chart-wrapper">
            {stats?.projectsByPriorityMap && Object.keys(stats.projectsByPriorityMap).length > 0 ? (
              <Bar data={priorityData} options={barOptions} />
            ) : (
              <div className="no-data">No data available</div>
            )}
          </div>
        </div>
      </div>

      {showProjectModal && (
        <ProjectModal
          onClose={() => setShowProjectModal(false)}
          onSuccess={handleProjectCreated}
        />
      )}

      {showChangeRequestModal && (
        <ChangeRequestModal
          onClose={() => setShowChangeRequestModal(false)}
          onSuccess={handleChangeRequestCreated}
        />
      )}

      {showSuccessModal && (successProjectId || successChangeRequestId) && (
        <SuccessModal
          projectId={successProjectId || successChangeRequestId}
          onClose={() => {
            setShowSuccessModal(false)
            setSuccessProjectId(null)
            setSuccessChangeRequestId(null)
          }}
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

      {/* Floating Action Button */}
      <div className="fab-container">
        {showFabDropdown && (
          <div className="fab-dropdown">
            <button 
              className="fab-dropdown-item"
              onClick={handleLogProject}
            >
              <span className="fab-icon">📝</span>
              <span>Log New Project</span>
            </button>
            <button 
              className="fab-dropdown-item"
              onClick={handleLogChangeRequest}
            >
              <span className="fab-icon">🔄</span>
              <span>Log Change Request</span>
            </button>
          </div>
        )}
        <button 
          className="fab-button"
          onClick={handleFabClick}
          aria-label="Add new item"
        >
          <span className={`fab-plus ${showFabDropdown ? 'rotate' : ''}`}>+</span>
        </button>
      </div>
    </div>
  )
}

export default Dashboard
