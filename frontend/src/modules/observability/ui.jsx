import { Activity } from 'lucide-react'
import { Link } from 'react-router-dom'
import { statusLabels } from './display'

export function ProductLogo() {
  return (
    <Link to="/" className="inline-flex items-center gap-2.5 text-sm font-bold tracking-tight">
      <span className="grid size-8 place-items-center rounded-md bg-action text-action-ink" aria-hidden="true"><Activity size={18} strokeWidth={2.5} /></span>
      AutoOpsAI
    </Link>
  )
}

const colors = { up: 'bg-up', degraded: 'bg-warn', down: 'bg-down', paused: 'bg-muted', unknown: 'bg-unknown' }


export function StatusDot({ status = 'up', pulse = false }) {
  return <span aria-hidden="true" className={`inline-block size-1.5 shrink-0 rounded-full ${colors[status]} ${pulse ? 'ops-pulse' : ''}`} />
}

export function UptimeBars({ days, small = false, semantic = false }) {
  const fills = { up: 'bg-up', degraded: 'bg-warn', down: 'bg-down', unknown: 'bg-edge' }
  const neutral = { up: 'bg-muted', degraded: 'bg-muted opacity-55', down: 'bg-muted opacity-30', unknown: 'bg-edge' }
  const summary = ['up', 'degraded', 'down', 'unknown'].map((status) =>
    `${days.filter((day) => day.status === status).length} ${status === 'unknown' ? 'without data' : status}`,
  ).join(', ')
  return (
    <div role="img" aria-label={`Uptime over ${days.length} days: ${summary}`} className="flex gap-[3px]">
      {days.map((day, index) => (
        <span key={day.date || index} title={`${day.date || `Day ${index + 1}`}: ${day.status === 'unknown' ? 'No data' : statusLabels[day.status]}`}
          className={`min-w-0 flex-1 rounded-[2px] ${small ? 'h-4' : 'h-9'} ${(semantic ? fills : neutral)[day.status]}`} />
      ))}
    </div>
  )
}
