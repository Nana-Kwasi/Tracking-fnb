import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import api from '../services/api'
import Spinner from '../components/Spinner'
import './UserDetails.css'

const UserDetails = () => {
  const { userId } = useParams()
  const navigate = useNavigate()
  const [loading, setLoading] = useState(true)
  const [userDetails, setUserDetails] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    if (userId) {
      fetchUserDetails()
    }
  }, [userId])

  const fetchUserDetails = async () => {
    setLoading(true)
    setError('')
    try {
      const response = await api.get(`/api/users/${userId}/details`)
      setUserDetails(response.data)
    } catch (err) {
      console.error('Failed to fetch user details:', err)
      setError('Failed to load user details')
    } finally {
      setLoading(false)
    }
  }

  const formatDate = (dateString) => {
    if (!dateString) return 'N/A'
    return new Date(dateString).toLocaleString()
  }

  const formatDateOnly = (dateString) => {
    if (!dateString) return 'N/A'
    return new Date(dateString).toLocaleDateString()
  }

  if (loading) {
    return (
      <div className="user-details-page">
        <div className="loading-container">
          <Spinner size="large" />
          <p>Loading user details...</p>
        </div>
      </div>
    )
  }

  if (error || !userDetails) {
    return (
      <div className="user-details-page">
        <div className="error-container">
          <p style={{ color: '#d32f2f' }}>{error || 'User not found'}</p>
          <button className="back-button" onClick={() => navigate('/users')}>
            Back to Users
          </button>
        </div>
      </div>
    )
  }

  return (
    <div className="user-details-page">
      <div className="page-header">
        <div className="header-left">
          <button className="back-button-icon" onClick={() => navigate('/users')} title="Back to Users">
            ←
          </button>
          <div>
            <h1>User Details</h1>
            <p className="page-subtitle">
              {userDetails.name || 'N/A'}
            </p>
          </div>
        </div>
      </div>

      <div className="details-container">
        {/* Basic Information Section */}
        <div className="details-section">
          <div className="section-header">
            <h2>Basic Information</h2>
            <div className="section-divider"></div>
          </div>
          <div className="info-grid">
            <div className="info-item">
              <label>Name</label>
              <span>{userDetails.name || 'N/A'}</span>
            </div>
            <div className="info-item">
              <label>Role</label>
              <span className={`role-badge ${userDetails.role?.toLowerCase()}`}>
                {userDetails.role || 'N/A'}
              </span>
            </div>
            <div className="info-item">
              <label>Status</label>
              <span className={`status-badge ${userDetails.isActive ? 'active' : 'inactive'}`}>
                {userDetails.isActive ? 'Active' : 'Inactive'}
              </span>
            </div>
            <div className="info-item">
              <label>Account Created</label>
              <span>{formatDate(userDetails.createdAt)}</span>
            </div>
            <div className="info-item">
              <label>Last Updated</label>
              <span>{formatDate(userDetails.updatedAt)}</span>
            </div>
            <div className="info-item">
              <label>Last Login</label>
              <span>{formatDate(userDetails.lastLogin) || 'Never'}</span>
            </div>
          </div>
        </div>

        {/* Statistics Section */}
        <div className="details-section">
          <div className="section-header">
            <h2>Statistics</h2>
            <div className="section-divider"></div>
          </div>
          <div className="stats-grid">
            <div className="stat-card">
              <div className="stat-card-header">
                <h3>Total Projects</h3>
                <div className="stat-card-icon">📊</div>
              </div>
              <p className="stat-value">{userDetails.totalProjects || 0}</p>
              <div className="stat-card-footer">All Projects</div>
            </div>
            <div className="stat-card">
              <div className="stat-card-header">
                <h3>Total Change Requests</h3>
                <div className="stat-card-icon">🔄</div>
              </div>
              <p className="stat-value">{userDetails.totalChangeRequests || 0}</p>
              <div className="stat-card-footer">All Change Requests</div>
            </div>
            <div className="stat-card">
              <div className="stat-card-header">
                <h3>Total Activities</h3>
                <div className="stat-card-icon">📝</div>
              </div>
              <p className="stat-value">{userDetails.totalActivities || 0}</p>
              <div className="stat-card-footer">All Activities</div>
            </div>
          </div>
        </div>

        {/* Last Project Section */}
        {userDetails.lastProject && (
          <div className="details-section">
            <div className="section-header">
              <h2>Last Project Logged</h2>
              <div className="section-divider"></div>
            </div>
            <div className="project-card">
              <div className="project-header">
                <div>
                  <span className="project-id">{userDetails.lastProject.projectId}</span>
                  <span className="project-name">{userDetails.lastProject.projectName || 'N/A'}</span>
                </div>
                <span className={`status-badge ${userDetails.lastProject.status?.toLowerCase()}`}>
                  {userDetails.lastProject.status}
                </span>
              </div>
              <div className="project-info-grid">
                <div className="project-info-item">
                  <label>Department</label>
                  <span>{userDetails.lastProject.department || 'N/A'}</span>
                </div>
                <div className="project-info-item">
                  <label>Branch</label>
                  <span>{userDetails.lastProject.branch || 'N/A'}</span>
                </div>
                <div className="project-info-item">
                  <label>Priority</label>
                  <span>{userDetails.lastProject.priorityLevel || 'N/A'}</span>
                </div>
                <div className="project-info-item">
                  <label>Date Logged</label>
                  <span>{formatDate(userDetails.lastProject.createdAt)}</span>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Last Change Request Section */}
        {userDetails.lastChangeRequest && (
          <div className="details-section">
            <div className="section-header">
              <h2>Last Change Request Logged</h2>
              <div className="section-divider"></div>
            </div>
            <div className="project-card">
              <div className="project-header">
                <div>
                  <span className="project-id">{userDetails.lastChangeRequest.changeRequestId}</span>
                  <span className="project-name">Project: {userDetails.lastChangeRequest.projectProjectId || 'N/A'}</span>
                </div>
                <span className={`status-badge ${userDetails.lastChangeRequest.status?.toLowerCase()}`}>
                  {userDetails.lastChangeRequest.status}
                </span>
              </div>
              <div className="project-info-grid">
                <div className="project-info-item full-width">
                  <label>Requested Feature</label>
                  <span>{userDetails.lastChangeRequest.requestedFeature || 'N/A'}</span>
                </div>
                <div className="project-info-item">
                  <label>Impact Level</label>
                  <span>{userDetails.lastChangeRequest.impactLevel || 'N/A'}</span>
                </div>
                <div className="project-info-item">
                  <label>Date Logged</label>
                  <span>{formatDate(userDetails.lastChangeRequest.createdAt)}</span>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Recent Projects Section */}
        {userDetails.recentProjects && userDetails.recentProjects.length > 0 && (
          <div className="details-section">
            <div className="section-header">
              <h2>Recent Projects (Last 5)</h2>
              <div className="section-divider"></div>
            </div>
            <div className="table-wrapper">
              <table>
                <thead>
                  <tr>
                    <th>Project ID</th>
                    <th>Project Name</th>
                    <th>Status</th>
                    <th>Priority</th>
                    <th>Date Logged</th>
                  </tr>
                </thead>
                <tbody>
                  {userDetails.recentProjects.map((project) => (
                    <tr key={project.id}>
                      <td>{project.projectId}</td>
                      <td>{project.projectName || 'N/A'}</td>
                      <td>
                        <span className={`status-badge ${project.status?.toLowerCase()}`}>
                          {project.status}
                        </span>
                      </td>
                      <td>{project.priorityLevel || 'N/A'}</td>
                      <td>{formatDateOnly(project.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* Recent Change Requests Section */}
        {userDetails.recentChangeRequests && userDetails.recentChangeRequests.length > 0 && (
          <div className="details-section">
            <div className="section-header">
              <h2>Recent Change Requests (Last 5)</h2>
              <div className="section-divider"></div>
            </div>
            <div className="table-wrapper">
              <table>
                <thead>
                  <tr>
                    <th>Change Request ID</th>
                    <th>Project ID</th>
                    <th>Feature</th>
                    <th>Status</th>
                    <th>Date Logged</th>
                  </tr>
                </thead>
                <tbody>
                  {userDetails.recentChangeRequests.map((cr) => (
                    <tr key={cr.id}>
                      <td>{cr.changeRequestId || 'N/A'}</td>
                      <td>{cr.projectProjectId || 'N/A'}</td>
                      <td className="truncate-text">{(cr.requestedFeature || 'N/A').substring(0, 60)}</td>
                      <td>
                        <span className={`status-badge ${cr.status?.toLowerCase()}`}>
                          {cr.status}
                        </span>
                      </td>
                      <td>{formatDateOnly(cr.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* Recent Activities Section */}
        {userDetails.recentActivities && userDetails.recentActivities.length > 0 && (
          <div className="details-section">
            <div className="section-header">
              <h2>Recent Activities (Last 10)</h2>
              <div className="section-divider"></div>
            </div>
            <div className="activities-list">
              {userDetails.recentActivities.map((activity, index) => (
                <div key={index} className="activity-item">
                  <div className="activity-main">
                    <div className="activity-type-badge">{activity.actionType || 'N/A'}</div>
                    <div className="activity-info">
                      <div className="activity-description">{activity.description || 'N/A'}</div>
                      <div className="activity-meta">
                        <span className="activity-entity">{activity.entityType || 'N/A'}</span>
                        {activity.ipAddress && (
                          <>
                            <span className="activity-separator">•</span>
                            <span className="activity-ip">IP: {activity.ipAddress}</span>
                          </>
                        )}
                      </div>
                    </div>
                  </div>
                  <div className="activity-date">{formatDate(activity.createdAt)}</div>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Last Activity Section */}
        {userDetails.lastActivity && (
          <div className="details-section">
            <div className="section-header">
              <h2>Last Activity</h2>
              <div className="section-divider"></div>
            </div>
            <div className="info-item">
              <label>Last Activity Time</label>
              <span>{formatDate(userDetails.lastActivity)}</span>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}

export default UserDetails

