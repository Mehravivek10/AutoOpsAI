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
    <Container maxWidth="sm">
      <Box component="form" onSubmit={submit} py={8} display="flex" flexDirection="column" gap={2}>
        <Typography variant="h3">{mode === 'login' ? 'Welcome back' : 'Create account'}</Typography>
        <ToggleButtonGroup fullWidth exclusive value={mode} onChange={(_, value) => value && setMode(value)}>
          <ToggleButton value="login">Sign in</ToggleButton>
          <ToggleButton value="register">Register</ToggleButton>
        </ToggleButtonGroup>
        {error && <Alert severity="error">{error}</Alert>}
        <TextField label="Username" value={username} onChange={(event) => setUsername(event.target.value)} required />
        <TextField label="Password" type="password" value={password} onChange={(event) => setPassword(event.target.value)} required />
        <Button type="submit" size="large" variant="contained">Continue</Button>
      </Box>
    </Container>
  )
}