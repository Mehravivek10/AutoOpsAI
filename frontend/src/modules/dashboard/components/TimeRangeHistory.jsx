import { useCallback, useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Chip, MenuItem, Skeleton, Stack, TextField, Typography } from '@mui/material'
import { useTheme } from '@mui/material/styles'
import { CartesianGrid, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis } from 'recharts'
import ApiClient from '../../../services/api/ApiClient'
import { chartTimeAxis, chartTimestamp } from '../../../shared/format/chartTime'
import { metricColor } from '../../../theme/chartColors'
import useDashboardPolling from '../useDashboardPolling'

const ranges = [
  { label: 'Last hour', hours: 1 }, { label: 'Last 24 hours', hours: 24 },
  { label: 'Last 7 days', hours: 168 }, { label: 'Last 30 days', hours: 720 },
]
const hourMs = 3_600_000
const valueFormat = new Intl.NumberFormat(undefined, { maximumFractionDigits: 3 })

export default function TimeRangeHistory({ url, params, unit, autoRefresh = true, refreshVersion = 0 }) {
  const [period, setPeriod] = useState(24)
  const [dates, setDates] = useState({ from: '', to: '' })
  const [custom, setCustom] = useState(null)
  const [dateError, setDateError] = useState('')
  const [result, setResult] = useState(null)
  const theme = useTheme()
  const activeRange = period === 'custom' ? custom : period
  const requestKey = JSON.stringify([url, params, activeRange])
  const current = result?.key === requestKey ? result : null

  const load = useCallback(async (signal) => {
    const [endpoint, context, range] = JSON.parse(requestKey)
    if (!endpoint || !range) return
    const now = Date.now()
    const from = typeof range === 'number' ? new Date(now - range * hourMs).toISOString() : range.from
    const to = typeof range === 'number' ? new Date(now).toISOString() : range.to
    try {
      const { data } = await ApiClient.get(endpoint, { params: { ...context, from, to }, signal })
      if (!signal.aborted) setResult({ key: requestKey, series: data.data })
    } catch (error) {
      if (!signal.aborted) setResult({ key: requestKey, error: error.response?.data?.error || 'History is temporarily unavailable.' })
    }
  }, [requestKey])

  useDashboardPolling(load, autoRefresh && period !== 'custom', refreshVersion)

  function applyDates(event) {
    event.preventDefault()
    const from = Date.parse(dates.from)
    const to = Date.parse(dates.to)
    if (!Number.isFinite(from) || !Number.isFinite(to) || to <= from || to - from > 720 * hourMs || to > Date.now()) {
      setDateError('Choose a past time range of up to 30 days.')
      return
    }
    setDateError('')
    setCustom({ from: new Date(from).toISOString(), to: new Date(to).toISOString() })
  }

  const series = current?.series
  const axisTime = chartTimeAxis(Date.parse(series?.from), Date.parse(series?.to))
  const points = (series?.points ?? []).map((point) => ({ ...point, time: Date.parse(point.at) }))
  const display = (value) => valueFormat.format(value) + (unit ? ' ' + unit : '')
  const count = points.reduce((sum, point) => sum + point.count, 0)

  return (
    <Card variant="outlined">
      <CardContent sx={{ p: { xs: 2, md: 3 } }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" gap={1.5} mb={1.5}>
          <Typography variant="h3">Time-range history</Typography>
          <TextField label="Time range" select value={period} onChange={(event) => { setPeriod(event.target.value); setDateError('') }}
            sx={{ minWidth: 152 }}>
            {ranges.map(({ label, hours }) => <MenuItem value={hours} key={hours}>{label}</MenuItem>)}
            <MenuItem value="custom">Custom range</MenuItem>
          </TextField>
        </Stack>
        {period === 'custom' && (
          <Stack component="form" onSubmit={applyDates} direction={{ xs: 'column', sm: 'row' }} gap={1.25} mb={2}>
            {['from', 'to'].map((name) => (
              <TextField key={name} label={name === 'from' ? 'From (local time)' : 'To (local time)'} type="datetime-local"
                InputLabelProps={{ shrink: true }} value={dates[name]} required fullWidth
                onChange={(event) => setDates({ ...dates, [name]: event.target.value })} />
            ))}
            <Button type="submit" variant="contained" sx={{ flexShrink: 0 }}>Apply range</Button>
          </Stack>
        )}
        {dateError && <Alert severity="warning">{dateError}</Alert>}
        {current?.error && <Alert severity="warning">{current.error}</Alert>}
        {activeRange && !current && <Skeleton height={220} variant="rounded" aria-label="Loading history" />}
        {series && points.length === 0 && <Typography color="text.secondary" py={3}>No samples were collected in this range.</Typography>}
        {points.length > 0 && (
          <>
            <Stack direction="row" gap={1} flexWrap="wrap" mb={1.5}>
              <Chip size="small" variant="outlined" label={count + (count === 1 ? ' sample' : ' samples')} />
              <Chip size="small" variant="outlined" label={series.bucketSeconds + ' s buckets'} />
            </Stack>
            <Box sx={{ height: { xs: 235, md: 280 }, minWidth: 0 }}>
              <ResponsiveContainer width="100%" height="100%">
                <ScatterChart accessibilityLayer margin={{ left: 0, right: 25, top: 10, bottom: 4 }}>
                  <CartesianGrid vertical={false} stroke={theme.palette.divider} strokeDasharray="4 4" />
                  <XAxis dataKey="time" type="number" domain={[Math.min(Date.parse(series.from), points[0].time), Date.parse(series.to)]}
                    tickFormatter={axisTime} minTickGap={30} tick={{ fill: theme.palette.text.secondary, fontSize: 11 }} />
                  <YAxis dataKey="average" domain={['auto', 'auto']} type="number"
                    tick={{ fill: theme.palette.text.secondary, fontSize: 11 }} />
                  <Tooltip cursor={false} content={({ active, payload }) => {
                    const point = payload?.[0]?.payload
                    if (!active || !point) return null
                    return (
                      <Box sx={{ bgcolor: 'background.paper', border: '1px solid', borderColor: 'divider', borderRadius: 1, p: 1.5 }}>
                        <Typography variant="caption">{chartTimestamp(point.time)}</Typography>
                        <Typography variant="body2">Average {display(point.average)}</Typography>
                        <Typography variant="body2">Min {display(point.minimum)} · Max {display(point.maximum)}</Typography>
                        <Typography variant="caption" color="text.secondary">{point.count} samples</Typography>
                      </Box>
                    )
                  }} />
                  <Scatter data={points} fill={metricColor(theme.palette.chart, params?.metricType)} isAnimationActive={false} />
                </ScatterChart>
              </ResponsiveContainer>
            </Box>
            <Typography variant="caption" color="text.secondary">Each point shows a bucket average. Hover for the minimum, maximum, and sample count.</Typography>
          </>
        )}
      </CardContent>
    </Card>
  )
}
