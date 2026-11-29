import axios from 'axios'
import { API_BASE_URL } from '../../constants/ApiConstants'

const instance = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  withCredentials: false,
})

// Request interceptor placeholder (attach auth token)
instance.interceptors.request.use((config) => {
  // token logic goes here (e.g. read from storage)
  return config
})

// Response interceptor placeholder (global error handling)
instance.interceptors.response.use(
  (res) => res,
  (err) => Promise.reject(err),
)

export default instance

