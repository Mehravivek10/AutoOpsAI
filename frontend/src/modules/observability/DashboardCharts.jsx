import {
  Area, CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts'
import { chartTimeAxis, chartTimestamp } from '../../shared/format/chartTime'
import { ranges } from './overviewData'
import { UptimeBars, StatusDot } from './ui'
import { monoClass, panelClass, statusLabels } from './display'

const compactCount = new Intl.NumberFormat(undefined, { notation: 'compact' })
const tickDate = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', timeZone: 'UTC' })

export function Sparkline({ values, color }) {
  const available = values.filter(Number.isFinite)
  if (available.length < 2) return null
  const low = Math.min(...available)
  const span = Math.max(1, Math.max(...available) - low)
  const points = available.map((value, index) => `${index * 80 / (available.length - 1)},${22 - (value - low) * 19 / span}`).join(' ')
  return <svg aria-hidden="true" viewBox="0 0 80 24" className="h-6 w-18 shrink-0"><polyline points={points} fill="none" stroke={color} strokeWidth="1.5" /></svg>
}

export function TelemetryChart({ data, range, windowEnd, metric, onMetricChange, demo }) {
  const throughput = metric === 'throughput'
  const rangeMs = ranges.find(([label]) => label === range)[1] * 60_000
  const to = new Date(windowEnd).getTime()
  const from = to - rangeMs
  const timeLabel = chartTimeAxis(from, to)
  // The first server bucket can begin before the requested window and contain only in-window samples.
  const normalized = data.map((point) => ({ ...point, at: Math.max(from, Date.parse(point.at)) }))
  const series = throughput
    ? [
      { key: 'checks', label: demo ? 'API throughput' : 'Check throughput', axis: 'left', color: 'var(--ops-chart-volume)' },
      { key: 'errorRate', label: 'Error rate', axis: 'right', color: 'var(--ops-chart-errors)', dash: '5 4' },
    ]
    : [
      { key: 'p50', label: 'p50', axis: 'left', color: 'var(--ops-chart-latency)' },
      { key: 'p95', label: 'p95', axis: 'left', color: 'var(--ops-chart-volume)', dash: '5 3' },
      { key: 'p99', label: 'p99', axis: 'left', color: 'var(--ops-chart-tail)', dash: '2 4' },
    ]

  return (
    <section className={`${panelClass} p-4 sm:p-5`}>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div className="grid gap-1">
          <h2 className="text-sm font-semibold sm:text-base">{throughput ? (demo ? 'API throughput & error rate' : 'Check throughput & error rate') : 'Response latency'}</h2>
          <p className="text-xs text-muted">{throughput ? 'Volume and error rate per time bucket' : 'Probe latency percentiles in milliseconds'}</p>
        </div>
        <div className="flex flex-wrap gap-1" role="group" aria-label="Telemetry view">
          {[['throughput', 'Throughput'], ['latency', 'Latency']].map(([key, label]) => (
            <button key={key} type="button" aria-pressed={metric === key} onClick={() => onMetricChange(key)}
              className={`ops-button min-h-8! px-2.5! py-1! ${key === metric ? 'ops-active' : ''}`}>{label}</button>
          ))}
        </div>
      </div>
      <ul className={`${monoClass} mb-2! flex flex-wrap gap-3 text-[10px] text-muted`}>
          {series.map(({ key, label, color, dash }) => <li key={key} className="flex items-center gap-1.5">
            <svg aria-hidden="true" width="18" height="8">
              <line x1="0" y1="4" x2="18" y2="4" stroke={color} strokeDasharray={dash} strokeWidth="2" />
            </svg>
            {label}
          </li>)}
      </ul>
      {data.length ? (
        <div className="h-[257px] min-w-0">
          <ResponsiveContainer width="100%" height="100%" minWidth={0}>
            <ComposedChart aria-label={throughput ? 'Throughput and error rate over time' : 'Response latency percentiles over time'}
              data={normalized} margin={{ left: -10, right: throughput ? -16 : 13, top: 10, bottom: 2 }} accessibilityLayer>
              <CartesianGrid vertical={false} stroke="var(--ops-edge)" />
              <XAxis dataKey="at" type="number" domain={[from, to]} allowDataOverflow tickFormatter={timeLabel}
                tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} tickLine={false} axisLine={{ stroke: 'var(--ops-edge)' }} minTickGap={20} />
              <YAxis yAxisId="left" tickFormatter={throughput ? compactCount.format : undefined} tickLine={false} axisLine={false} tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} />
              {throughput && <YAxis yAxisId="right" orientation="right" tickLine={false} axisLine={false}
                tickFormatter={(value) => value + '%'} tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} />}
              <Tooltip labelFormatter={chartTimestamp} wrapperStyle={{ outline: 'none' }}
                contentStyle={{ background: 'var(--ops-panel)', border: '1px solid var(--ops-edge)', borderRadius: 6, color: 'var(--ops-ink)', fontSize: 12 }}
                itemStyle={{ color: 'var(--ops-ink)' }} />
              {series.map(({ key, label, color, dash, axis }) => key === 'checks' ? (
                <Area key={key} name={label} type="linear" dataKey={key} yAxisId={axis} stroke={color}
                  strokeWidth={2} fill={color} fillOpacity={.12} dot={normalized.length < 2} isAnimationActive={false} />
              ) : (
                <Line key={key} name={label} yAxisId={axis} type="linear" dataKey={key} stroke={color}
                  strokeDasharray={dash} strokeWidth={2} dot={normalized.length < 2} isAnimationActive={false} />
              ))}
            </ComposedChart>
          </ResponsiveContainer>
        </div>
      ) : <p className="grid h-[257px] place-items-center text-sm text-muted">No checks in this time range.</p>}
    </section>
  )
}

export function UptimeHistory({ days, now }) {
  const midnight = new Date(now).setUTCHours(0, 0, 0, 0)
  const values = new Map(days.map((day) => [new Date(day.at).toISOString().slice(0, 10), day.uptime]))
  const bars = Array.from({ length: 30 }, (_, index) => {
    const date = new Date(midnight - (29 - index) * 86400000)
    const value = values.get(date.toISOString().slice(0, 10))
    return { date: tickDate.format(date), status: value == null ? 'unknown' : value >= 99.9 ? 'up' : value > 0 ? 'degraded' : 'down' }
  })
  return (
    <section className={`${panelClass} flex flex-col gap-6 p-4 sm:p-5`}>
      <div className="grid gap-1"><h2 className="text-sm font-semibold sm:text-base">30-day uptime</h2><p className="text-xs text-muted">Daily availability across monitored endpoints</p></div>
      <div>
        <UptimeBars days={bars} semantic />
        <div className={`${monoClass} mt-2 flex justify-between text-[10px] text-muted`}><span>{bars[0].date}</span><span>{bars.at(-1).date}</span></div>
      </div>
      <ul className="grid gap-2 text-xs text-muted sm:grid-cols-2">
        {[['up', '≥ 99.9%'], ['degraded', 'Below 99.9%'], ['down', '0% uptime'], ['unknown', 'No data']].map(([status, label]) => (
          <li key={status} className="flex items-center gap-2"><StatusDot status={status} />{label}</li>
        ))}
      </ul>
    </section>
  )
}

export function IncidentFeed({ endpoints }) {
  const incidents = endpoints.filter((endpoint) => ['down', 'degraded'].includes(endpoint.status))
  return (
    <section className={`${panelClass} min-h-[170px] p-4 sm:p-5`}>
      <h2 className="mb-4! text-sm font-semibold sm:text-base">Active incident feed</h2>
      {!incidents.length && <p className="text-sm text-muted">No active monitor incidents.</p>}
      <ul className="grid gap-3">
        {incidents.map((item) => (
          <li key={item.id} className="grid gap-2 border-t border-solid border-edge pt-3">
            <div className="flex flex-wrap justify-between gap-2">
              <strong className="text-sm">{item.name}</strong>
              <span className={`${monoClass} inline-flex items-center gap-2 text-[10px]`}><StatusDot status={item.status} />{statusLabels[item.status]}</span>
            </div>
            <p className="text-xs text-muted">{item.issue || 'The endpoint did not pass its latest availability check.'}</p>
            {(item.openedAt || item.checked) && <time className={`${monoClass} text-[10px] text-muted`} dateTime={item.openedAt || item.checked}>
              {new Date(item.openedAt || item.checked).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })}
            </time>}
          </li>
        ))}
      </ul>
    </section>
  )
}
