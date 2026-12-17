import axios from 'axios'
import { API_BASE_URL } from '../../constants/ApiConstants'
import { useAuthStore } from '../../store/authStore'
import { refreshSession } from './SessionService'

const instance = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

instance.interceptors.request.use((config) => {
  const session = useAuthStore.getState().session
  if (session) {
    config.headers.Authorization = `Bearer ${session.accessToken}`
    config._username = session.username
  }
  return config
})

instance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    const session = useAuthStore.getState().session
    if (error.response?.status !== 401 || !original || original._retry
      || !session || session.username !== original._username) throw error

    original._retry = true
    if (original.headers.Authorization === `Bearer ${session.accessToken}`) await refreshSession()
    if (useAuthStore.getState().session?.username !== original._username) throw error
    return instance(original)
  },
)

export default instance
