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

  // Countdown timer - runs for full 60 seconds
  useEffect(() => {
    if (!token) return
    
    // Reset start time when token changes
    startTimeRef.current = Date.now()
    setTimeElapsed(0)
    setIsTimeout(false)

    timerIntervalRef.current = setInterval(() => {
      const elapsed = Math.floor((Date.now() - startTimeRef.current) / 1000)
      setTimeElapsed(elapsed)

      // If 60 seconds (1 minute) elapsed, stop polling and show timeout message
      if (elapsed >= 60) {
        console.log('[2FA] Timer reached 60 seconds - setting timeout')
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
        timerIntervalRef.current = null
      }
    }
  }, [token]) // Only depend on token - don't re-run when isTimeout changes

  // Auto-poll for 2FA verification - waits 15 seconds before first check to give user time to approve
  useEffect(() => {
    if (!token) return
    
    // Don't start polling if already timed out
    if (isTimeout) {
      console.log('[2FA] Already timed out, not starting polling')
      return
    }

    let pollCount = 0
    const maxPolls = 9 // Poll 9 times after initial delay (15s + 9*5s = 60s total)

    // Check status function
    const checkStatus = async () => {
      // Don't check if timeout already reached
      const currentElapsed = Math.floor((Date.now() - startTimeRef.current) / 1000)
      if (isTimeout || currentElapsed >= 60) {
        return true
      }

      pollCount++
      console.log(`[2FA] Poll attempt ${pollCount} at ${currentElapsed}s`)

      try {
        const result = await verify2FA(token)
        console.log(`[2FA] Poll ${pollCount} result:`, result)
        
        // If authentication succeeded, immediately close modal and navigate
        if (result.success) {
          console.log('[2FA] Authentication successful!')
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
          console.log('[2FA] Account suspended')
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
        
        // Handle errors - but continue polling for full 60 seconds
        // Only stop on success, suspended, or timeout
        if (result.error) {
          const isConsumedError = result.error.includes('already been consumed') || 
                                 result.error.includes('ALREADY_CONSUMED') ||
                                 result.error.includes('expired')
          
          // Log the error but continue polling - user might approve later
          if (isConsumedError) {
            console.log(`[2FA] Consumed/expired error on attempt ${pollCount} - continuing to poll (user may approve later)`)
            // Don't show error message yet - wait for timeout
            setError('')
          } else if (result.error.includes('Pending') || result.error.includes('pending')) {
            console.log(`[2FA] Still pending (attempt ${pollCount})`)
            setError('')
          } else {
            // Other errors - log but continue
            console.log(`[2FA] Error on attempt ${pollCount}:`, result.error)
            setError('')
          }
        }
        
        return false // Continue polling - only stop on success, suspended, or timeout
      } catch (err) {
        console.error(`[2FA] Exception on poll ${pollCount}:`, err)
        console.error('Error response:', err.response?.data)
        
        if (err.response?.status === 400) {
          const errorMessage = err.response?.data?.message || err.response?.data?.error || '2FA verification failed'
          const isConsumedError = errorMessage.includes('already been consumed') || 
                                 errorMessage.includes('ALREADY_CONSUMED') ||
                                 errorMessage.includes('expired')
          
          // Log error but continue polling - don't stop on consumed errors
          // The user might approve later, and we want to wait the full 60 seconds
          if (isConsumedError) {
            console.log(`[2FA] Consumed/expired error on attempt ${pollCount} - continuing to poll`)
          } else {
            console.log(`[2FA] 400 error on attempt ${pollCount}, continuing...`)
          }
          setError('') // Clear error message, keep polling
        }
        
        // Continue polling - only timeout will stop us
        return false
      }
    }

    // Wait 5 seconds before first check to give user time to approve
    // Then poll every 5 seconds until timeout (60 seconds total)
    console.log('[2FA] Starting polling - will check after 5 seconds')
    const initialDelay = setTimeout(() => {
      console.log('[2FA] Initial delay complete, starting first check')
      checkStatus().then(shouldStop => {
        // Only stop if we got success or suspended (fatal errors)
        if (shouldStop) {
          console.log('[2FA] Stopping after first check (success or fatal error)')
          return
        }
        
        console.log('[2FA] Setting up polling interval (every 5 seconds)')
        // Continue polling every 5 seconds until timeout
        pollIntervalRef.current = setInterval(async () => {
          const currentElapsed = Math.floor((Date.now() - startTimeRef.current) / 1000)
          
          // Check timeout first - stop if 60 seconds elapsed
          if (isTimeout || currentElapsed >= 60) {
            console.log(`[2FA] Timeout reached (${currentElapsed}s), stopping poll`)
            if (pollIntervalRef.current) {
              clearInterval(pollIntervalRef.current)
              pollIntervalRef.current = null
            }
            return
          }
          
          const shouldStop = await checkStatus()
          // Only stop on success or suspended - continue polling on all errors including "consumed"
          if (shouldStop && pollIntervalRef.current) {
            console.log('[2FA] Stopping poll interval (success or suspended)')
            clearInterval(pollIntervalRef.current)
            pollIntervalRef.current = null
          } else {
            console.log(`[2FA] Continuing to poll (attempt ${pollCount}, ${currentElapsed}s elapsed, ${60 - currentElapsed}s remaining)`)
          }
        }, 5000)
      })
    }, 5000) // Wait 5 seconds before first check

    return () => {
      console.log('[2FA] Cleaning up polling')
      clearTimeout(initialDelay)
      if (pollIntervalRef.current) {
        clearInterval(pollIntervalRef.current)
        pollIntervalRef.current = null
      }
    }
  }, [token, verify2FA, navigate, onClose]) // Removed isTimeout - we check it inside the effect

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
          if (errorMsg.includes('already been consumed') || errorMsg.includes('ALREADY_CONSUMED') ||
              errorMsg.includes('expired')) {
            setError(errorMsg + ' Please try logging in again.')
            // Clear intervals
            if (pollIntervalRef.current) {
              clearInterval(pollIntervalRef.current)
              pollIntervalRef.current = null
            }
            if (timerIntervalRef.current) {
              clearInterval(timerIntervalRef.current)
              timerIntervalRef.current = null
            }
            setTimeout(() => {
              onCancel() // Close modal and return to login
            }, 5000)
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
      if (errorMessage.includes('already been consumed') || errorMessage.includes('ALREADY_CONSUMED') ||
          errorMessage.includes('expired')) {
        setError(errorMessage + ' Please try logging in again.')
        // Clear intervals
        if (pollIntervalRef.current) {
          clearInterval(pollIntervalRef.current)
          pollIntervalRef.current = null
        }
        if (timerIntervalRef.current) {
          clearInterval(timerIntervalRef.current)
          timerIntervalRef.current = null
        }
        setTimeout(() => {
          onCancel() // Close modal and return to login
        }, 5000)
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
              {timeElapsed < 15 
                ? `Waiting for your approval... (checking in ${15 - timeElapsed} seconds)` 
                : "We're automatically checking for your approval..."}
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
                <span>
                  {timeElapsed < 5 
                    ? `Waiting for your approval... (checking in ${5 - timeElapsed}s)` 
                    : `Checking for approval... (${Math.floor((60 - timeElapsed) / 5)} checks remaining)`}
                </span>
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
