import { useState, useEffect, useRef } from 'react'
import { useAuth } from '../context/AuthContext'
import { useNavigate } from 'react-router-dom'
import Spinner from './Spinner'
import './Modal.css'
import './TwoFAModal.css'

const TwoFAModal = ({ token, onClose, onCancel }) => {
  const { verify2FA } = useAuth()
  const navigate = useNavigate()
  const [error, setError] = useState('')
  const [verifying, setVerifying] = useState(false)
  const [timeElapsed, setTimeElapsed] = useState(0)
  const [isTimeout, setIsTimeout] = useState(false)
  const [isSuspended, setIsSuspended] = useState(false)
  const pollIntervalRef = useRef(null)
  const timerIntervalRef = useRef(null)
  const startTimeRef = useRef(Date.now())

  // Format time as MM:SS
  const formatTime = (seconds) => {
    const mins = Math.floor(seconds / 60)
    const secs = seconds % 60
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`
  }

  // Countdown timer
  useEffect(() => {
    if (!token || isTimeout) return

    timerIntervalRef.current = setInterval(() => {
      const elapsed = Math.floor((Date.now() - startTimeRef.current) / 1000)
      setTimeElapsed(elapsed)

      // If 60 seconds (1 minute) elapsed, stop polling and show timeout message
      if (elapsed >= 60) {
        setIsTimeout(true)
        setError('Authentication request has expired. The 2FA verification window has closed. Please try logging in again.')
        if (pollIntervalRef.current) {
          clearInterval(pollIntervalRef.current)
          pollIntervalRef.current = null
        }
        if (timerIntervalRef.current) {
          clearInterval(timerIntervalRef.current)
          timerIntervalRef.current = null
        }
      }
    }, 1000) // Update every second

    return () => {
      if (timerIntervalRef.current) {
        clearInterval(timerIntervalRef.current)
      }
    }
  }, [token, isTimeout])

  // Auto-poll for 2FA verification - starts immediately and continues polling
  useEffect(() => {
    if (!token || isTimeout) return

    // Check status function - with delay on first call to allow 2FA request to be processed
    const checkStatus = async (isFirstCall = false) => {
      try {
        // On first call, add a small delay to allow LDAP to process the 2FA request
        if (isFirstCall) {
          await new Promise(resolve => setTimeout(resolve, 1000)) // Wait 1 second before first check
        }
        
        const result = await verify2FA(token)
        
        // If authentication succeeded, immediately close modal and navigate
        if (result.success) {
          // Clear all intervals immediately
          if (pollIntervalRef.current) {
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          }
          if (timerIntervalRef.current) {
            clearInterval(timerIntervalRef.current)
            timerIntervalRef.current = null
          }
          // Close modal and navigate to dashboard
          onClose()
          navigate('/dashboard')
          return true // Indicate success
        }
        
        // Handle account suspended
        if (result.suspended) {
          if (pollIntervalRef.current) {
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          }
          if (timerIntervalRef.current) {
            clearInterval(timerIntervalRef.current)
            timerIntervalRef.current = null
          }
          setIsSuspended(true)
          setError('Account suspended')
          return true // Stop polling
        }
        
        // Handle errors (but continue polling if it's a pending state)
        if (result.error && !result.error.includes('Pending') && !result.error.includes('pending')) {
          if (pollIntervalRef.current) {
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          }
          
          // Check if it's an ALREADY_CONSUMED error - this means user needs to log in again
          if (result.error.includes('already been consumed') || result.error.includes('ALREADY_CONSUMED')) {
            setError(result.error + ' Closing this window in 3 seconds...')
            // Clear intervals
            if (pollIntervalRef.current) {
              clearInterval(pollIntervalRef.current)
              pollIntervalRef.current = null
            }
            if (timerIntervalRef.current) {
              clearInterval(timerIntervalRef.current)
              timerIntervalRef.current = null
            }
            // Close modal after showing message
            setTimeout(() => {
              onCancel() // Close modal and return to login
            }, 3000) // Show message for 3 seconds then close
            return true // Stop polling
          }
          
          setError(result.error)
          return true // Stop polling
        }
        
        return false // Continue polling
      } catch (err) {
        console.error('Error in checkStatus:', err)
        console.error('Error response:', err.response)
        console.error('Error status:', err.response?.status)
        console.error('Error message:', err.response?.data?.message)
        
        // If it's a 400 error, it means 2FA failed - stop polling and show error
        if (err.response?.status === 400) {
          const errorMessage = err.response?.data?.message || err.response?.data?.error || '2FA verification failed'
          console.error('2FA verification returned 400:', errorMessage)
          console.error('Full error response:', err.response?.data)
          
          // Check if it's an ALREADY_CONSUMED error - this means user needs to log in again
          if (errorMessage.includes('already been consumed') || errorMessage.includes('ALREADY_CONSUMED')) {
            setError(errorMessage + ' Closing this window in 3 seconds...')
            // Clear intervals
            if (pollIntervalRef.current) {
              clearInterval(pollIntervalRef.current)
              pollIntervalRef.current = null
            }
            if (timerIntervalRef.current) {
              clearInterval(timerIntervalRef.current)
              timerIntervalRef.current = null
            }
            // Close modal after showing message
            setTimeout(() => {
              onCancel() // Close modal and return to login
            }, 3000) // Show message for 3 seconds then close
          } else {
            setError(errorMessage)
          }
          
          if (pollIntervalRef.current) {
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          }
          return true // Stop polling
        }
        
        // Continue polling on other errors unless it's a timeout
        if (timeElapsed >= 60) {
          if (pollIntervalRef.current) {
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          }
          return true // Stop polling
        }
        return false // Continue polling
      }
    }

    // First check with delay, then continue polling
    checkStatus(true).then(shouldStop => {
      if (shouldStop) return
      
      // Continue polling every 3 seconds (increased from 2 to reduce load)
      pollIntervalRef.current = setInterval(async () => {
        const shouldStop = await checkStatus(false)
        if (shouldStop && pollIntervalRef.current) {
          clearInterval(pollIntervalRef.current)
          pollIntervalRef.current = null
        }
      }, 3000) // Poll every 3 seconds
    })

    return () => {
      if (pollIntervalRef.current) {
        clearInterval(pollIntervalRef.current)
        pollIntervalRef.current = null
      }
    }
  }, [token, verify2FA, navigate, onClose, isTimeout, timeElapsed])

  const handleManualVerify = async () => {
    if (isTimeout) {
      setError('Authentication request has expired. Please try logging in again.')
      return
    }

    setVerifying(true)
    setError('')
    setIsSuspended(false)
    try {
      const result = await verify2FA(token)
      
      // If authentication succeeded, immediately close modal and navigate
      if (result.success) {
        // Clear all intervals immediately
        if (pollIntervalRef.current) {
          clearInterval(pollIntervalRef.current)
          pollIntervalRef.current = null
        }
        if (timerIntervalRef.current) {
          clearInterval(timerIntervalRef.current)
          timerIntervalRef.current = null
        }
        // Close modal and navigate to dashboard
        onClose()
        navigate('/dashboard')
        return // Exit early
      }
      
      // Handle account suspended
      if (result.suspended) {
        if (pollIntervalRef.current) {
          clearInterval(pollIntervalRef.current)
          pollIntervalRef.current = null
        }
        if (timerIntervalRef.current) {
          clearInterval(timerIntervalRef.current)
          timerIntervalRef.current = null
        }
        setIsSuspended(true)
        setError('Account suspended')
      } else {
        // Handle other errors
        if (result.error && !result.error.includes('Pending') && !result.error.includes('pending')) {
          const errorMsg = result.error
          // Check if it's an ALREADY_CONSUMED error
          if (errorMsg.includes('already been consumed') || errorMsg.includes('ALREADY_CONSUMED')) {
            setError(errorMsg + ' Closing this window in 3 seconds...')
            setTimeout(() => {
              onCancel() // Close modal and return to login
            }, 3000)
          } else {
            setError(errorMsg)
          }
        } else {
          setError('2FA verification is still pending. Please approve the request and try again.')
        }
      }
    } catch (err) {
      const errorMessage = err.response?.data?.message || err.response?.data?.error || 'Failed to verify 2FA'
      
      // Check if it's an ALREADY_CONSUMED error
      if (errorMessage.includes('already been consumed') || errorMessage.includes('ALREADY_CONSUMED')) {
        setError(errorMessage + ' Closing this window in 3 seconds...')
        setTimeout(() => {
          onCancel() // Close modal and return to login
        }, 3000)
      } else {
        setError(errorMessage)
      }
    } finally {
      setVerifying(false)
    }
  }

  const handleCancel = () => {
    // Clear all intervals
    if (pollIntervalRef.current) {
      clearInterval(pollIntervalRef.current)
      pollIntervalRef.current = null
    }
    if (timerIntervalRef.current) {
      clearInterval(timerIntervalRef.current)
      timerIntervalRef.current = null
    }
    onCancel()
  }

  const remainingTime = 60 - timeElapsed
  const progressPercentage = (timeElapsed / 60) * 100

  return (
    <div className="modal-overlay" onClick={handleCancel}>
      <div className="modal-content two-fa-modal" onClick={(e) => e.stopPropagation()}>
        <div className="two-fa-modal-header">
          <div className="two-fa-icon-wrapper">
            <div className="two-fa-icon-circle">
              <svg className="two-fa-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect>
                <path d="M7 11V7a5 5 0 0 1 10 0v4"></path>
              </svg>
            </div>
          </div>
          <h2>Two-Factor Authentication</h2>
          <button className="close-button" onClick={handleCancel}>×</button>
        </div>

        <div className="two-fa-modal-body">
          <div className="two-fa-instructions">
            <p className="two-fa-main-message">
              Please approve the authentication request on your registered device
            </p>
            <p className="two-fa-sub-message">
              We're automatically checking for your approval...
            </p>
          </div>

          <div className="two-fa-timer-section">
            <div className="timer-display">
              <div className="timer-circle">
                <svg className="timer-svg" viewBox="0 0 120 120">
                  <circle
                    className="timer-background"
                    cx="60"
                    cy="60"
                    r="54"
                    fill="none"
                    stroke="#e0e0e0"
                    strokeWidth="8"
                  />
                  <circle
                    className="timer-progress"
                    cx="60"
                    cy="60"
                    r="54"
                    fill="none"
                    stroke={remainingTime > 10 ? "#00A8A8" : remainingTime > 5 ? "#ff9800" : "#dc3545"}
                    strokeWidth="8"
                    strokeLinecap="round"
                    strokeDasharray={`${2 * Math.PI * 54}`}
                    strokeDashoffset={`${2 * Math.PI * 54 * (1 - progressPercentage / 100)}`}
                    transform="rotate(-90 60 60)"
                    style={{ transition: 'stroke-dashoffset 0.5s ease' }}
                  />
                </svg>
                <div className="timer-text">
                  <span className="timer-value">{formatTime(timeElapsed)}</span>
                  <span className="timer-label">/ 01:00</span>
                </div>
              </div>
            </div>
          </div>

          <div className="two-fa-status">
            {!isTimeout && (
              <div className="status-loading">
                <Spinner size="small" />
                <span>Waiting for approval...</span>
              </div>
            )}
          </div>

          {error && (
            <div className={`two-fa-error ${isTimeout ? 'timeout-error' : ''} ${isSuspended ? 'suspended-error' : ''}`}>
              <div className="error-icon">{isSuspended ? '🚫' : '⚠️'}</div>
              <p>{error}</p>
            </div>
          )}
        </div>

        <div className="two-fa-modal-footer">
          <button 
            type="button" 
            className="two-fa-button two-fa-button-secondary" 
            onClick={handleCancel}
            disabled={verifying}
          >
            Cancel
          </button>
          <button 
            type="button" 
            className="two-fa-button two-fa-button-primary" 
            onClick={handleManualVerify}
            disabled={verifying || isTimeout}
          >
            {verifying ? (
              <>
                <Spinner size="small" /> Verifying...
              </>
            ) : isTimeout ? (
              'Expired'
            ) : (
              'Check Status'
            )}
          </button>
        </div>
      </div>
    </div>
  )
}

export default TwoFAModal
