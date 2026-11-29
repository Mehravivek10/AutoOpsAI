import React, { useState } from 'react'
import { Alert, Button, Container, MenuItem, Stack, TextField, Typography } from '@mui/material'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'

export default function ResourceOnboarding() {
  const [form, setForm] = useState({ resourceName: '', resourceType: 'WEBSITE', resourceUrl: '', monitoringFrequency: 60 })
  const [message, setMessage] = useState('')
  async function submit() {
    try {
      const { data } = await ApiClient.post(API_ENDPOINTS.RESOURCES, form)
      setMessage(`Resource created: ${data.data.resourceName}`)
    } catch (error) { setMessage(error.response?.data?.error || 'Unable to create resource') }
  }
  return <Container maxWidth="sm"><Stack spacing={3} py={6}><Typography variant="h3">Onboard a Resource</Typography>{message && <Alert severity={message.startsWith('Resource') ? 'success' : 'error'}>{message}</Alert>}<TextField label="Resource name" value={form.resourceName} onChange={(event) => setForm({ ...form, resourceName: event.target.value })} /><TextField select label="Type" value={form.resourceType} onChange={(event) => setForm({ ...form, resourceType: event.target.value })}><MenuItem value="WEBSITE">Website</MenuItem><MenuItem value="API">API</MenuItem></TextField><TextField label="URL" value={form.resourceUrl} onChange={(event) => setForm({ ...form, resourceUrl: event.target.value })} /><TextField type="number" label="Monitoring interval (seconds)" value={form.monitoringFrequency} onChange={(event) => setForm({ ...form, monitoringFrequency: Number(event.target.value) })} /><Button variant="contained" onClick={submit}>Create & generate dashboard</Button></Stack></Container>
}

