import {
  Area, CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts'
import { UptimeBars, StatusDot } from './ui'
import { monoClass, panelClass, statusLabels } from './display'

const tickTime = new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit' })
const tickDate = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', timeZone: 'UTC' })

export function Sparkline({ values }) {
  const available = values.filter(Number.isFinite)
  if (available.length < 2) return null
  const low = Math.min(...available)
  const span = Math.max(1, Math.max(...available) - low)
  const points = available.map((value, index) => `${index * 80 / (available.length - 1)},${22 - (value - low) * 19 / span}`).join(' ')
  return <svg aria-hidden="true" viewBox="0 0 80 24" className="h-6 w-18 shrink-0"><polyline points={points} fill="none" stroke="currentColor" strokeWidth="1.25" /></svg>
}

export function TelemetryChart({ data, range, light, demo }) {
  const timeLabel = ['15m', '1h', '24h'].includes(range) ? tickTime : tickDate
  const normalized = data.map((point) => ({ ...point, at: new Date(point.at).getTime() }))
  const series = light
    ? [['checks', demo ? 'API throughput' : 'Check throughput', 'solid', 'left'], ['errorRate', 'Error rate', '5 4', 'right']]
    : [['p50', 'p50', 'solid', 'left'], ['p95', 'p95', '5 3', 'left'], ['p99', 'p99', '2 4', 'left']]

  return (
    <section className={`${panelClass} p-4 sm:p-5`}>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div className="grid gap-1">
          <h2 className="text-sm font-semibold sm:text-base">{light ? (demo ? 'API throughput & error rate' : 'Check throughput & error rate') : 'Response latency'}</h2>
          <p className="text-xs text-muted">{light ? 'Volume and failed checks by time bucket' : 'Probe latency percentiles in milliseconds'}</p>
        </div>
        <ul className={`${monoClass} flex flex-wrap gap-3 text-[10px] text-muted`}>
          {series.map(([key, label, dash]) => <li key={key} className="flex items-center gap-1.5">
            <span aria-hidden="true" className={`w-4 border-t border-ink ${dash === 'solid' ? 'border-solid' : 'border-dashed'}`} />{label}
          </li>)}
        </ul>
      </div>
      {data.length ? (
        <div className="h-[257px] min-w-0">
          <ResponsiveContainer width="100%" height="100%" minWidth={0}>
            <ComposedChart aria-label={light ? 'Throughput and error rate over time' : 'Response latency percentiles over time'}
              data={normalized} margin={{ left: -10, right: light ? -16 : 13, top: 10, bottom: 2 }} accessibilityLayer>
              <CartesianGrid vertical={false} stroke="var(--ops-edge)" />
              <XAxis dataKey="at" type="number" domain={['dataMin', 'dataMax']} tickFormatter={(value) => timeLabel.format(value)}
                tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} tickLine={false} axisLine={{ stroke: 'var(--ops-edge)' }} minTickGap={20} />
              <YAxis yAxisId="left" tickLine={false} axisLine={false} tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} />
              {light && <YAxis yAxisId="right" orientation="right" tickLine={false} axisLine={false}
                tickFormatter={(value) => value + '%'} tick={{ fill: 'var(--ops-muted)', fontSize: 10 }} />}
              <Tooltip labelFormatter={(value) => timeLabel.format(value)} wrapperStyle={{ outline: 'none' }}
                contentStyle={{ background: 'var(--ops-panel)', border: '1px solid var(--ops-edge)', borderRadius: 6, color: 'var(--ops-ink)', fontSize: 12 }}
                itemStyle={{ color: 'var(--ops-ink)' }} />
              {light && <Area name={series[0][1]} type="linear" dataKey="checks" yAxisId="left" stroke="var(--ops-ink)"
                strokeWidth={1.6} fill="var(--ops-ink)" fillOpacity={.08} dot={false} isAnimationActive={false} />}
              {series.filter(([key]) => key !== 'checks').map(([key, label, dash, axis], index) => (
                <Line key={key} name={label} yAxisId={axis} type="linear" dataKey={key} stroke="var(--ops-ink)"
                  strokeOpacity={index === 0 ? 1 : index === 1 ? .67 : .4} strokeDasharray={dash === 'solid' ? undefined : dash}
                  strokeWidth={1.5} dot={normalized.length < 2} isAnimationActive={false} />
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
