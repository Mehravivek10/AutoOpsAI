import { useCallback, useState } from 'react'
import { Alert, Box, Button, Card, CardActionArea, CardContent, Chip, Container, MenuItem, Stack, TextField, Typography } from '@mui/material'
import { Link } from 'react-router-dom'
import TimeRangeHistory from '../dashboard/components/TimeRangeHistory'
import useDashboardPolling from '../dashboard/useDashboardPolling'
import Brand from '../../shared/components/Brand'
import ThemeModeButton from '../../shared/components/ThemeModeButton'
import ApiClient from '../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'
import ROUTES from '../../routes/RouteConstants'

const dateTime = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })
const statusLabel = { AVAILABLE: 'Last poll passed', PARTIAL: 'Partial response', UNAVAILABLE: 'Feed unavailable' }

export default function LiveDataCatalog({ onThemeToggle }) {
  const [feeds, setFeeds] = useState(null)
  const [error, setError] = useState('')
  const [requestedFeed, setRequestedFeed] = useState(null)
  const [requestedMetric, setRequestedMetric] = useState(null)
  const selected = feeds?.find((feed) => feed.id === requestedFeed) ?? feeds?.find((feed) => feed.providerTimestamps) ?? feeds?.[0]
  const metric = selected?.metrics.find((item) => item.id === requestedMetric) ?? selected?.metrics[0]

  const load = useCallback(async (signal) => {
    try {
      const { data } = await ApiClient.get(API_ENDPOINTS.CATALOG, { signal })
      if (!signal.aborted) {
        setFeeds(data.data)
        setError('')
      }
    } catch (err) {
      if (!signal.aborted) setError(err.response?.data?.error || 'Unable to load the live data catalog.')
    }
  }, [])
  useDashboardPolling(load, true, 0)

  return (
    <Container maxWidth="lg" component="main" sx={{ py: { xs: 3, md: 5 } }}>
      <Stack gap={3}>
        <Stack direction="row" alignItems="center" justifyContent="space-between" flexWrap="wrap" gap={1.5}>
          <Brand />
          <Stack direction="row" flexWrap="wrap" gap={1}>
            <ThemeModeButton onClick={onThemeToggle} />
            <Button component={Link} to={ROUTES.DASHBOARD_HUB} variant="outlined" color="inherit">Workspace</Button>
          </Stack>
        </Stack>
        <Box>
          <Typography component="h1" variant="h2">Live data</Typography>
          <Typography color="text.secondary" mt={1}>Browse shared public feeds. Choose a feed and time range to see what AutoOpsAI collected.</Typography>
        </Box>
        {error && <Alert severity="error">{error}</Alert>}
        {!feeds && !error && <Typography>Loading feeds…</Typography>}
        <Box sx={{ display: 'grid', gap: 1.5, gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0, 1fr))', md: 'repeat(4, minmax(0, 1fr))' } }}>
          {feeds?.map((feed) => {
            const active = selected?.id === feed.id
            const status = !feed.collecting ? 'Collection paused' : statusLabel[feed.status?.outcome] ?? 'Waiting for first poll'
            return (
              <Card key={feed.id} variant="outlined" sx={{ borderColor: active ? 'primary.main' : 'divider' }}>
                <CardActionArea aria-pressed={active} sx={{ height: '100%', bgcolor: active ? 'action.selected' : 'transparent' }}
                  onClick={() => { setRequestedFeed(feed.id); setRequestedMetric(null) }}>
                  <CardContent>
                    <Typography variant="caption" color="text.secondary">{feed.provider}</Typography>
                    <Typography variant="h6" component="h2" mt={0.5}>{feed.name}</Typography>
                    <Chip sx={{ mt: 1 }} size="small" variant="outlined" label={status}
                      color={status === 'Last poll passed' ? 'success' : status === 'Feed unavailable' ? 'error' : 'default'} />
                  </CardContent>
                </CardActionArea>
              </Card>
            )
          })}
        </Box>
        {selected && metric && (
          <>
            <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ sm: 'center' }} gap={1.5}>
              <Box>
                <Typography variant="h3">{selected.name}</Typography>
                <Typography variant="body2" color="text.secondary">
                  {selected.status?.successfulAt
                    ? 'Last complete fetch · ' + dateTime.format(new Date(selected.status.successfulAt))
                    : 'Waiting for the first complete fetch.'}
                </Typography>
                <Typography variant="caption" color="text.secondary" display="block">
                  {selected.providerTimestamps ? 'Chart times are the provider’s model hours.' : 'Chart times are when AutoOpsAI fetched the feed.'}
                </Typography>
                <Button href={selected.sourceUrl} target="_blank" rel="noreferrer" size="small" sx={{ px: 0 }}>View source</Button>
              </Box>
              <TextField select label="Metric" value={metric.id} onChange={(event) => setRequestedMetric(event.target.value)}
                sx={{ minWidth: { sm: 225 } }}>
                {selected.metrics.map((item) => <MenuItem value={item.id} key={item.id}>{item.label}</MenuItem>)}
              </TextField>
            </Stack>
            <TimeRangeHistory url={API_ENDPOINTS.CATALOG_SERIES(selected.id)} params={{ metric: metric.id }} unit={metric.unit} />
          </>
        )}
      </Stack>
    </Container>
  )
}
