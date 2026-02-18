import { useState, useEffect } from 'react'
import { Outlet, Link, useNavigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import ProjectDetailsModal from './ProjectDetailsModal'
import NotificationModal from './NotificationModal'
import RefreshButton from './RefreshButton'
import Spinner from './Spinner'
import api from '../services/api'
import './Layout.css'

const Layout = () => {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const isAdmin = user?.role === 'ADMIN'
  const isReviewer = user?.role === 'REVIEWER' || isAdmin
  const [logoutLoading, setLogoutLoading] = useState(false)
  const [showProfileDropdown, setShowProfileDropdown] = useState(false)
  const [currentDate, setCurrentDate] = useState(new Date())
  const [searchQuery, setSearchQuery] = useState('')
  const [showProjectModal, setShowProjectModal] = useState(false)
  const [searchedProjectId, setSearchedProjectId] = useState('')
  const [hasPendingApprovals, setHasPendingApprovals] = useState(false)
  const [notifications, setNotifications] = useState([])
  const [unreadCount, setUnreadCount] = useState(0)
  const [showNotificationModal, setShowNotificationModal] = useState(false)
  const [notificationsLoading, setNotificationsLoading] = useState(false)

  useEffect(() => {
    const timer = setInterval(() => {
      setCurrentDate(new Date())
    }, 1000)

    return () => clearInterval(timer)
  }, [])

  useEffect(() => {
    fetchNotifications()
  }, [])

  const fetchNotifications = async () => {
    if (notificationsLoading) return
    
    setNotificationsLoading(true)
    try {
      const [notificationsRes, countRes] = await Promise.all([
        api.get('/api/notifications'),
        api.get('/api/notifications/unread-count')
      ])
      setNotifications(notificationsRes.data)
      setUnreadCount(countRes.data)
    } catch (error) {
      setNotifications([])
      setUnreadCount(0)
    } finally {
      setNotificationsLoading(false)
    }
  }

  const handleMarkAsRead = (notificationId) => {
    setNotifications(prev => 
      prev.map(n => n.id === notificationId ? { ...n, isRead: true } : n)
    )
    setUnreadCount(prev => Math.max(0, prev - 1))
  }

  const handleRefresh = async () => {
    // Trigger refresh in the current page component
    window.dispatchEvent(new Event('refresh-dashboard'))
    // Small delay to allow event to propagate
    await new Promise(resolve => setTimeout(resolve, 100))
  }

  // Check for pending approvals to show/hide Approvals link
  useEffect(() => {
    const checkPendingApprovals = async () => {
      if (!isReviewer) {
        setHasPendingApprovals(false)
        return
      }

      try {
        const response = await api.get('/api/approvals/pending')
        const approvals = response.data || []
        setHasPendingApprovals(approvals.length > 0)
      } catch (error) {
        // If error, hide the link (safer to hide than show incorrectly)
        setHasPendingApprovals(false)
      }
    }

    checkPendingApprovals()
    // Re-check every 30 seconds to update dynamically
    const interval = setInterval(checkPendingApprovals, 30000)
    return () => clearInterval(interval)
  }, [isReviewer])

  const formatDate = (date) => {
    const options = { 
      weekday: 'long', 
      year: 'numeric', 
      month: 'long', 
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit'
    }
    return date.toLocaleDateString('en-US', options)
  }

  const handleLogout = () => {
    setLogoutLoading(true)
    setShowProfileDropdown(false)
    setTimeout(() => {
      logout()
      navigate('/login')
    }, 300)
  }

  const isActive = (path) => location.pathname === path

  const handleSearch = async (e) => {
    e.preventDefault()
    const query = searchQuery.trim()
    if (!query) return
    
    // Check if it's a change request ID (starts with "CH" followed by 6 digits)
    const changeRequestIdPattern = /^CH\d{6}$/i
    if (changeRequestIdPattern.test(query)) {
      try {
        // Fetch the change request to get its associated project
        const response = await api.get(`/api/change-requests/search/${query.toUpperCase()}`)
        const changeRequest = response.data
        if (changeRequest && changeRequest.projectId) {
          // Navigate to project details page with the change request's project
          navigate(`/project/${changeRequest.projectProjectId || changeRequest.projectId}`)
        } else {
          // If no project found, show error
          alert('Change request found but associated project not found')
        }
      } catch (error) {
        // If change request not found, try as project ID
        navigate(`/project/${query}`)
      }
    } else {
      // Assume it's a project ID
      navigate(`/project/${query}`)
    }
    setSearchQuery('')
  }

  const handleSearchChange = (e) => {
    setSearchQuery(e.target.value)
  }

  useEffect(() => {
    const handleClickOutside = (event) => {
      if (showProfileDropdown && !event.target.closest('.profile-container')) {
        setShowProfileDropdown(false)
      }
    }

    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [showProfileDropdown])

  return (
    <div className="layout">
      <aside className="sidebar">
        <div className="sidebar-header">
          <img src={`${import.meta.env.BASE_URL}Images/logo.png`} alt="FNB Logo" className="sidebar-logo" />
          <h2>FNB Project Tracking</h2>
        </div>
        <nav className="sidebar-nav">
          <Link 
            to="/dashboard" 
            className={`nav-item ${isActive('/dashboard') ? 'active' : ''}`}
          >
            <span className="nav-icon">📊</span>
            <span>Dashboard</span>
          </Link>
          <Link 
            to="/log-project" 
            className={`nav-item ${isActive('/log-project') ? 'active' : ''}`}
          >
            <span className="nav-icon">📝</span>
            <span>Log Project</span>
          </Link>
          {isAdmin && (
            <Link 
              to="/projects" 
              className={`nav-item ${isActive('/projects') ? 'active' : ''}`}
            >
              <span className="nav-icon">📁</span>
              <span>Projects</span>
            </Link>
          )}
          {isAdmin && (
            <Link 
              to="/users" 
              className={`nav-item ${isActive('/users') ? 'active' : ''}`}
            >
              <span className="nav-icon">👥</span>
              <span>Users</span>
            </Link>
          )}
          {isReviewer && hasPendingApprovals && (
            <Link 
              to="/approvals" 
              className={`nav-item ${isActive('/approvals') ? 'active' : ''}`}
            >
              <span className="nav-icon">✅</span>
              <span>Approvals</span>
            </Link>
          )}
          <Link 
            to="/reports" 
            className={`nav-item ${isActive('/reports') ? 'active' : ''}`}
          >
            <span className="nav-icon">📈</span>
            <span>Reports</span>
          </Link>
          {isAdmin && (
            <Link 
              to="/logs" 
              className={`nav-item ${isActive('/logs') ? 'active' : ''}`}
            >
              <span className="nav-icon">📋</span>
              <span>Logs</span>
            </Link>
          )}
        </nav>
      </aside>
      <main className="main-content">
        <header className="top-header">
          <div className="date-display">
            <span className="date-icon">📅</span>
            <span className="date-text">{formatDate(currentDate)}</span>
          </div>
          <form className="header-search-form" onSubmit={handleSearch}>
            <input
              type="text"
              className="header-search-input"
              placeholder="Search by Project ID or Change Request ID (e.g., CH926031)..."
              value={searchQuery}
              onChange={handleSearchChange}
            />
            <button type="submit" className="header-search-button" title="Search project">
              🔍
            </button>
          </form>
          <div className="header-actions">
            <button
              className="notification-bell-button"
              onClick={() => {
                fetchNotifications()
                setShowNotificationModal(true)
              }}
              title="View notifications"
            >
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"></path>
                <path d="M13.73 21a2 2 0 0 1-3.46 0"></path>
              </svg>
              {unreadCount > 0 && (
                <span className="notification-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>
              )}
            </button>
            <RefreshButton onRefresh={handleRefresh} />
          </div>
          <div className="profile-container">
            <div 
              className="profile-section" 
              onClick={() => setShowProfileDropdown(!showProfileDropdown)}
            >
              <span className="profile-fnumber-clickable" title={user?.fNumber || 'N/A'}>
                {user?.displayName || user?.commonName || user?.fNumber || 'N/A'}
              </span>
            </div>
            {showProfileDropdown && (
              <div className="profile-dropdown">
                <div className="dropdown-header">
                  <span className="dropdown-name">{user?.displayName || user?.commonName || user?.fNumber || 'N/A'}</span>
                  <span className="dropdown-fnumber" style={{ fontSize: '0.85rem', color: '#666', marginTop: '0.25rem' }}>
                    {user?.fNumber || 'N/A'}
                  </span>
                  <span className="dropdown-role">{user?.role === 'ADMIN' ? 'Administrator' : 'User'}</span>
                </div>
                <div className="dropdown-divider"></div>
                <button 
                  className="dropdown-logout-btn" 
                  onClick={handleLogout} 
                  disabled={logoutLoading}
                >
                  {logoutLoading ? (
                    <>
                      <Spinner size="small" /> <span>Logging out...</span>
                    </>
                  ) : (
                    <>
                      <span className="logout-icon">🚪</span>
                      <span>Logout</span>
                    </>
                  )}
                </button>
              </div>
            )}
          </div>
        </header>
        <div className="content-wrapper">
          <Outlet />
        </div>
      </main>

      {showProjectModal && (
        <ProjectDetailsModal
          projectId={searchedProjectId}
          onClose={() => {
            setShowProjectModal(false)
            setSearchQuery('')
            setSearchedProjectId('')
          }}
        />
      )}

      {showNotificationModal && (
        <NotificationModal
          notifications={notifications.filter(n => !n.isRead)}
          onClose={() => {
            setShowNotificationModal(false)
            fetchNotifications()
          }}
          onMarkAsRead={handleMarkAsRead}
        />
      )}
    </div>
  )
}

export default Layout
