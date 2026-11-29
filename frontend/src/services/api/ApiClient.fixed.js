import axios from 'axios'
import { API_BASE_URL } from '../../constants/ApiConstants'
import { useAuthStore } from '../../store/authStore'
const instance = axios.create({ baseURL: API_BASE_URL, headers: { 'Content-Type': 'application/json' } })
instance.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})
instance.interceptors.response.use((response) => response, (error) => {
  if (error.response?.status === 401) useAuthStore.getState().clear()
  return Promise.reject(error)
})
export default instance

