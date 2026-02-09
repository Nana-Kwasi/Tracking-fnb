import axios from 'axios'

const api = axios.create({
  baseURL: 'http://localhost:5050/project-tracker',
  headers: {
    'Content-Type': 'application/json'
  }
})

// Request interceptor - log all outgoing requests
api.interceptors.request.use(
  (config) => {
    console.log('🌐 API REQUEST:', {
      method: config.method?.toUpperCase(),
      url: config.url,
      baseURL: config.baseURL,
      fullURL: `${config.baseURL}${config.url}`,
      headers: config.headers,
      data: config.data,
      params: config.params,
      timestamp: new Date().toISOString()
    })
    return config
  },
  (error) => {
    console.error('❌ API REQUEST ERROR:', error)
    return Promise.reject(error)
  }
)

// Response interceptor - log all incoming responses
api.interceptors.response.use(
  (response) => {
    console.log('✅ API RESPONSE:', {
      status: response.status,
      statusText: response.statusText,
      url: response.config.url,
      method: response.config.method?.toUpperCase(),
      data: response.data,
      headers: response.headers,
      timestamp: new Date().toISOString()
    })
    return response
  },
  (error) => {
    console.error('❌ API RESPONSE ERROR:', {
      message: error.message,
      status: error.response?.status,
      statusText: error.response?.statusText,
      url: error.config?.url,
      method: error.config?.method?.toUpperCase(),
      data: error.response?.data,
      headers: error.response?.headers,
      timestamp: new Date().toISOString()
    })
    return Promise.reject(error)
  }
)

export default api
