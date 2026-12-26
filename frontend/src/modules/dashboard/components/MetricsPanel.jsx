import { useCallback, useId, useMemo, useState } from 'react'
import {
  Alert, Box, Button, ButtonBase, Card, CardContent, Chip, MenuItem, Skeleton, Stack, TextField, Typography,
} from '@mui/material'
import { useTheme } from '@mui/material/styles'
import { Area, AreaChart, CartesianGrid, ReferenceDot, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import ApiClient from '../../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../../services/api/ApiEndpoints'
import TimeRangeHistory from './TimeRangeHistory'
import { metricColor } from '../../../theme/chartColors'
import useDashboardPolling from '../useDashboardPolling'

const unitByType = { AVAILABILITY: '%', ERROR_RATE: '%', LATENCY: 'ms', RESPONSE_TIME: 'ms' }
const dateLabel = new Intl.DateTimeFormat(undefined, { dateStyle: 'short', timeStyle: 'medium' })
const timeLabel = new Intl.DateTimeFormat(undefined, { timeStyle: 'medium' })
const numberLabel = new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 })
const preferredFields = [
  'DATA_CURRENT_TEMPERATURE_2M', 'DATA_CURRENT_RELATIVE_HUMIDITY_2M', 'DATA_CURRENT_WIND_SPEED_10M',
  'DATA_METADATA_COUNT', 'DATA_STARGAZERS_COUNT', 'DATA_FORKS_COUNT', 'DATA_OPEN_ISSUES_COUNT', 'DATA_1_0_VALUE',
]

function readMetadata(metric) {
  try {
    return JSON.parse(metric.metadata ?? '{}')
  } catch {
    return null
  }
}

function describeMetric(metric) {
  const metadata = readMetadata(metric)
  const name = metadata?.jsonPath?.replace(/^\$\./, '')
    || metric.metricType.replace(/^DATA_/, '').toLowerCase().replaceAll('_', ' ')
  return {
    type: metric.metricType,
    label: name.charAt(0).toUpperCase() + name.slice(1),
    unit: metadata?.unit || unitByType[metric.metricType] || '',
    value: metric.metricValue,
  }
}

function latestMetrics(samples) {
  const latest = new Map()
  for (const sample of samples) {
    if (sample.metricType && !latest.has(sample.metricType)) {
      latest.set(sample.metricType, describeMetric(sample))
    }
  }
  return latest
}

function displayValue(value, unit) {
  return Number.isFinite(value) ? numberLabel.format(value) + (unit ? ' ' + unit : '') : '—'
}

export default function MetricsPanel({ resource, samples, autoRefresh, refreshVersion, loading, loadError }) {
  const [requestedType, setRequestedType] = useState('AVAILABILITY')
  const [limit, setLimit] = useState(30)
  const [series, setSeries] = useState(null)
  const [point, setPoint] = useState(null)
  const theme = useTheme()
  const gradient = 'metric-' + useId().replace(/[^a-zA-Z0-9_-]/g, '')
  const metrics = useMemo(() => latestMetrics(samples), [samples])
  const numericFields = [...metrics.values()].filter(({ type }) => type.startsWith('DATA_'))
  const featuredFields = [
    ...preferredFields.map((type) => metrics.get(type)).filter(Boolean),
    ...numericFields.filter(({ type }) => !preferredFields.includes(type)),
  ].slice(0, 8)
  const type = useMemo(() => {
    if (metrics.has(requestedType)) return requestedType
    return metrics.has('AVAILABILITY') ? 'AVAILABILITY' : metrics.keys().next().value
  }, [metrics, requestedType])
  const mode = metrics.get(type)
  const color = metricColor(theme.palette.chart, type)
  const requestKey = type + ':' + limit
  const activeSeries = series?.key === requestKey ? series : null

  const load = useCallback(async (signal) => {
    if (!type) return
    try {
      const { data } = await ApiClient.get(API_ENDPOINTS.RESOURCE_METRIC_SERIES(resource.id), {
        params: { metricType: type, limit },
        signal,
      })
      if (!signal.aborted) setSeries({ key: requestKey, samples: data.data, error: '' })
    } catch (error) {
      if (!signal.aborted) {
        const message = error.response?.data?.error || 'Unable to load the metric history.'
        setSeries((previous) => ({
          key: requestKey, samples: previous?.key === requestKey ? previous.samples : [], error: message,
        }))
      }
    }
  }, [resource.id, type, limit, requestKey])

  useDashboardPolling(load, autoRefresh, refreshVersion)

  const chartData = (activeSeries?.samples || []).flatMap((sample) => {
    const time = Date.parse(sample.createdAt)
    return Number.isFinite(time) && Number.isFinite(sample.metricValue)
      ? [{ id: sample.id, time, value: sample.metricValue, metadata: readMetadata(sample) }] : []
  }).sort((a, b) => a.time - b.time)
  const matchedIndex = point?.type === type ? chartData.findIndex((sample) => sample.id === point.id) : -1
  const selectedIndex = matchedIndex >= 0 ? matchedIndex : chartData.length - 1
  const selectedPoint = chartData[selectedIndex]
  const percent = ['AVAILABILITY', 'ERROR_RATE'].includes(type)
  const latest = chartData.at(-1)
  const fmtTime = (value) => dateLabel.format(value)
  const shortRange = (latest?.time ?? 0) - (chartData[0]?.time ?? 0) < 86_400_000
  const axisTime = (value) => (shortRange ? timeLabel : dateLabel).format(value)

  return (
    <Stack spacing={2}>
      <Card variant="outlined">
        <CardContent sx={{ p: { xs: 2, md: 3 } }}>
          <Stack direction={{ xs: 'column', lg: 'row' }} justifyContent="space-between" spacing={2} mb={2}>
            <Box>
              <Typography variant="h3">Metric explorer</Typography>
              <Typography variant="body2" color="text.secondary">{resource.resourceName}</Typography>
            </Box>
            {mode && (
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
                <TextField
                  select label="Metric" value={type} onChange={(event) => setRequestedType(event.target.value)}
                  sx={{ minWidth: { sm: 205 } }}
                >
                  {[...metrics.values()].map(({ type: key, label }) => (
                    <MenuItem key={key} value={key}>{label}</MenuItem>
                  ))}
                </TextField>
                <TextField
                  select label="History" value={limit} onChange={(event) => setLimit(Number(event.target.value))}
                  sx={{ minWidth: { sm: 136 } }}
                >
                  {[12, 30, 60, 120].map((count) => <MenuItem key={count} value={count}>Last {count} samples</MenuItem>)}
                </TextField>
              </Stack>
            )}
          </Stack>
          {activeSeries?.error && <Alert severity="warning" sx={{ mb: 2 }}>{activeSeries.error}</Alert>}
          {(loading || (mode && !activeSeries)) && <Skeleton variant="rounded" height={276} aria-label="Loading metric history" />}
          {chartData.length > 0 && (
            <>
              <Stack direction="row" alignItems="baseline" spacing={1.5} my={1.5} flexWrap="wrap">
                <Typography variant="h2">{displayValue(latest.value, mode.unit)}</Typography>
                <Chip size="small" variant="outlined" label={chartData.length + (chartData.length === 1 ? ' sample' : ' samples')} />
              </Stack>
              <Box sx={{ height: { xs: 244, sm: 284 }, minWidth: 0 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={chartData} margin={{ top: 10, right: 18, left: 3, bottom: 0 }} accessibilityLayer
                    onClick={(event) => {
                      const sample = event?.activePayload?.[0]?.payload
                      if (sample) setPoint({ type, id: sample.id })
                    }}>
                    <defs>
                      <linearGradient id={gradient} x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stopColor={color} stopOpacity={0.18} />
                        <stop offset="100%" stopColor={color} stopOpacity={0.02} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid stroke={theme.palette.divider} strokeDasharray="4 4" vertical={false} />
                    <XAxis
                      dataKey="time" type="number" domain={['dataMin', 'dataMax']} tickFormatter={axisTime}
                      tick={{ fill: theme.palette.text.secondary, fontSize: 11 }} minTickGap={32} tickLine={false}
                    />
                    <YAxis
                      domain={percent ? [0, 100] : ['auto', 'auto']} tickFormatter={(value) => numberLabel.format(value)}
                      tick={{ fill: theme.palette.text.secondary, fontSize: 11 }} tickLine={false} width={62}
                    />
                    <Tooltip
                      labelFormatter={(timestamp, payload) => {
                        const evidence = payload?.[0]?.payload?.metadata
                        return fmtTime(timestamp) + (typeof evidence?.feedCheckPassed === 'boolean'
                          ? (evidence.feedCheckPassed ? ' · Checks passed' : ' · ' + evidence.feedCheckIssue)
                          : '')
                      }}
                      formatter={(value) => [displayValue(value, mode.unit), mode.label]}
                      contentStyle={{
                        borderRadius: 12, backgroundColor: theme.palette.background.paper, borderColor: theme.palette.divider,
                        color: theme.palette.text.primary,
                      }}
                    />
                    <Area
                      type="linear" dataKey="value" stroke={color} strokeWidth={2.5}
                      fill={'url(#' + gradient + ')'} isAnimationActive={false} dot={false}
                    />
                    <ReferenceDot x={selectedPoint.time} y={selectedPoint.value} r={5}
                      fill={color} stroke={theme.palette.background.paper} strokeWidth={2} />
                  </AreaChart>
                </ResponsiveContainer>
              </Box>
              <Stack direction={{ xs: 'column', sm: 'row' }} gap={1.5} alignItems={{ sm: 'center' }}
                justifyContent="space-between" sx={{ borderTop: '1px solid', borderColor: 'divider', mt: 1.5, pt: 1.5 }}>
                <Box aria-live={point?.type === type ? 'polite' : 'off'} sx={{ overflowWrap: 'anywhere' }}>
                  <Typography variant="body2" fontWeight={700}>
                    {displayValue(selectedPoint.value, mode.unit)} · {fmtTime(selectedPoint.time)}
                  </Typography>
                  {selectedPoint.metadata?.statusCode != null && (
                    <Typography variant="caption" color="text.secondary">
                      {selectedPoint.metadata.statusCode ? `HTTP ${selectedPoint.metadata.statusCode}` : 'No HTTP response'}
                      {typeof selectedPoint.metadata.feedCheckPassed === 'boolean' &&
                        (selectedPoint.metadata.feedCheckPassed ? ' · Feed checks passed' : ' · ' + selectedPoint.metadata.feedCheckIssue)}
                    </Typography>
                  )}
                </Box>
                {chartData.length > 1 && (
                  <Stack direction="row" spacing={0.5}>
                    <Button size="small" aria-label="Previous sample" disabled={selectedIndex === 0}
                      onClick={() => setPoint({ type, id: chartData[selectedIndex - 1].id })}>Previous</Button>
                    <Button size="small" aria-label="Next sample" disabled={selectedIndex === chartData.length - 1}
                      onClick={() => setPoint({ type, id: chartData[selectedIndex + 1].id })}>Next</Button>
                  </Stack>
                )}
              </Stack>
            </>
          )}
          {(!loading && (!mode || (activeSeries && !chartData.length))) && (
            <Box sx={{ py: 8, textAlign: 'center', border: '1px dashed', borderColor: 'divider', borderRadius: 2 }}>
              <Typography fontWeight={700}>{loadError ? 'Metrics unavailable' : 'No samples yet'}</Typography>
              <Typography variant="body2" color="text.secondary">
                {loadError || (resource.status === 'ACTIVE'
                  ? 'Samples appear after the next successful monitoring check.'
                  : 'Resume monitoring to collect new samples.')}
              </Typography>
            </Box>
          )}
        </CardContent>
      </Card>
      {mode && <TimeRangeHistory url={API_ENDPOINTS.RESOURCE_HISTORY(resource.id)}
        params={{ metricType: type }} unit={mode.unit} autoRefresh={autoRefresh} refreshVersion={refreshVersion} />}
      {resource.resourceType === 'API' && (
        <Card variant="outlined">
          <CardContent sx={{ p: { xs: 2, md: 3 } }}>
            <Typography variant="h3">Latest numeric fields</Typography>
            <Typography variant="body2" color="text.secondary" mb={2}>Select a field to plot its history.</Typography>
            {featuredFields.length > 0 ? (
              <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 155px), 1fr))', gap: 1.25 }}>
                {featuredFields.map((field) => (
                  <ButtonBase key={field.type} onClick={() => setRequestedType(field.type)} aria-pressed={type === field.type}
                    sx={{
                      flexDirection: 'column', alignItems: 'flex-start', justifyContent: 'space-between', textAlign: 'left',
                      border: '1px solid', borderColor: type === field.type ? 'primary.main' : 'divider',
                      bgcolor: type === field.type ? 'action.selected' : 'transparent', borderRadius: 2, px: 1.75, py: 1.5,
                      '&:hover': { bgcolor: 'action.hover' },
                      '&.Mui-focusVisible': { outline: '2px solid', outlineColor: 'primary.main' },
                    }}
                  >
                    <Typography variant="caption" color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>{field.label}</Typography>
                    <Typography variant="h6">{displayValue(field.value, field.unit)}</Typography>
                  </ButtonBase>
                ))}
              </Box>
            ) : <Typography variant="body2" color="text.secondary">No numeric fields collected for this API yet.</Typography>}
          </CardContent>
        </Card>
      )}
    </Stack>
  )
}
