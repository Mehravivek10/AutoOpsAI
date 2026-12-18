import { useCallback, useEffect, useState } from 'react'
import { Alert, Avatar, Box, Button, Card, CardContent, Chip, Grid, IconButton, Stack, Typography } from '@mui/material'
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useNavigate } from 'react-router-dom'
import ApiClient from '../../../services/api/ApiClient'
import { signOut } from '../../../services/api/SessionService'
import { useAuthStore } from '../../../store/authStore'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import { API_BASE_URL } from '../../../constants/ApiConstants'
import SockJS from 'sockjs-client'
import { Client } from '@stomp/stompjs'

const navItems = ['Overview', 'Resources', 'Dashboards', 'Automations', 'Alerts']

const DashboardHub = () => {
  const [resources, setResources] = useState([])
  const [dashboards, setDashboards] = useState([])
  const [metricData, setMetricData] = useState([])
  const [resourceQuality, setResourceQuality] = useState(null)
  const [requestedResourceId, setRequestedResourceId] = useState(null)
  const selectedResourceId = requestedResourceId || resources[0]?.id || null
  const [error, setError] = useState('')
  const [progress, setProgress] = useState('')
  const navigate = useNavigate()
  const { accessToken, username } = useAuthStore((state) => state.session)
  const [signingOut, setSigningOut] = useState(false)
  const [updatingResourceId, setUpdatingResourceId] = useState(null)

  const loadMetrics = useCallback(async (resourceId) => {
    try {
      const { data } = await ApiClient.get(`${API_ENDPOINTS.METRICS}/resource/${resourceId}`)
      setMetricData(data.data || [])
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load metrics')
    }
  }, [])

  const loadResourceQuality = useCallback(async (resourceId) => {
    try {
      const { data } = await ApiClient.get(API_ENDPOINTS.RESOURCE_QUALITY(resourceId))
      setResourceQuality(data.data || null)
    } catch (err) {
      setError(err.response?.data?.error || 'Failed to load data quality')
    }
  }, [])

  useEffect(() => {
    ApiClient.get(API_ENDPOINTS.RESOURCES)
      .then(({ data }) => setResources(data.data.content || []))
      .catch((err) => setError(err.response?.data?.error || 'Failed to load resources'))
  }, [])

  useEffect(() => {
    if (!selectedResourceId) return undefined
    const refresh = () => {
      loadMetrics(selectedResourceId)
      loadResourceQuality(selectedResourceId)
    }
    const firstLoad = window.setTimeout(refresh, 0)
    const timer = window.setInterval(refresh, 15000)
    return () => {
      window.clearTimeout(firstLoad)
      window.clearInterval(timer)
    }
  }, [loadMetrics, loadResourceQuality, selectedResourceId])

  useEffect(() => {
    if (!accessToken) return undefined

    const stomp = new Client({
      webSocketFactory: () => new SockJS(new URL('/ws', new URL(API_BASE_URL, window.location.origin)).toString()),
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
    return () => { void stomp.deactivate() }
  }, [accessToken])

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

  async function toggleMonitoring(resource) {
    const operation = resource.status === 'ACTIVE' ? 'disable' : 'enable'
    setUpdatingResourceId(resource.id)
    setError('')
    try {
      const { data } = await ApiClient.patch(`${API_ENDPOINTS.RESOURCES}/${resource.id}/${operation}`)
      setResources((current) => current.map((entry) => entry.id === resource.id ? data.data : entry))
    } catch (err) {
      setError(err.response?.data?.error || 'Unable to update monitoring')
    } finally {
      setUpdatingResourceId(null)
    }
  }

  async function logout() {
    setSigningOut(true)
    try {
      await signOut()
    } catch (err) {
      setError(err.response?.data?.error || 'Could not sign out. Try again.')
      setSigningOut(false)
    }
  }

  const activeCount = resources.filter((resource) => resource.status === 'ACTIVE').length
  const chartData = metricData
    .filter((metric) => metric.metricType === 'AVAILABILITY')
    .slice(0, 24)
    .reverse()
    .map((metric) => ({
      time: metric.createdAt
        ? new Date(metric.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
        : 'Now',
      value: metric.metricValue ?? 0,
    }))
  const latestAvailability = chartData.length ? chartData[chartData.length - 1].value : null
  const selectedQuality = resourceQuality?.resourceId === selectedResourceId ? resourceQuality : null
  const schemaChangeCount = selectedQuality?.recentSchemaChanges?.length || 0
  const recentSchemaChanges = selectedQuality?.recentSchemaChanges?.slice(0, 3) || []
  const latestDataFields = []
  const seenMetricTypes = new Set()
  for (const metric of metricData) {
    if (!metric.metricType?.startsWith('DATA_') || seenMetricTypes.has(metric.metricType)) continue
    seenMetricTypes.add(metric.metricType)
    let metadata
    try {
      metadata = JSON.parse(metric.metadata || '{}')
    } catch {
      metadata = {}
    }
    if (!metadata || typeof metadata !== 'object') metadata = {}
    latestDataFields.push({
      label: metadata.jsonPath?.replace(/^\$\./, '') || metric.metricType.replace(/^DATA_/, '').toLowerCase().replaceAll('_', '.'),
      value: metric.metricValue,
      unit: metadata.unit || '',
    })
  }

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: '#f7f8fc', display: 'flex' }}>
      <Box component="aside" sx={{
        width: 232, flexShrink: 0, minHeight: '100vh', bgcolor: '#fff',
        borderRight: '1px solid #e8eaf0', px: 2, py: 2.5,
        display: { xs: 'none', md: 'flex' }, flexDirection: 'column',
      }}>
        <Stack direction="row" alignItems="center" spacing={1.25} px={1} mb={4}>
          <Box sx={{ width: 32, height: 32, borderRadius: 2, bgcolor: 'primary.main', color: '#fff', display: 'grid', placeItems: 'center', fontWeight: 800 }}>A</Box>
          <Typography variant="h6">AutoOps AI</Typography>
        </Stack>

        <Typography variant="caption" color="text.secondary" fontWeight={800} px={1.25} mb={1} sx={{ letterSpacing: 1 }}>WORKSPACE</Typography>
        <Stack spacing={0.5}>
          {navItems.map((label, index) => (
            <Button key={label} color={index === 0 ? 'primary' : 'inherit'}
              startIcon={<Box component="span" sx={{ width: 18, height: 18, borderRadius: '5px', border: '1.5px solid currentColor', opacity: index === 0 ? 1 : 0.65 }} />}
              sx={{ justifyContent: 'flex-start', px: 1.25, minHeight: 42, bgcolor: index === 0 ? 'primary.light' : 'transparent', color: index === 0 ? 'primary.main' : 'text.secondary' }}>
              {label}
            </Button>
          ))}
        </Stack>

        <Box sx={{ mt: 'auto' }}>
          <Button fullWidth variant="outlined" onClick={() => navigate('/resources/onboard')} sx={{ mb: 2 }}>Add resource</Button>
          <Stack direction="row" alignItems="center" spacing={1.25} px={0.5}>
            <Avatar sx={{ width: 34, height: 34, bgcolor: '#eeeeff', color: 'primary.main', fontSize: 13 }}>
              {(username || 'U')[0].toUpperCase()}
            </Avatar>
            <Box sx={{ minWidth: 0, flex: 1 }}>
              <Typography variant="body2" fontWeight={700} noWrap>{username || 'User'}</Typography>
              <Typography variant="caption" color="text.secondary">Personal workspace</Typography>
            </Box>
            <IconButton size="small" onClick={logout} disabled={signingOut} title="Sign out" aria-label="Sign out">
              <Box component="span" sx={{ fontSize: 16 }}>↗</Box>
            </IconButton>
          </Stack>
        </Box>
      </Box>

      <Box component="main" sx={{ flex: 1, minWidth: 0 }}>
        <Box component="header" sx={{ height: 72, px: { xs: 2.5, lg: 4 }, display: 'flex', alignItems: 'center', justifyContent: 'space-between', bgcolor: '#fff', borderBottom: '1px solid #e8eaf0' }}>
          <Box>
            <Typography variant="h4">Operations overview</Typography>
            <Typography variant="caption" color="text.secondary">Live performance across all resources</Typography>
          </Box>
          <Stack direction="row" spacing={1}>
            <Chip label="Live" size="small" sx={{ bgcolor: '#edf8f3', color: '#16865b', '&::before': { content: '""', width: 6, height: 6, borderRadius: '50%', bgcolor: '#22a06b', mr: 0.75 } }} />
            <Button onClick={logout} disabled={signingOut} sx={{ display: { xs: 'inline-flex', md: 'none' } }}>Sign out</Button>
          </Stack>
        </Box>

        <Box sx={{ px: { xs: 2.5, lg: 4 }, py: 3.5, maxWidth: 1480, mx: 'auto' }}>
          {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
          {progress && <Alert severity="info" sx={{ mb: 2 }}>{progress}</Alert>}

          <Grid container spacing={2} mb={2.5}>
            {[
              ['Total resources', resources.length, 'Across all environments'],
              ['Active resources', activeCount, `${resources.length ? Math.round(activeCount / resources.length * 100) : 0}% availability`],
              ['Open alerts', 0, 'No critical incidents'],
              ['Dashboards', dashboards.length, 'Generated this workspace'],
            ].map(([label, value, detail]) => (
              <Grid item xs={12} sm={6} lg={3} key={label}>
                <Card>
                  <CardContent sx={{ p: 2.25, '&:last-child': { pb: 2.25 } }}>
                    <Typography variant="body2" color="text.secondary" mb={1}>{label}</Typography>
                    <Typography variant="h3" mb={0.5}>{value}</Typography>
                    <Typography variant="caption" color="text.secondary">{detail}</Typography>
                  </CardContent>
                </Card>
              </Grid>
            ))}
          </Grid>

          <Grid container spacing={2}>
            {selectedResourceId && (
              <Grid item xs={12}>
                <Card>
                  <CardContent sx={{ p: 2.5 }}>
                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ xs: 'start', sm: 'center' }} justifyContent="space-between">
                      <Box>
                        <Typography variant="h6">Data trust</Typography>
                        <Typography variant="caption" color="text.secondary">
                          {selectedQuality?.lastSuccessfulPollAt
                            ? `Last successful check ${new Date(selectedQuality.lastSuccessfulPollAt).toLocaleString()}`
                            : 'Waiting for the first successful source check'}
                        </Typography>
                      </Box>
                      <Stack direction="row" spacing={1} alignItems="center">
                        <Chip
                          label={selectedQuality?.freshnessStatus || 'LOADING'}
                          color={selectedQuality?.freshnessStatus === 'FRESH' ? 'success' : selectedQuality?.freshnessStatus === 'STALE' ? 'error' : 'default'}
                          size="small"
                        />
                        <Chip
                          label={selectedQuality ? `${Object.keys(selectedQuality.schema || {}).length} fields tracked` : 'Schema loading'}
                          variant="outlined"
                          size="small"
                        />
                        {selectedQuality && <Chip label={`${schemaChangeCount} recent changes`} variant="outlined" size="small" />}
                      </Stack>
                    </Stack>
                    {recentSchemaChanges.length > 0 && (
                      <Stack spacing={0.75} mt={2}>
                        {recentSchemaChanges.map((event) => {
                          const added = Object.keys(event.changes?.added || {})
                          const removed = Object.keys(event.changes?.removed || {})
                          const changed = Object.keys(event.changes?.changedTypes || {})
                          const affectedPaths = [...added, ...removed, ...changed].slice(0, 4)
                          return (
                            <Typography key={event.id} variant="body2" color="text.secondary">
                              Schema changed {new Date(event.observedAt).toLocaleString()}
                              {affectedPaths.length ? ` · ${affectedPaths.join(', ')}` : ''}
                            </Typography>
                          )
                        })}
                      </Stack>
                    )}
                  </CardContent>
                </Card>
              </Grid>
            )}
            <Grid item xs={12} lg={8}>
              <Card sx={{ height: 360 }}>
                <CardContent sx={{ p: 3, height: '100%' }}>
                  <Stack direction="row" justifyContent="space-between" alignItems="start" mb={2}>
                    <Box><Typography variant="h6">System availability</Typography><Typography variant="caption" color="text.secondary">Last 12 hours</Typography></Box>
                    <Chip label={latestAvailability == null ? 'No data' : `${latestAvailability.toFixed(1)}%`} size="small" sx={{ bgcolor: '#edf8f3', color: '#16865b', fontWeight: 800 }} />
                  </Stack>
                  <Box sx={{ height: 270 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <AreaChart data={chartData} margin={{ top: 8, right: 8, left: -18, bottom: 0 }}>
                        <defs><linearGradient id="availability" x1="0" y1="0" x2="0" y2="1"><stop offset="5%" stopColor="#5b5bd6" stopOpacity={0.22}/><stop offset="95%" stopColor="#5b5bd6" stopOpacity={0}/></linearGradient></defs>
                        <CartesianGrid stroke="#eef0f5" vertical={false} />
                        <XAxis dataKey="time" axisLine={false} tickLine={false} tick={{ fill: '#8a90a3', fontSize: 12 }} dy={8} />
                        <YAxis domain={[0, 100]} axisLine={false} tickLine={false} tick={{ fill: '#8a90a3', fontSize: 12 }} tickFormatter={(value) => `${value}%`} />
                        <Tooltip contentStyle={{ borderRadius: 8, border: '1px solid #e8eaf0', boxShadow: '0 8px 24px rgba(23,25,39,.08)' }} />
                        <Area type="monotone" dataKey="value" stroke="#5b5bd6" strokeWidth={2.5} fill="url(#availability)" />
                      </AreaChart>
                    </ResponsiveContainer>
                  </Box>
                </CardContent>
              </Card>
            </Grid>

            <Grid item xs={12} lg={4}>
              <Card sx={{ height: 360 }}>
                <CardContent sx={{ p: 3 }}>
                  <Typography variant="h6" mb={2}>Recent resources</Typography>
                  <Stack spacing={1}>
                    {resources.slice(0, 5).map((resource) => (
                      <Box key={resource.id} sx={{ display: 'flex', alignItems: 'center', gap: 1.25, p: 1.25, borderRadius: 2, border: '1px solid #eef0f5' }}>
                        <Avatar sx={{ width: 34, height: 34, bgcolor: '#f0f0ff', color: 'primary.main', fontSize: 12 }}>{(resource.resourceName || 'R')[0]}</Avatar>
                        <Box sx={{ flex: 1, minWidth: 0 }}>
                          <Typography variant="body2" fontWeight={700} noWrap>{resource.resourceName}</Typography>
                          <Typography variant="caption" color="text.secondary" noWrap>{resource.resourceType}</Typography>
                        </Box>
                        <Box sx={{ width: 8, height: 8, borderRadius: '50%', bgcolor: resource.status === 'ACTIVE' ? '#22a06b' : '#aab0bf' }} />
                      </Box>
                    ))}
                    {!resources.length && <Typography variant="body2" color="text.secondary" py={4} textAlign="center">No resources onboarded yet.</Typography>}
                  </Stack>
                </CardContent>
              </Card>
            </Grid>

            <Grid item xs={12}>
              <Card>
                <CardContent sx={{ p: 3 }}>
                  <Typography variant="h6">Live data from API</Typography>
                  <Typography variant="caption" color="text.secondary">
                    Numeric values extracted from the latest response
                    {resources.find((resource) => resource.id === selectedResourceId)?.resourceName
                      ? ` · ${resources.find((resource) => resource.id === selectedResourceId).resourceName}`
                      : ''}
                  </Typography>
                  {latestDataFields.length ? (
                    <Grid container spacing={1.5} mt={1}>
                      {latestDataFields.slice(0, 12).map((field) => (
                        <Grid item xs={12} sm={6} md={3} key={field.label}>
                          <Box sx={{ p: 1.5, border: '1px solid #eef0f5', borderRadius: 2 }}>
                            <Typography variant="caption" color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>{field.label}</Typography>
                            <Typography variant="h6">{field.value ?? '—'}{field.unit ? ` ${field.unit}` : ''}</Typography>
                          </Box>
                        </Grid>
                      ))}
                    </Grid>
                  ) : (
                    <Typography variant="body2" color="text.secondary" py={2}>
                      No numeric values collected yet. The first update arrives after the next monitoring interval.
                    </Typography>
                  )}
                </CardContent>
              </Card>
            </Grid>

            <Grid item xs={12}>
              <Card>
                <CardContent sx={{ p: 3 }}>
                  <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ xs: 'start', sm: 'center' }} mb={2}>
                    <Box><Typography variant="h6">Resource health</Typography><Typography variant="caption" color="text.secondary">Monitor and manage connected services</Typography></Box>
                    <Button variant="outlined" onClick={() => navigate('/resources/onboard')}>Add resource</Button>
                  </Stack>
                  {resources.map((resource) => (
                    <Box key={resource.id} sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '1.6fr 1fr 1fr' }, alignItems: 'center', gap: 1.5, py: 1.5, borderTop: '1px solid #eef0f5' }}>
                      <Box><Typography variant="body2" fontWeight={700}>{resource.resourceName}</Typography><Typography variant="caption" color="text.secondary">{resource.resourceUrl}</Typography></Box>
                      <Chip label={resource.status} size="small" color={resource.status === 'ACTIVE' ? 'success' : 'default'} sx={{ justifySelf: { sm: 'start' } }} />
                      <Stack direction="row" spacing={1} justifyContent={{ xs: 'start', sm: 'end' }}>
                        <Button size="small" variant="text" onClick={() => { setRequestedResourceId(resource.id); loadDashboards(resource.id) }}>View</Button>
                        <Button size="small" variant="text" disabled={updatingResourceId !== null}
                          onClick={() => toggleMonitoring(resource)}>
                          {resource.status === 'ACTIVE' ? 'Pause monitoring' : 'Resume monitoring'}
                        </Button>
                        <Button size="small" variant="text" onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/generate/${resource.id}`)}>Generate</Button>
                      </Stack>
                    </Box>
                  ))}
                  {!resources.length && <Typography variant="body2" color="text.secondary" py={3}>Your connected resources will appear here.</Typography>}
                </CardContent>
              </Card>
            </Grid>

            {dashboards.map((dashboard) => (
              <Grid item xs={12} key={dashboard.id}>
                <Card>
                  <CardContent>
                    <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ xs: 'start', sm: 'center' }} gap={1}>
                      <Box><Typography variant="h6">{dashboard.dashboardName}</Typography><Typography variant="caption" color="text.secondary">{dashboard.status}</Typography></Box>
                      <Stack direction="row" spacing={1}>
                        <Button size="small" variant="outlined" onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/${dashboard.id}/refresh`)}>Refresh</Button>
                        <Button size="small" variant="text" onClick={() => action(`${API_ENDPOINTS.DASHBOARDS}/${dashboard.id}/regenerate`)}>Regenerate</Button>
                      </Stack>
                    </Stack>
                  </CardContent>
                </Card>
              </Grid>
            ))}
          </Grid>
        </Box>
      </Box>
    </Box>
  )
}

export default DashboardHub
