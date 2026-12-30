export const API_ENDPOINTS = {
  AUTH: { LOGIN: '/api/auth/login', REGISTER: '/api/auth/register', REFRESH: '/api/auth/refresh', LOGOUT: '/api/auth/logout' },
  RESOURCES: '/api/resources',
  DASHBOARDS: '/api/dashboards',
  BILLING_PLANS: '/api/billing/plans',
  BILLING_ACCOUNT: '/api/billing/account',
  BILLING_CHECKOUT: '/api/billing/checkout',
  BILLING_PORTAL: '/api/billing/portal',
  WORKSPACE_OVERVIEW: '/api/workspace/overview',
  CATALOG: '/api/catalog',
  CATALOG_SERIES: (feedId) => `/api/catalog/${feedId}/series`,
  METRICS: '/api/metrics',
  RESOURCE_METRICS: (resourceId) => `/api/metrics/resource/${resourceId}`,
  RESOURCE_METRIC_SERIES: (resourceId) => `/api/metrics/resource/${resourceId}/series`,
  RESOURCE_HISTORY: (resourceId) => `/api/metrics/resource/${resourceId}/history`,
  RESOURCE_QUALITY: (resourceId) => `/api/metrics/resource/${resourceId}/quality`,
}
export default API_ENDPOINTS
