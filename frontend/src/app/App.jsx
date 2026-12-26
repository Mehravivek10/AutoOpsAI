import { Suspense, lazy, useEffect, useState } from 'react'
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { ThemeProvider } from '@mui/material/styles'
import Box from '@mui/material/Box'
import CssBaseline from '@mui/material/CssBaseline'
import darkTheme, { lightTheme } from '../theme/theme'
import ROUTES from '../routes/RouteConstants'
import AppLoader from '../shared/components/AppLoader'
import { refreshSession } from '../services/api/SessionService'
import { useAuthStore } from '../store/authStore'

// Lazy load feature modules (module-based architecture)
const Landing = lazy(() => import('../pages/Landing'))
const Login = lazy(() => import('../pages/auth/Login'))
const Billing = lazy(() => import('../modules/billing/Pricing'))
const Integrations = lazy(() => import('../modules/integrations/IntegrationDirectory'))
const LiveData = lazy(() => import('../modules/catalog/LiveDataCatalog'))
const MonitoringDashboard = lazy(() => import('../modules/observability/MonitoringDashboard'))
const DashboardHub = lazy(() => import('../modules/dashboard/pages/DashboardHub'))
const ResourceOnboard = lazy(() => import('../modules/resource/pages/ResourceOnboarding'))

function ProtectedRoute({ children }) {
  const location = useLocation()
  const session = useAuthStore((state) => state.session)
  const initialized = useAuthStore((state) => state.initialized)

  useEffect(() => {
    if (!initialized) refreshSession().catch(() => {})
  }, [initialized])

  if (!initialized) return <AppLoader />
  return session ? children : <Navigate to={ROUTES.LOGIN} state={{ returnPath: location.pathname, returnSearch: location.search }} replace />
}

const themePreferenceKey = 'autoops-color-mode'

function savedMode() {
  try {
    return localStorage.getItem(themePreferenceKey) === 'dark' ? 'dark' : 'light'
  } catch {
    return 'light'
  }
}

function App() {
  const [mode, setMode] = useState(savedMode)

  function toggleTheme() {
    const next = mode === 'dark' ? 'light' : 'dark'
    setMode(next)
    try {
      localStorage.setItem(themePreferenceKey, next)
    } catch {
      // The active theme still applies for the current visit.
    }
  }

  return (
    <ThemeProvider theme={mode === 'dark' ? darkTheme : lightTheme}>
      <CssBaseline enableColorScheme />
      <Box id="app-shell" sx={{ minHeight: '100vh', bgcolor: 'background.default', color: 'text.primary', colorScheme: mode }}>
        <BrowserRouter>
          <Suspense fallback={<AppLoader />}>
            <Routes>
              <Route path={ROUTES.LANDING} element={<Landing />} />
              <Route path={ROUTES.LOGIN} element={<Login />} />
              <Route path={ROUTES.REGISTER} element={<Login />} />
              <Route path={ROUTES.DASHBOARD_HUB} element={<ProtectedRoute><MonitoringDashboard onThemeToggle={toggleTheme} /></ProtectedRoute>} />
              <Route path={ROUTES.DEMO} element={<MonitoringDashboard demo onThemeToggle={toggleTheme} />} />
              <Route path={ROUTES.MONITORS} element={<ProtectedRoute><DashboardHub onThemeToggle={toggleTheme} /></ProtectedRoute>} />
              <Route path={ROUTES.INTEGRATIONS} element={<Integrations />} />
              <Route path={ROUTES.BILLING} element={<ProtectedRoute><Billing /></ProtectedRoute>} />
              <Route path={ROUTES.LIVE_DATA} element={<ProtectedRoute><LiveData onThemeToggle={toggleTheme} /></ProtectedRoute>} />
              <Route path={ROUTES.RESOURCE_ONBOARD} element={<ProtectedRoute><ResourceOnboard onThemeToggle={toggleTheme} /></ProtectedRoute>} />
              {/* Additional routes added per module */}
            </Routes>
          </Suspense>
        </BrowserRouter>
      </Box>
    </ThemeProvider>
  )
}

export default App
