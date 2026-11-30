import React, { useEffect, useState } from 'react'
import { Alert, Button, Card, CardContent, Chip, Container, Grid, Stack, Typography } from '@mui/material'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import SockJS from 'sockjs-client'
import { Client } from '@stomp/stompjs'

const DashboardHub = () => {
  const [resources, setResources] = useState([])
  const [dashboards, setDashboards] = useState([])
  const [error, setError] = useState('')
  const [progress, setProgress] = useState('')

  useEffect(() => {
    ApiClient.get(API_ENDPOINTS.RESOURCES)
      .then(({ data }) => setResources(data.data.content || []))
      .catch((err) => setError(err.response?.data?.error || 'Failed to load resources'))
  }, [])

  useEffect(() => {
    const accessToken = localStorage.getItem('autoops_access_token')
    if (!accessToken) return undefined

    const stomp = new Client({
      webSocketFactory: () => new SockJS('http://localhost:8080/ws'),
      connectHeaders: { Authorization: `Bearer ${accessToken}` },
      reconnectDelay: 5000,
      onConnect: () => {
        stomp.subscribe('/user/queue/dashboard-progress', (message) => {
          const event = JSON.parse(message.body)
          setProgress(event.message || `Dashboard ${event.status || ''}`)
        })
      },
    })
    stomp.activate()
    return () => stomp.deactivate()
  }, [])

  async function loadDashboards(resourceId) {
    try {
      const { data } = await ApiClient.get(`${API_ENDPOINTS.DASHBOARDS}/resource/${resourceId}`)
      setDashboards(data.data || [])
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load dashboards')
    }
  }

  async function action(path) {
    try {
      await ApiClient.post(path)
    } catch (err) {
      setError(err.response?.data?.error || 'Action failed')
    }
  }

  return (
    <Container maxWidth="xl">
      <Stack spacing={3} py={6}>
        <Typography variant="h3">Operations Dashboard</Typography>
        {error && <Alert severity="error">{error}</Alert>}
        {progress && <Alert severity="info">{progress}</Alert>}
        <Grid container spacing={2}>
          {resources.map((resource) => (
            <Grid item xs={12} md={4} key={resource.id}>
              <Card>
                <CardContent>
                  <Stack spacing={1}>
                    <Typography variant="h6">{resource.resourceName}</Typography>
                    <Chip label={resource.status} color={resource.status === 'ACTIVE' ? 'success' : 'default'} size="small" />
                    <Typography variant="body2">{resource.resourceType} · {resource.resourceUrl}</Typography>
                    <Button size="small" onClick={() => loadDashboards(resource.id)}>View dashboards</Button>
                    <Button size="small" onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/generate/${resource.id}`)}>Generate dashboard</Button>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
        {dashboards.map((dashboard) => (
          <Card key={dashboard.id}>
            <CardContent>
              <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems="center">
                <Typography variant="h6">{dashboard.dashboardName}</Typography>
                <Stack direction="row" spacing={1}>
                  <Chip label={dashboard.status} />
                  <Button onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/${dashboard.id}/refresh`)}>Refresh</Button>
                  <Button onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/${dashboard.id}/regenerate`)}>Regenerate</Button>
                </Stack>
              </Stack>
            </CardContent>
          </Card>
        ))}
      </Stack>
    </Container>
  )
}

export default DashboardHub