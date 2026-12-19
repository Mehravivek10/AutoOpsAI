import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert, AppBar, Box, Button, Card, CardContent, Chip, Grid, Pagination,
  Stack, Switch, FormControlLabel, TextField, Toolbar, Typography,
} from '@mui/material'
import { createTheme, ThemeProvider } from '@mui/material/styles'
import { Link, useLocation } from 'react-router-dom'
import SockJS from 'sockjs-client'
import { Client } from '@stomp/stompjs'
import ApiClient from '../../../services/api/ApiClient'
import { signOut } from '../../../services/api/SessionService'
import { useAuthStore } from '../../../store/authStore'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import { API_BASE_URL } from '../../../constants/ApiConstants'
import theme from '../../../theme/theme'
import ROUTES from '../../../routes/RouteConstants'
import HomeButton from '../../../shared/components/HomeButton'
import MetricsPanel from '../components/MetricsPanel'
import FeedChecksPanel from '../components/FeedChecksPanel'
import useDashboardPolling from '../useDashboardPolling'

const PAGE_SIZE = 20
const dateTime = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

function readMode() {
  try {
    const saved = localStorage.getItem('autoops-dashboard-theme')
    if (saved === 'light' || saved === 'dark') return saved
  } catch {
    // Theme selection remains available in memory if browser storage is disabled.
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

function monitoringTheme(mode) {
  const palette = mode === 'dark'
    ? {
        mode, primary: { main: '#aca4ff', contrastText: '#16112e' },
        background: { default: '#10121f', paper: '#191d2c' },
      }
    : {
        mode, primary: { main: '#4940c5', contrastText: '#ffffff' },
        background: { default: '#f4f5fb', paper: '#ffffff' },
      }
  return createTheme({
    palette, typography: theme.typography, shape: { borderRadius: 12 },
    components: {
      MuiButton: { defaultProps: { disableElevation: true } },
      MuiCard: { styleOverrides: { root: { backgroundImage: 'none' } } },
      MuiTextField: { defaultProps: { size: 'small' } },
    },
  })
}

function formatTime(value) {
  const timestamp = typeof value === 'number' ? value : Date.parse(value)
  return Number.isFinite(timestamp) ? dateTime.format(timestamp) : '—'
}

function StatusChip({ status }) {
  return <Chip size="small" color={status === 'ACTIVE' || status === 'FRESH' ? 'success' : status === 'STALE' || status === 'FAILED' ? 'error' : 'default'}
    label={status?.toLowerCase().replaceAll('_', ' ') || 'unknown'} sx={{ textTransform: 'capitalize' }} />
}

export default function DashboardHub() {
  const location = useLocation()
  const { accessToken, username } = useAuthStore((state) => state.session)
  const [mode, setMode] = useState(readMode)
  const workspaceTheme = useMemo(() => monitoringTheme(mode), [mode])
  const [page, setPage] = useState(1)
  const [listing, setListing] = useState(null)
  const [search, setSearch] = useState('')
  const [requestedId, setRequestedId] = useState(location.state?.resourceId ?? '')
  const [snapshot, setSnapshot] = useState(null)
  const [autoRefresh, setAutoRefresh] = useState(true)
  const [refreshVersion, setRefreshVersion] = useState(0)
  const [notice, setNotice] = useState(null)
  const [progress, setProgress] = useState(null)
  const [busy, setBusy] = useState(false)
  const [signingOut, setSigningOut] = useState(false)
  const rows = listing?.page === page ? listing.resources : []
  const resource = rows.find((row) => row.id === requestedId) || rows[0]
  const resourceId = resource?.id
  const selected = snapshot?.id === resourceId ? snapshot : null
  const selectedProgress = progress?.resourceId === resourceId ? progress : null
  const visibleResources = rows.filter((row) =>
    [row.resourceName, row.resourceType, row.resourceUrl].some((value) => value?.toLowerCase().includes(search.trim().toLowerCase())),
  )

  useEffect(() => {
    const controller = new AbortController()
    ApiClient.get(API_ENDPOINTS.RESOURCES, {
      params: { page: page - 1, size: PAGE_SIZE, sort: 'createdAt,desc' },
      signal: controller.signal,
    }).then(({ data }) => {
      if (!controller.signal.aborted) {
        setListing({ page, resources: data.data.content, total: data.data.totalElements, pages: data.data.totalPages })
      }
    }).catch((error) => {
      if (!controller.signal.aborted) {
        setNotice({ severity: 'error', text: error.response?.data?.error || 'Unable to load your resources.' })
      }
    })
    return () => controller.abort()
  }, [page])

  const load = useCallback(async (signal) => {
    if (!resourceId) return
    const endpoints = [
      ['samples', API_ENDPOINTS.RESOURCE_METRICS(resourceId)],
      ['quality', API_ENDPOINTS.RESOURCE_QUALITY(resourceId)],
      ['dashboards', API_ENDPOINTS.DASHBOARDS + '/resource/' + resourceId],
    ]
    const results = await Promise.allSettled(endpoints.map(([, url]) => ApiClient.get(url, { signal })))
    if (signal.aborted) return
    setSnapshot((previous) => {
      const next = previous?.id === resourceId ? { ...previous } : { id: resourceId }
      next.failed = []
      results.forEach((result, index) => {
        const field = endpoints[index][0]
        if (result.status === 'fulfilled') next[field] = result.value.data.data
        else next.failed.push(field)
      })
      if (!next.failed.length) next.refreshedAt = Date.now()
      return next
    })
  }, [resourceId])

  useDashboardPolling(load, autoRefresh, refreshVersion)

  useEffect(() => {
    if (!accessToken) return undefined

    const stomp = new Client({
      webSocketFactory: () => new SockJS(new URL('/ws', new URL(API_BASE_URL, window.location.origin)).toString()),
      connectHeaders: { Authorization: 'Bearer ' + accessToken },
      reconnectDelay: 5000,
      onConnect: () => {
        stomp.subscribe('/user/queue/dashboard-progress', (message) => {
          const event = JSON.parse(message.body)
          setProgress(event)
          if (autoRefresh && event.status === 'COMPLETED') {
            setRefreshVersion((current) => current + 1)
          }
        })
      },
    })
    stomp.activate()
    return () => { void stomp.deactivate() }
  }, [accessToken, autoRefresh])

  function changeTheme() {
    const next = mode === 'dark' ? 'light' : 'dark'
    setMode(next)
    try {
      localStorage.setItem('autoops-dashboard-theme', next)
    } catch {
      // The current view still uses the selected theme.
    }
  }

  async function runAction(request, successMessage) {
    setBusy(true)
    setNotice(null)
    try {
      await request()
      setNotice({ severity: 'success', text: successMessage })
      setRefreshVersion((current) => current + 1)
    } catch (error) {
      setNotice({ severity: 'error', text: error.response?.data?.error || 'The action failed. Try again.' })
    } finally {
      setBusy(false)
    }
  }

  function toggleMonitoring() {
    const action = resource.status === 'ACTIVE' ? 'disable' : 'enable'
    const id = resource.id
    return runAction(async () => {
      const { data } = await ApiClient.patch(API_ENDPOINTS.RESOURCES + '/' + id + '/' + action)
      setListing((previous) => previous ? {
        ...previous, resources: previous.resources.map((row) => row.id === id ? data.data : row),
      } : previous)
    }, action === 'disable' ? 'Monitoring paused.' : 'Monitoring resumed.')
  }

  function applyChecks(updated) {
    setListing((previous) => previous ? {
      ...previous, resources: previous.resources.map((row) => row.id === updated.id ? updated : row),
    } : previous)
    setSnapshot((previous) => previous?.id === updated.id && previous.quality?.feedChecks ? {
      ...previous,
      quality: { ...previous.quality, feedChecks: { ...previous.quality.feedChecks, state: null } },
    } : previous)
    setRefreshVersion((current) => current + 1)
  }

  async function logout() {
    setSigningOut(true)
    try {
      await signOut()
    } catch (error) {
      setNotice({ severity: 'error', text: error.response?.data?.error || 'Could not sign out. Try again.' })
      setSigningOut(false)
    }
  }

  const quality = selected?.quality
  const dashboards = selected?.dashboards || []

  return (
    <ThemeProvider theme={workspaceTheme}>
      <Box sx={{ minHeight: '100vh', bgcolor: 'background.default', color: 'text.primary' }}>
        <AppBar position="sticky" color="inherit" elevation={0} sx={{ bgcolor: 'background.paper', borderBottom: '1px solid', borderColor: 'divider' }}>
          <Toolbar sx={{ flexWrap: 'wrap', justifyContent: 'space-between', gap: 1, py: 1.25, width: '100%', maxWidth: 1480, mx: 'auto' }}>
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Box sx={{ bgcolor: 'primary.main', color: 'primary.contrastText', px: 1.25, py: 0.65, borderRadius: 2, fontWeight: 800 }}>A</Box>
              <Typography fontWeight={800}>AutoOpsAI</Typography>
            </Stack>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
              <HomeButton />
              <Button color="inherit" variant="outlined" onClick={changeTheme}>{mode === 'dark' ? 'Light mode' : 'Dark mode'}</Button>
              <Button color="inherit" onClick={logout} disabled={signingOut}>Sign out</Button>
            </Stack>
          </Toolbar>
        </AppBar>

        <Box component="main" sx={{ maxWidth: 1480, mx: 'auto', px: { xs: 2, sm: 3, lg: 4 }, py: { xs: 3, md: 4 } }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} alignItems={{ sm: 'center' }} justifyContent="space-between" gap={2} mb={3}>
            <Box>
              <Typography variant="h2" component="h1">Monitoring workspace</Typography>
              <Typography variant="body2" color="text.secondary">{username}</Typography>
            </Box>
            <Button component={Link} to={ROUTES.RESOURCE_ONBOARD} variant="contained" sx={{ alignSelf: { xs: 'flex-start', sm: 'auto' } }}>
              Add resource
            </Button>
          </Stack>
          {notice && <Alert severity={notice.severity} onClose={() => setNotice(null)} sx={{ mb: 2 }}>{notice.text}</Alert>}

          <Grid container spacing={2.5} alignItems="start">
            <Grid item xs={12} md={4} lg={3}>
              <Card variant="outlined">
                <CardContent sx={{ p: 2 }}>
                  <Stack direction="row" alignItems="center" justifyContent="space-between" mb={2}>
                    <Typography variant="h3">Resources</Typography>
                    {listing && <Chip size="small" variant="outlined" label={listing.total} />}
                  </Stack>
                  <TextField fullWidth label="Search listed resources" value={search} onChange={(event) => setSearch(event.target.value)} />
                  <Stack spacing={1} mt={1.5}>
                    {visibleResources.map((row) => (
                      <Button key={row.id} onClick={() => setRequestedId(row.id)} aria-pressed={resourceId === row.id}
                        sx={{
                          display: 'block', textAlign: 'left', width: '100%', minWidth: 0, px: 1.25, py: 1,
                          border: '1px solid', borderColor: resourceId === row.id ? 'primary.main' : 'divider',
                          bgcolor: resourceId === row.id ? 'action.selected' : 'transparent',
                          color: 'text.primary',
                        }}
                      >
                        <Typography variant="body2" fontWeight={750} noWrap>{row.resourceName}</Typography>
                        <Typography variant="caption" color="text.secondary">{row.resourceType} · {row.status?.toLowerCase()}</Typography>
                      </Button>
                    ))}
                    {!visibleResources.length && (
                      <Typography variant="body2" color="text.secondary" py={2}>
                        {!listing ? 'Waiting for resources' : rows.length ? 'No matching resources on this page.' : 'No resources on this page.'}
                      </Typography>
                    )}
                  </Stack>
                  {listing?.pages > 1 && <Pagination count={listing.pages} page={page} size="small"
                    onChange={(_, next) => setPage(next)} sx={{ mt: 2 }} />}
                </CardContent>
              </Card>
            </Grid>

            <Grid item xs={12} md={8} lg={9}>
              {!resource ? (
                <Card variant="outlined">
                  <CardContent sx={{ p: { xs: 3, md: 5 } }}>
                    <Typography variant="h3">{!listing ? 'Loading workspace' : 'Choose a resource to explore'}</Typography>
                    <Typography variant="body2" color="text.secondary" mt={1}>
                      {listing?.total === 0 ? 'Add a website or a public JSON API to see metrics here.' : 'Metrics appear here for the selected resource.'}
                    </Typography>
                    {listing?.total === 0 && <Button component={Link} to={ROUTES.RESOURCE_ONBOARD} sx={{ mt: 2 }} variant="outlined">Browse data sources</Button>}
                  </CardContent>
                </Card>
              ) : (
                <Stack spacing={2}>
                  <Card variant="outlined">
                    <CardContent sx={{ p: { xs: 2, md: 3 } }}>
                      <Stack direction={{ xs: 'column', xl: 'row' }} spacing={2} justifyContent="space-between">
                        <Box sx={{ minWidth: 0 }}>
                          <Stack direction="row" spacing={1} alignItems="center" useFlexGap flexWrap="wrap">
                            <Typography variant="h3">{resource.resourceName}</Typography>
                            <StatusChip status={resource.status} />
                          </Stack>
                          <Typography variant="caption" color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>{resource.resourceUrl}</Typography>
                        </Box>
                        <Stack direction="row" alignItems="center" gap={1} useFlexGap flexWrap="wrap">
                          <FormControlLabel label="Auto-refresh view" control={<Switch size="small" checked={autoRefresh}
                            onChange={(_, checked) => setAutoRefresh(checked)} />} sx={{ mr: 0 }} />
                          <Button size="small" onClick={() => setRefreshVersion((value) => value + 1)}>Refresh now</Button>
                          <Button size="small" variant="outlined" disabled={busy} onClick={toggleMonitoring}>
                            {resource.status === 'ACTIVE' ? 'Pause monitoring' : 'Resume monitoring'}
                          </Button>
                        </Stack>
                      </Stack>
                      <Typography variant="caption" color="text.secondary" display="block" mt={1}>
                        {selected?.refreshedAt ? 'View updated ' + formatTime(selected.refreshedAt) : 'Waiting for dashboard data'}
                      </Typography>
                    </CardContent>
                  </Card>
                  {selected?.failed?.length > 0 && <Alert severity="warning">Some dashboard data is unavailable. Refresh to try again.</Alert>}

                  {resource.resourceType === 'API' &&
                    <FeedChecksPanel key={'feed-checks-' + resourceId} resource={resource} view={quality?.feedChecks} onSaved={applyChecks} />}

                  <MetricsPanel key={'metrics-' + resourceId} resource={resource} samples={selected?.samples || []}
                    autoRefresh={autoRefresh} refreshVersion={refreshVersion} loading={!selected}
                    loadError={selected?.failed?.includes('samples') ? 'Could not load samples for this resource.' : ''} />

                  <Card variant="outlined">
                    <CardContent sx={{ p: { xs: 2, md: 3 } }}>
                      <Stack direction="row" spacing={1} alignItems="center" mb={1}>
                        <Typography variant="h3">Poll activity &amp; schema</Typography>
                        {quality && <StatusChip status={quality.freshnessStatus} />}
                      </Stack>
                      <Typography variant="body2" color="text.secondary">
                        {quality?.lastSuccessfulPollAt
                          ? 'Last successful check · ' + formatTime(quality.lastSuccessfulPollAt)
                          : 'Waiting for the first successful check.'}
                      </Typography>
                      {quality?.schemaObservedAt && (
                        <Box component="details" sx={{ mt: 2, '& summary': { cursor: 'pointer', fontWeight: 700 } }}>
                          <summary>Tracked schema · {Object.keys(quality.schema).length} fields</summary>
                          <Box component="dl" sx={{ display: 'grid', gridTemplateColumns: 'minmax(0, 2fr) minmax(0, 1fr)', gap: 0.75, maxHeight: 240, overflow: 'auto', overflowWrap: 'anywhere' }}>
                            {Object.entries(quality.schema).map(([path, fieldType]) => (
                              <Box key={path} sx={{ display: 'contents' }}>
                                <Typography component="dt" variant="body2">{path}</Typography>
                                <Typography component="dd" variant="body2" color="text.secondary" sx={{ m: 0 }}>{fieldType}</Typography>
                              </Box>
                            ))}
                          </Box>
                        </Box>
                      )}
                      {quality?.recentSchemaChanges?.slice(0, 3).map((change) => {
                        const affected = ['added', 'removed', 'changedTypes']
                          .flatMap((kind) => Object.keys(change.changes?.[kind] || {})).slice(0, 4)
                        return (
                          <Typography key={change.id} variant="body2" mt={1.5} sx={{ overflowWrap: 'anywhere' }}>
                            {change.severity} schema change · {formatTime(change.observedAt)}
                            {affected.length > 0 && ' · ' + affected.join(', ')}
                          </Typography>
                        )
                      })}
                    </CardContent>
                  </Card>

                  <Card variant="outlined">
                    <CardContent sx={{ p: { xs: 2, md: 3 } }}>
                      <Typography variant="h3" mb={1}>Generated dashboards</Typography>
                      {selectedProgress && <Alert severity={selectedProgress.status === 'FAILED' ? 'error' : 'info'} sx={{ mb: 1.5 }}>
                        {selectedProgress.message || selectedProgress.status}
                      </Alert>}
                      {!dashboards.length && <Typography variant="body2" color="text.secondary">
                        Dashboard generation begins after onboarding.
                      </Typography>}
                      {selected?.dashboards && !dashboards.length && <Button disabled={busy} sx={{ mt: 1 }}
                        onClick={() => runAction(() => ApiClient.post(API_ENDPOINTS.DASHBOARDS + '/generate/' + resourceId), 'Generation request submitted.')}>
                        Generate dashboard
                      </Button>}
                      {dashboards.map((dashboard) => (
                        <Stack key={dashboard.id} direction={{ xs: 'column', sm: 'row' }} gap={1}
                          justifyContent="space-between" sx={{ py: 1.5, borderBottom: '1px solid', borderColor: 'divider' }}>
                          <Box>
                            <Typography fontWeight={750}>{dashboard.dashboardName}</Typography>
                            <StatusChip status={dashboard.status} />
                          </Box>
                          <Stack direction="row" spacing={1}>
                            <Button size="small" disabled={busy} onClick={() => runAction(
                              () => ApiClient.post(API_ENDPOINTS.DASHBOARDS + '/' + dashboard.id + '/refresh'), 'Refresh request submitted.',
                            )}>Refresh</Button>
                            <Button size="small" disabled={busy} onClick={() => runAction(
                              () => ApiClient.post(API_ENDPOINTS.DASHBOARDS + '/' + dashboard.id + '/regenerate'), 'Regeneration request submitted.',
                            )}>Regenerate</Button>
                          </Stack>
                        </Stack>
                      ))}
                    </CardContent>
                  </Card>
                </Stack>
              )}
            </Grid>
          </Grid>
        </Box>
      </Box>
    </ThemeProvider>
  )
}
