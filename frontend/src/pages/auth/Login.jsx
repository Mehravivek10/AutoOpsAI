import React, { useState } from 'react'
import { Alert, Box, Button, Container, TextField, ToggleButton, ToggleButtonGroup, Typography } from '@mui/material'
import { useNavigate } from 'react-router-dom'
import ApiClient from '../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'

export default function Login() {
  const [mode, setMode] = useState('login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const navigate = useNavigate()

  async function submit(event) {
    event.preventDefault()
    setError('')
    try {
      const endpoint = mode === 'login' ? API_ENDPOINTS.AUTH.LOGIN : API_ENDPOINTS.AUTH.REGISTER
      const { data } = await ApiClient.post(endpoint, { username, password })
      localStorage.setItem('autoops_access_token', data.accessToken)
      localStorage.setItem('autoops_refresh_token', data.refreshToken)
      localStorage.setItem('autoops_user', JSON.stringify({ username }))
      navigate('/dashboard')
    } catch (err) {
      setError(err.response?.data?.error || 'Authentication failed')
    }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, bgcolor: '#fff' }}>
      <Box sx={{ display: { xs: 'none', md: 'flex' }, flexDirection: 'column', justifyContent: 'space-between', p: 6, background: 'linear-gradient(145deg, #5b5bd6 0%, #7777df 100%)', color: '#fff' }}>
        <Typography variant="h6" fontWeight={800}>AutoOps AI</Typography>
        <Box>
          <Typography sx={{ fontSize: 46, lineHeight: 1.12, fontWeight: 700, letterSpacing: '-0.04em', maxWidth: 520 }}>Operational intelligence for modern teams.</Typography>
          <Typography sx={{ mt: 3, color: 'rgba(255,255,255,.78)', maxWidth: 480, lineHeight: 1.8 }}>One place to monitor resources, surface anomalies, and keep services running.</Typography>
        </Box>
        <Typography variant="caption" sx={{ color: 'rgba(255,255,255,.65)' }}>Enterprise operations platform</Typography>
      </Box>
      <Box sx={{ display: 'grid', placeItems: 'center', p: { xs: 3, md: 8 } }}>
        <Container maxWidth="xs" disableGutters>
          <Box component="form" onSubmit={submit} display="flex" flexDirection="column" gap={2.25}>
            <Box>
              <Typography variant="h3">{mode === 'login' ? 'Welcome back' : 'Create account'}</Typography>
              <Typography color="text.secondary" mt={1}>{mode === 'login' ? 'Sign in to your workspace.' : 'Start monitoring in minutes.'}</Typography>
            </Box>
            <ToggleButtonGroup fullWidth exclusive value={mode} onChange={(_, value) => value && setMode(value)} sx={{ '& .MuiToggleButton-root': { borderColor: 'divider', textTransform: 'none', fontWeight: 700 } }}>
              <ToggleButton value="login">Sign in</ToggleButton>
              <ToggleButton value="register">Register</ToggleButton>
            </ToggleButtonGroup>
            {error && <Alert severity="error">{error}</Alert>}
            <TextField label="Username" value={username} onChange={(event) => setUsername(event.target.value)} required />
            <TextField label="Password" type="password" value={password} onChange={(event) => setPassword(event.target.value)} required />
            <Button type="submit" size="large" variant="contained" sx={{ mt: 1 }}>Continue</Button>
          </Box>
        </Container>
      </Box>
    </Box>
  )
}