import React, { createContext, useState, useContext, useEffect } from 'react'
import api from '../services/api'

const AuthContext = createContext()

export const useAuth = () => {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider')
  }
  return context
}

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const token = localStorage.getItem('token')
    const userData = localStorage.getItem('user')
    if (token && userData) {
      const parsedUser = JSON.parse(userData)
      // Ensure fNumber exists (handle old data structure)
      if (!parsedUser.fNumber && parsedUser.username) {
        // If old structure exists, clear it and require re-login
        localStorage.removeItem('token')
        localStorage.removeItem('user')
        setUser(null)
      } else {
        setUser(parsedUser)
        api.defaults.headers.common['Authorization'] = `Bearer ${token}`
        
        // Log user data loaded from localStorage
        console.log('=== USER DATA LOADED FROM STORAGE ===')
        console.log('F-Number:', parsedUser.fNumber)
        console.log('Role:', parsedUser.role)
        console.log('Display Name:', parsedUser.displayName || 'N/A')
        console.log('Common Name:', parsedUser.commonName || 'N/A')
        console.log('Email:', parsedUser.email || 'N/A')
        console.log('Location:', parsedUser.location || 'N/A')
        console.log('Department:', parsedUser.department || 'N/A')
        console.log('Full User Data:', parsedUser)
        console.log('=====================================')
      }
    }
    setLoading(false)
  }, [])

  const login = async (username, password) => {
    try {
      const response = await api.post('/api/auth/login', { username, password })
      const data = response.data
      const fNumber = data.fNumber || data.fnumber || data.f_number
      const token = data.token
      const role = data.role
      
      // Extract LDAP user metadata from response
      const displayName = data.displayName || data.display_name
      const commonName = data.commonName || data.common_name
      const email = data.email || data.mail || data.userPrincipalName
      const location = data.location
      const department = data.department || data.businessCategory
      const manager = data.manager
      
      // Authentication completed successfully - store user data
      localStorage.setItem('token', token)
      const userData = { 
        fNumber, 
        role,
        displayName,
        commonName,
        email,
        location,
        department,
        manager
      }
      
      // Log user metadata
      console.log('=== USER AUTHENTICATION SUCCESS ===')
      console.log('F-Number:', fNumber)
      console.log('Role:', role)
      console.log('Display Name:', displayName || 'N/A')
      console.log('Common Name:', commonName || 'N/A')
      console.log('Email:', email || 'N/A')
      console.log('Location:', location || 'N/A')
      console.log('Department:', department || 'N/A')
      console.log('Full User Data:', userData)
      console.log('===================================')
      
      localStorage.setItem('user', JSON.stringify(userData))
      api.defaults.headers.common['Authorization'] = `Bearer ${token}`
      setUser(userData)
      window.location.href = '/dashboard' // Force navigation
      return { success: true }
    } catch (error) {
      console.error('Login error:', error)
      console.error('Error response:', error.response)
      console.error('Error status:', error.response?.status)
      console.error('Error message:', error.response?.data?.message)
      console.error('Error data:', error.response?.data)
      
      // Check if account is suspended (403 status)
      if (error.response?.status === 403 || 
          error.response?.data?.message?.includes('ACCOUNT_SUSPENDED') ||
          error.response?.data?.message?.includes('suspended')) {
        return { success: false, suspended: true, error: 'Account suspended' }
      }
      
      // For other login errors (401, 400, etc.), return error
      return { success: false, error: error.response?.data?.message || error.response?.data?.error || 'Invalid credentials' }
    }
  }

  const verify2FA = async (token) => {
    try {
      const response = await api.post('/api/auth/verify-2fa', { token })
      
      // Axios automatically treats 2xx as success, so if we're here, status is 200
      if (response && response.data) {
        const data = response.data
        const fNumber = data.fNumber || data.fnumber || data.f_number
        const finalToken = data.token
        const role = data.role
        
        // Check if still pending - if so, continue polling
        if (role === 'PENDING_2FA') {
          return { success: false, error: '2FA verification is still pending' }
        }
        
        // If we have all required fields and role is not PENDING_2FA, authentication succeeded
        // This means the 2FA API returned success (status "000") and user is authenticated
        if (finalToken && fNumber && role && role !== 'PENDING_2FA') {
          // Extract LDAP user metadata from response
          const displayName = data.displayName || data.display_name
          const commonName = data.commonName || data.common_name
          const email = data.email || data.mail || data.userPrincipalName
          const location = data.location
          const department = data.department || data.businessCategory
          const manager = data.manager
          
          // 2FA verified successfully - authenticate user immediately
          localStorage.setItem('token', finalToken)
          const userData = { 
            fNumber, 
            role,
            displayName,
            commonName,
            email,
            location,
            department,
            manager
          }
          
          // Log user metadata
          console.log('=== USER AUTHENTICATION SUCCESS ===')
          console.log('F-Number:', fNumber)
          console.log('Role:', role)
          console.log('Display Name:', displayName || 'N/A')
          console.log('Common Name:', commonName || 'N/A')
          console.log('Email:', email || 'N/A')
          console.log('Location:', location || 'N/A')
          console.log('Department:', department || 'N/A')
          console.log('Full User Data:', userData)
          console.log('===================================')
          
          localStorage.setItem('user', JSON.stringify(userData))
          api.defaults.headers.common['Authorization'] = `Bearer ${finalToken}`
          setUser(userData)
          return { success: true }
        }
        
        // If we have a response but missing required fields
        return { 
          success: false, 
          error: 'Authentication response incomplete. Missing token, fNumber, or role.' 
        }
      }
      
      // If we reach here, something is wrong with the response
      return { 
        success: false, 
        error: 'Invalid response from server' 
      }
    } catch (error) {
      console.error('verify2FA error:', error)
      console.error('Error response status:', error.response?.status)
      console.error('Error response data:', error.response?.data)
      
      // Check if account is suspended
      if (error.response?.status === 403 || 
          error.response?.data?.message?.includes('ACCOUNT_SUSPENDED') ||
          error.response?.data?.message?.includes('suspended')) {
        return { success: false, suspended: true, error: 'Account suspended' }
      }
      
      // Extract error message with more detail
      const errorMessage = error.response?.data?.message || 
                          error.response?.data?.error || 
                          (error.response?.status === 400 ? '2FA verification failed. Check backend logs for details.' : '2FA verification failed')
      
      return { 
        success: false, 
        error: errorMessage
      }
    }
  }

  const logout = () => {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    delete api.defaults.headers.common['Authorization']
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, login, logout, loading }}>
      {children}
    </AuthContext.Provider>
  )
}
