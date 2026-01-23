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
  const [twoFAToken, setTwoFAToken] = useState('')
  const { login } = useAuth()

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    setShowSuspendedModal(false)
    try {
      const result = await login(username, password)
      if (result.success) {
        if (result.requires2FA) {
          setTwoFAToken(result.token)
          setShow2FAModal(true)
        }
        // If no 2FA required, navigate happens in AuthContext
      } else {
        // During login, we should NEVER show suspended modal
        // Suspended accounts are only detected during 2FA verification
        // If login fails, it's always wrong credentials
        setShowWrongCredentialsModal(true)
      }
    } finally {
      setLoading(false)
    }
  }

  const handle2FACancel = () => {
    setShow2FAModal(false)
    setTwoFAToken('')
    setUsername('')
    setPassword('')
    setError('')
  }

  const currentYear = new Date().getFullYear()

  return (
    <div className="login-container">
      <div className="login-left">
      </div>
      <div className="login-divider"></div>
      <div className="login-right">
        <div className="login-card">
          <img src="/Images/images.png" alt="FNB Logo" className="login-card-image" />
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

      {show2FAModal && (
        <TwoFAModal
          token={twoFAToken}
          onClose={() => {
            setShow2FAModal(false)
            setTwoFAToken('')
          }}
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
