import { Suspense, lazy, useEffect } from 'react'
import { BrowserRouter, Routes, Route, Navigate, Outlet, useLocation } from 'react-router-dom'
import { ThemeProvider } from '@mui/material/styles'
import Box from '@mui/material/Box'
import CssBaseline from '@mui/material/CssBaseline'
import theme from '../theme/theme'
import ROUTES from '../routes/RouteConstants'
import AppLoader from '../shared/components/AppLoader'
import { refreshSession } from '../services/api/SessionService'
import { useAuthStore } from '../store/authStore'

const Login = lazy(() => import('../pages/auth/Login'))
const Organizations = lazy(() => import('../modules/organization/Organizations'))
const Billing = lazy(() => import('../modules/billing/Pricing'))
const Integrations = lazy(() => import('../modules/integrations/IntegrationDirectory'))
const LiveData = lazy(() => import('../modules/catalog/LiveDataCatalog'))
const MonitoringDashboard = lazy(() => import('../modules/observability/MonitoringDashboard'))
const DashboardHub = lazy(() => import('../modules/dashboard/pages/DashboardHub'))
const ResourceOnboard = lazy(() => import('../modules/resource/pages/ResourceOnboarding'))

function RequireSession() {
  const location = useLocation()
  const session = useAuthStore((state) => state.session)
  return session ? <Outlet /> : (
    <Navigate to={ROUTES.LOGIN}
      state={{ returnPath: location.pathname, returnSearch: location.search }} replace />
  )
}

const workspacePaths = new Set([
  ROUTES.DASHBOARD_HUB, ROUTES.MONITORS, ROUTES.INTEGRATIONS, ROUTES.BILLING,
  ROUTES.LIVE_DATA, ROUTES.RESOURCE_ONBOARD, ROUTES.ORGANIZATIONS,
])

function PublicAuth({ children }) {
  const session = useAuthStore((state) => state.session)
  const { state } = useLocation()
  if (!session) return children

  const pathname = workspacePaths.has(state?.returnPath) ? state.returnPath : ROUTES.DASHBOARD_HUB
  const search = typeof state?.returnSearch === 'string' && state.returnSearch.startsWith('?')
    ? state.returnSearch : ''
  return <Navigate to={{ pathname, search }} replace />
}

function WorkspaceRoutes() {
  const initialized = useAuthStore((state) => state.initialized)
  useEffect(() => {
    if (!initialized) refreshSession().catch(() => {})
  }, [initialized])

  if (!initialized) return <AppLoader />

  return (
    <Routes>
      <Route path={ROUTES.LOGIN} element={<PublicAuth><Login /></PublicAuth>} />
      <Route path={ROUTES.REGISTER} element={<PublicAuth><Login /></PublicAuth>} />
      <Route element={<RequireSession />}>
        <Route path={ROUTES.DASHBOARD_HUB} element={<MonitoringDashboard />} />
        <Route path={ROUTES.MONITORS} element={<DashboardHub />} />
        <Route path={ROUTES.INTEGRATIONS} element={<Integrations />} />
        <Route path={ROUTES.ORGANIZATIONS} element={<Organizations />} />
        <Route path={ROUTES.BILLING} element={<Billing />} />
        <Route path={ROUTES.LIVE_DATA} element={<LiveData />} />
        <Route path={ROUTES.RESOURCE_ONBOARD} element={<ResourceOnboard />} />
      </Route>
      <Route path="*" element={<Navigate to={ROUTES.DASHBOARD_HUB} replace />} />
    </Routes>
  )
}

export default function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline enableColorScheme />
      <Box id="app-shell" sx={{ minHeight: '100vh', bgcolor: 'background.default', color: 'text.primary' }}>
        <BrowserRouter>
          <Suspense fallback={<AppLoader />}>
            <WorkspaceRoutes />
          </Suspense>
        </BrowserRouter>
      </Box>
    </ThemeProvider>
  )
}
