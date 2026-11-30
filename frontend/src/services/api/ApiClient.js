import axios from 'axios'
import { API_BASE_URL } from '../../constants/ApiConstants'
import { API_ENDPOINTS } from './ApiEndpoints'

const instance = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

instance.interceptors.request.use((config) => {
  const accessToken = localStorage.getItem('autoops_access_token')
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

let refreshing = null
instance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    if (error.response?.status !== 401 || original?._retry) return Promise.reject(error)
    original._retry = true
    const refreshToken = localStorage.getItem('autoops_refresh_token')
    if (!refreshToken) return Promise.reject(error)

    try {
      refreshing ||= axios.post(API_BASE_URL + API_ENDPOINTS.AUTH.REFRESH, { refreshToken })
      const { data } = await refreshing
      refreshing = null
      localStorage.setItem('autoops_access_token', data.accessToken)
      localStorage.setItem('autoops_refresh_token', data.refreshToken)
      original.headers.Authorization = 'Bearer ' + data.accessToken
      return instance(original)
    } catch (refreshError) {
      refreshing = null
      localStorage.removeItem('autoops_access_token')
      localStorage.removeItem('autoops_refresh_token')
      localStorage.removeItem('autoops_user')
      window.location.assign('/login')
      return Promise.reject(refreshError)
    }
  },
)

export default instance