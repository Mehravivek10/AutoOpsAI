import { useCallback, useEffect, useState } from 'react'
import {
  Alert, Box, Button, Card, CardContent, Chip, Divider, MenuItem, Stack, TextField, Typography,
} from '@mui/material'
import { useTheme } from '@mui/material/styles'
import { CartesianGrid, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis } from 'recharts'
import ApiClient from '../../services/api/ApiClient'
import { API_BASE_URL } from '../../constants/ApiConstants'
import { useAuthStore } from '../../store/authStore'
import { chartTimestamp, chartTimeAxis } from '../../shared/format/chartTime'

const ranges = [[15, '15 minutes'], [60, '1 hour'], [1440, '24 hours'], [10080, '7 days'], [43200, '30 days']]
const when = (date) => new Date(date).toLocaleString()
const format = (value, unit) => value == null ? '—' : Number(value).toFixed(unit === '%' ? 2 : 0) + unit
const row = { xs: 'column', sm: 'row' }

function useUpdates(path, refresh) {
  const token = useAuthStore((state) => state.session?.accessToken)
  const [live, setLive] = useState(false)
  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    let retry
    async function connect() {
      try {
        const response = await fetch(API_BASE_URL.replace(/\/$/, '') + path + '/events', {
          signal, headers: { Authorization: 'Bearer ' + token, Accept: 'text/event-stream' },
        })
        if (!response.ok) throw Error('Stream unavailable')
        const reader = response.body.pipeThrough(new TextDecoderStream()).getReader()
        let buffer = ''
        while (!signal.aborted) {
          const { value, done } = await reader.read()
          if (done) break
          const frames = (buffer + value).split(/\r?\n\r?\n/)
          buffer = frames.pop()
          if (frames.some((frame) => frame.includes('event:refresh'))) {
            setLive(true)
            refresh()
          }
        }
      } catch {
        // Normal disconnects, session renewal and proxy timeouts reconnect below.
      } finally {
        if (!signal.aborted) {
          setLive(false)
          retry = setTimeout(connect, 5000)
        }
      }
    }
    void connect()
    const fallback = setInterval(refresh, 60000)
    return () => { controller.abort(); clearTimeout(retry); clearInterval(fallback) }
  }, [path, token, refresh])
  return live
}

function Availability({ points, minutes, end }) {
  const theme = useTheme()
  if (!points.length) return <Typography color="text.secondary">No completed HTTP checks in this range.</Typography>
  const start = end - minutes * 60000
  return (
    <Box height={210} minWidth={0}>
      <ResponsiveContainer>
        <ScatterChart margin={{ top: 10, right: 24, bottom: 6 }}>
          <CartesianGrid stroke={theme.palette.divider} vertical={false} />
          <XAxis type="number" dataKey="time" domain={[Math.min(start, points[0].time), end]}
            tickFormatter={chartTimeAxis(start, end)} minTickGap={28} tick={{ fontSize: 11 }} />
          <YAxis type="number" dataKey="availability" domain={[0, 100]} unit="%" tick={{ fontSize: 11 }} />
          <Tooltip content={({ payload }) => {
            const point = payload?.[0]?.payload
            return point ? <Card variant="outlined" sx={{ p: 1.5 }}>
              <Typography variant="caption">{chartTimestamp(point.time)}</Typography>
              <Typography>{format(point.availability, '%')} · {point.checks} checks</Typography>
            </Card> : null
          }} />
          <Scatter data={points} fill={theme.palette.primary.main} isAnimationActive={false} />
        </ScatterChart>
      </ResponsiveContainer>
    </Box>
  )
}

function Incident({ item, path, edit, refresh }) {
  const [open, setOpen] = useState(false)
  const [events, setEvents] = useState([])
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const url = path + '/incidents/' + item.id
  useEffect(() => {
    if (!open) return
    const controller = new AbortController()
    ApiClient.get(url + '/timeline', { signal: controller.signal })
      .then(({ data }) => { if (!controller.signal.aborted) setEvents(data.data) })
      .catch(() => { if (!controller.signal.aborted) setError('Could not load timeline.') })
    return () => controller.abort()
  }, [open, url, item])
  async function act(action) {
    setPending(true)
    setError('')
    try {
      await ApiClient.post(url + '/' + action)
      refresh()
    } catch (err) {
      setError(err.response?.data?.error || 'Incident update failed.')
    } finally { setPending(false) }
  }
  return (
    <Box py={1}>
      <Stack direction={row} alignItems={{ sm: 'center' }} gap={1} flexWrap="wrap">
        <Chip size="small" label={item.resolved_at ? 'Resolved' : item.acknowledged_at ? 'Acknowledged' : item.severity} />
        <Typography fontWeight={600}>{[item.service, item.monitor].filter(Boolean).join(' / ')}</Typography>
        <Button onClick={() => setOpen(!open)} aria-expanded={open}>{open ? 'Hide timeline' : 'Timeline'}</Button>
        {edit && !item.resolved_at && <>
          {!item.acknowledged_at && <Button disabled={pending} onClick={() => act('acknowledge')}>Acknowledge</Button>}
          <Button variant="outlined" disabled={pending} onClick={() => act('resolve')}>Resolve</Button>
        </>}
      </Stack>
      <Typography variant="body2" color="text.secondary">
        Started {when(item.started_at)} · {item.observations} failures {item.resolved_at && ' · Ended ' + when(item.resolved_at)}
      </Typography>
      {error && <Alert severity="error">{error}</Alert>}
      {open && <Stack mt={1} pl={2} borderLeft={2} borderColor="primary.main" maxHeight={230} overflow="auto">
        {events.map((event, index) => <Typography key={index} variant="body2">
          {when(event.occurred_at)} · {event.event} {event.http_status && 'HTTP ' + event.http_status}
        </Typography>)}
      </Stack>}
    </Box>
  )
}

export default function Reliability({ workspace }) {
  const { organization, catalog } = workspace
  const path = '/api/v1/organizations/' + organization.id
  const [project, setProject] = useState('')
  const [environment, setEnvironment] = useState('')
  const [minutes, setMinutes] = useState(1440)
  const [revision, setRevision] = useState(0)
  const [result, setResult] = useState(null)
  const [failed, setFailed] = useState(false)
  const refresh = useCallback(() => setRevision((previous) => previous + 1), [])
  const live = useUpdates(path, refresh)
  const key = [path, project, environment, minutes].join('/')
  const data = result?.key === key ? result.data : null
  useEffect(() => {
    const controller = new AbortController()
    const params = { project: project || undefined, environment: environment || undefined, minutes }
    ApiClient.get(path + '/overview', { params, signal: controller.signal }).then(({ data }) => {
      if (!controller.signal.aborted) {
        setResult({ key, data: data.data, end: Date.now() })
        setFailed(false)
      }
    }).catch(() => {
      if (!controller.signal.aborted) { setFailed(true); setResult(null) }
    })
    return () => controller.abort()
  }, [key, path, project, environment, minutes, revision])
  const counts = (health) => data.services.filter((s) => s.health === health).length
  const metrics = data ? [
    ['Services', data.services.length], ['Healthy', counts('HEALTHY')], ['Degraded', counts('DEGRADED')],
    ['Unavailable', counts('UNAVAILABLE')], ['Active monitors', data.monitors.filter((m) => m.health !== 'PAUSED').length],
    ['Availability', format(data.stats.availability, '%')], ['Average latency', format(data.stats.average, ' ms')],
    ['P95 latency', format(data.stats.p95, ' ms')], ['Active incidents', data.activeIncidents],
  ] : []
  return (
    <Card variant="outlined" component="section">
      <CardContent>
        <Stack spacing={2}>
          <Stack direction="row" alignItems="center" gap={1}>
            <Typography variant="h3">Reliability overview</Typography>
            <Chip size="small" color={live ? 'primary' : 'default'} label={live ? 'Live' : 'Reconnecting'} />
            <Button sx={{ ml: 'auto' }} onClick={refresh}>Refresh</Button>
          </Stack>
          <Stack direction={row} gap={1}>
            <TextField fullWidth select label="Project filter" value={project} SelectProps={{ displayEmpty: true }}
              InputLabelProps={{ shrink: true }} onChange={(e) => { setProject(e.target.value); setEnvironment('') }}>
              <MenuItem value="">All projects</MenuItem>
              {catalog.projects.map((p) => <MenuItem key={p.id} value={p.id}>{p.name}</MenuItem>)}
            </TextField>
            <TextField fullWidth select label="Environment filter" value={environment} SelectProps={{ displayEmpty: true }}
              InputLabelProps={{ shrink: true }} onChange={(e) => setEnvironment(e.target.value)}>
              <MenuItem value="">All environments</MenuItem>
              {catalog.environments.filter((e) => !project || e.projectId === project).map((e) =>
                <MenuItem key={e.id} value={e.id}>{e.name}</MenuItem>)}
            </TextField>
            <TextField fullWidth select label="History range" value={minutes} onChange={(e) => setMinutes(e.target.value)}>
              {ranges.map(([value, label]) => <MenuItem key={value} value={value}>{label}</MenuItem>)}
            </TextField>
          </Stack>
          {failed && <Alert severity="error">Unable to load monitoring data. Check your access and retry.</Alert>}
          {!data && !failed && <Typography role="status">Loading checks…</Typography>}
          {data && <>
            <Box display="grid" gridTemplateColumns={{ xs: 'repeat(2, 1fr)', md: 'repeat(3, 1fr)' }} gap={1}>
              {metrics.map(([label, number]) => <Box key={label} sx={{ bgcolor: 'background.default', borderRadius: 2, p: 1.5 }}>
                <Typography variant="body2" color="text.secondary">{label}</Typography>
                <Typography variant="h5" sx={{ fontVariantNumeric: 'tabular-nums' }}>{number}</Typography>
              </Box>)}
            </Box>
            <Typography variant="body2" color="text.secondary">
              Current health · {counts('UNKNOWN')} unknown · {counts('PAUSED')} paused services. History covers {data.stats.checks} HTTP responses.
            </Typography>
            <Stack direction="row" flexWrap="wrap" gap={1}>
              {data.monitors.map((m) => <Chip key={m.resource_id} size="small" variant="outlined"
                label={m.monitor + ' · ' + m.health.toLowerCase()} />)}
            </Stack>
            <Typography variant="h6">Synthetic availability</Typography>
            <Availability points={data.history} minutes={minutes} end={result.end} />
            <Divider />
            <Typography variant="h6">Incidents</Typography>
            {!data.incidents.length && <Typography color="text.secondary">No active or recently resolved incidents.</Typography>}
            {data.incidents.map((item) => <Incident key={item.id} item={item} path={path}
              edit={organization.role !== 'VIEWER'} refresh={refresh} />)}
            <Divider />
            <Typography variant="h6">Recent monitoring failures</Typography>
            {!data.failures.length && <Typography color="text.secondary">No failures in this range.</Typography>}
            {data.failures.map((f, i) => <Stack key={i} direction={row} gap={1} justifyContent="space-between">
              <Typography variant="body2">{f.monitor} · {f.outcome === 'INFRA' ? 'Check inconclusive' : 'HTTP ' + f.http_status}</Typography>
              <Typography variant="body2" color="text.secondary">{when(f.observed_at)}</Typography>
            </Stack>)}
          </>}
        </Stack>
      </CardContent>
    </Card>
  )
}
