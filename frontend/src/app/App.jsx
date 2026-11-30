import React, { Suspense, lazy } from 'react'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { ThemeProvider } from '@mui/material/styles'
import CssBaseline from '@mui/material/CssBaseline'
import theme from '../theme/theme'
import ROUTES from '../routes/RouteConstants'
import AppLoader from '../shared/components/AppLoader'

// Lazy load feature modules (module-based architecture)
const Landing = lazy(() => import('../pages/Landing'))
const Login = lazy(() => import('../pages/auth/Login'))
const DashboardHub = lazy(() => import('../modules/dashboard/pages/DashboardHub'))
const ResourceOnboard = lazy(() => import('../modules/resource/pages/ResourceOnboarding'))

function ProtectedRoute({ children }) {
  const authenticated = Boolean(localStorage.getItem('autoops_access_token'))
  return authenticated ? children : <Navigate to={ROUTES.LOGIN} replace />
}

function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <BrowserRouter>
        <Suspense fallback={<AppLoader />}>
          <Routes>
            <Route path={ROUTES.LANDING} element={<Landing />} />
            <Route path={ROUTES.LOGIN} element={<Login />} />
            <Route path={ROUTES.DASHBOARD_HUB} element={<ProtectedRoute><DashboardHub /></ProtectedRoute>} />
            <Route path={ROUTES.RESOURCE_ONBOARD} element={<ProtectedRoute><ResourceOnboard /></ProtectedRoute>} />
            {/* Additional routes added per module */}
          </Routes>
        </Suspense>
      </BrowserRouter>
    </ThemeProvider>
  )
}

export default App
