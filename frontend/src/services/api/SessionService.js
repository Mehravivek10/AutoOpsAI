import axios from 'axios'
import { API_BASE_URL } from '../../constants/ApiConstants'
import { useAuthStore } from '../../store/authStore'
import { API_ENDPOINTS } from './ApiEndpoints'

const authClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: { 'X-AutoOps-Auth': '1' },
})

let pendingAction = Promise.resolve()
let refreshing

// The cookie is shared by tabs. Coordinate changes where the browser supports Web Locks.
function changeSession(action) {
  const next = pendingAction.then(() => {
    if (navigator.locks) return navigator.locks.request('autoops-session', action)
    return action()
  })
  pendingAction = next.catch(() => {})
  return next
}

export function signIn(endpoint, credentials) {
  return changeSession(async () => {
    const { data } = await authClient.post(endpoint, credentials)
    useAuthStore.getState().setSession(data)
  })
}

export function refreshSession() {
  if (!refreshing) {
    refreshing = changeSession(async () => {
      try {
        const { data } = await authClient.post(API_ENDPOINTS.AUTH.REFRESH)
        useAuthStore.getState().setSession(data)
        return data.accessToken
      } catch (error) {
        const { initialized, setSession } = useAuthStore.getState()
        if (error.response?.status === 401 || !initialized) setSession(null)
        throw error
      }
    }).finally(() => { refreshing = undefined })
  }
  return refreshing
}

export function signOut() {
  return changeSession(async () => {
    await authClient.post(API_ENDPOINTS.AUTH.LOGOUT)
    useAuthStore.getState().setSession(null)
  })
}
