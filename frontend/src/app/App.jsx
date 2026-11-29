import React, { Suspense, lazy } from 'react'
import { BrowserRouter, Routes, Route } from 'react-router-dom'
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

function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <BrowserRouter>
        <Suspense fallback={<AppLoader />}>
          <Routes>
            <Route path={ROUTES.LANDING} element={<Landing />} />
            <Route path={ROUTES.LOGIN} element={<Login />} />
            <Route path={ROUTES.DASHBOARD_HUB} element={<DashboardHub />} />
            <Route path={ROUTES.RESOURCE_ONBOARD} element={<ResourceOnboard />} />
            {/* Additional routes added per module */}
          </Routes>
        </Suspense>
      </BrowserRouter>
    </ThemeProvider>
  )
}

export default App

