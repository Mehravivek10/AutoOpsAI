export const API_ENDPOINTS = {
  AUTH: { LOGIN: '/api/auth/login', REGISTER: '/api/auth/register', REFRESH: '/api/auth/refresh', LOGOUT: '/api/auth/logout' },
  RESOURCES: '/api/resources',
  DASHBOARDS: '/api/dashboards',
  METRICS: '/api/metrics',
  RESOURCE_QUALITY: (resourceId) => `/api/metrics/resource/${resourceId}/quality`,
}
export default API_ENDPOINTS
