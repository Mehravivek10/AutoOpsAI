import React, { useEffect, useState } from 'react'
import { Alert, Card, CardContent, Chip, Container, Grid, Stack, Typography } from '@mui/material'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'

export default function DashboardHub() {
  const [resources, setResources] = useState([])
  const [error, setError] = useState('')
  useEffect(() => { ApiClient.get(API_ENDPOINTS.RESOURCES).then(({ data }) => setResources(data.data.content || [])).catch((err) => setError(err.response?.data?.error || 'Failed to load resources')) }, [])
  return <Container maxWidth="xl"><Stack spacing={3} py={6}><Typography variant="h3">Operations Dashboard</Typography>{error && <Alert severity="error">{error}</Alert>}<Grid container spacing={2}>{resources.map((resource) => <Grid item xs={12} md={4} key={resource.id}><Card><CardContent><Stack spacing={1}><Typography variant="h6">{resource.resourceName}</Typography><Chip label={resource.status} color={resource.status === 'ACTIVE' ? 'success' : 'default'} size="small" /><Typography variant="body2">{resource.resourceType} · {resource.resourceUrl}</Typography></Stack></CardContent></Card></Grid>)}</Grid>{resources.length === 0 && !error && <Typography>No resources onboarded yet.</Typography>}</Stack></Container>
}

