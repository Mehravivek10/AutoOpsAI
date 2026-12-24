import Brand from '../../shared/components/Brand'
import HomeButton from '../../shared/components/HomeButton'
import { useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Container, InputAdornment, Stack, TextField, ToggleButton, ToggleButtonGroup, Typography } from '@mui/material'
import { alpha } from '@mui/material/styles'
import { useLocation, useNavigate } from 'react-router-dom'
import { signIn } from '../../services/api/SessionService'
import ROUTES from '../../routes/RouteConstants'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'

export default function Login() {
  const { state } = useLocation()
  const [mode, setMode] = useState(state?.register ? 'register' : 'login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [passwordVisible, setPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const navigate = useNavigate()

  async function submit(event) {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const endpoint = mode === 'login' ? API_ENDPOINTS.AUTH.LOGIN : API_ENDPOINTS.AUTH.REGISTER
      await signIn(endpoint, { username, password })
      const returnPath = [ROUTES.LIVE_DATA, ROUTES.RESOURCE_ONBOARD, ROUTES.MONITORS, ROUTES.DASHBOARD_HUB, ROUTES.BILLING].includes(state?.returnPath)
        ? state.returnPath : ROUTES.DASHBOARD_HUB
      const returnSearch = typeof state?.returnSearch === 'string' && state.returnSearch.startsWith('?')
        ? state.returnSearch : ''
      navigate({ pathname: returnPath, search: returnSearch }, { replace: true })
    } catch (err) {
      setError(err.response?.data?.error || 'Authentication failed')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Container component="main" maxWidth="lg" sx={{ minHeight: '100vh', py: { xs: 3, sm: 5 } }}>
      <Stack direction="row" alignItems="center" justifyContent="space-between" mb={{ xs: 4, md: 7 }}>
        <Brand />
        <HomeButton />
      </Stack>
      <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, gap: 2.5 }}>
        <Card variant="outlined" sx={{
          display: { xs: 'none', md: 'grid' }, alignItems: 'center',
          backgroundImage: (theme) => `radial-gradient(ellipse at 0% 0%, ${alpha(theme.palette.primary.main, 0.15)}, transparent 75%)`,
        }}>
          <CardContent sx={{ p: { md: 4, lg: 6 } }}>
            <Typography variant="h1" component="p" sx={{ fontSize: { md: '2.65rem', lg: '3.4rem' }, mb: 2 }}>
              See how your services <Box component="span" color="primary.main">are doing.</Box>
            </Typography>
            <Typography color="text.secondary" sx={{ maxWidth: 355 }}>
              Check endpoint health, data freshness and recent incidents from your monitoring workspace.
            </Typography>
          </CardContent>
        </Card>
        <Card variant="outlined">
          <CardContent sx={{ p: { xs: 2.5, sm: 4, lg: 5 } }}>
            <Box component="form" onSubmit={submit} display="flex" flexDirection="column" gap={2.25}>
              <Typography variant="h2" component="h1">
                {mode === 'login' ? 'Welcome back' : 'Create account'}
              </Typography>
              <ToggleButtonGroup fullWidth exclusive value={mode} aria-label="Account action"
                onChange={(_, value) => {
                  if (value) {
                    setMode(value)
                    setError('')
                    setPasswordVisible(false)
                  }
                }}
                sx={{ '& .Mui-selected': { color: 'primary.main', bgcolor: 'action.selected' } }}>
                <ToggleButton value="login">Sign in</ToggleButton>
                <ToggleButton value="register">Register</ToggleButton>
              </ToggleButtonGroup>
              {error && <Alert severity="error">{error}</Alert>}
              <TextField label="Username" autoComplete="username" value={username} onChange={(event) => setUsername(event.target.value)} required />
              <TextField label="Password" type={passwordVisible ? 'text' : 'password'}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                helperText={mode === 'register' ? 'Use at least 12 characters.' : undefined}
                value={password} onChange={(event) => setPassword(event.target.value)} required
                InputProps={{ endAdornment: (
                  <InputAdornment position="end">
                    <Button type="button" size="small" aria-label={passwordVisible ? 'Hide password' : 'Show password'}
                      onClick={() => setPasswordVisible((visible) => !visible)}>
                      {passwordVisible ? 'Hide' : 'Show'}
                    </Button>
                  </InputAdornment>
                ) }} />
              <Button type="submit" disabled={submitting} size="large" variant="contained" sx={{ mt: 1 }}>
                {submitting ? 'Please wait…' : 'Continue'}
              </Button>
            </Box>
          </CardContent>
        </Card>
      </Box>
    </Container>
  )
}
