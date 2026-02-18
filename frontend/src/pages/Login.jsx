import { useState } from 'react'
import { useAuth } from '../context/AuthContext'
import Spinner from '../components/Spinner'
import SuspendedAccountModal from '../components/SuspendedAccountModal'
import WrongCredentialsModal from '../components/WrongCredentialsModal'
import TwoFAModal from '../components/TwoFAModal'
import './Login.css'

const Login = () => {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [showSuspendedModal, setShowSuspendedModal] = useState(false)
  const [showWrongCredentialsModal, setShowWrongCredentialsModal] = useState(false)
  const [show2FAModal, setShow2FAModal] = useState(false)
  const [twoFAToken, setTwoFAToken] = useState(null)
  const { login } = useAuth()

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    setShowSuspendedModal(false)
    setShowWrongCredentialsModal(false)
    setShow2FAModal(false)
    try {
      const result = await login(username, password)
      if (result.success) {
        // Navigation happens in AuthContext
      } else if (result.requires2FA) {
        // Show 2FA modal for verification
        setTwoFAToken(result.token)
        setShow2FAModal(true)
      } else {
        // Check if account is suspended
        if (result.suspended) {
          setShowSuspendedModal(true)
        } else {
          // Wrong credentials
          setShowWrongCredentialsModal(true)
        }
      }
    } finally {
      setLoading(false)
    }
  }

  const handle2FAClose = () => {
    setShow2FAModal(false)
    setTwoFAToken(null)
    // Navigation is handled by TwoFAModal component
  }

  const handle2FACancel = () => {
    setShow2FAModal(false)
    setTwoFAToken(null)
    setUsername('')
    setPassword('')
  }

  const currentYear = new Date().getFullYear()

  return (
    <div className="login-container">
      <div className="login-left">
      </div>
      <div className="login-divider"></div>
      <div className="login-right">
        <div className="login-card">
          <img src={`${import.meta.env.BASE_URL}Images/images.png`} alt="FNB Logo" className="login-card-image" />
          <h1>Welcome Back</h1>
          
          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label>F-Number</label>
              <input
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="Enter your F-Number"
                required
              />
            </div>
            <div className="form-group">
              <label>Password</label>
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter your password"
                required
              />
            </div>
            {error && <div className="error-message">{error}</div>}
            <button type="submit" className="login-button" disabled={loading}>
              {loading ? (
                <>
                  <Spinner size="small" /> Logging in...
                </>
              ) : (
                'Login'
              )}
            </button>
          </form>
        </div>
      </div>

      {showSuspendedModal && (
        <SuspendedAccountModal
          onClose={() => {
            setShowSuspendedModal(false)
            setUsername('')
            setPassword('')
          }}
        />
      )}

      {showWrongCredentialsModal && (
        <WrongCredentialsModal
          onClose={() => {
            setShowWrongCredentialsModal(false)
            setUsername('')
            setPassword('')
            setError('')
          }}
        />
      )}

      {show2FAModal && twoFAToken && (
        <TwoFAModal
          token={twoFAToken}
          onClose={handle2FAClose}
          onCancel={handle2FACancel}
        />
      )}

      <footer className="login-footer">
        <div className="login-footer-line"></div>
        <p className="login-footer-text">
          FNB Project Management System {currentYear}. All Rights Reserved
        </p>
      </footer>
    </div>
  )
}

export default Login
