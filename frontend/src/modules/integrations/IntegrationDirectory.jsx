import { useState } from 'react'
import { ArrowRight, CloudSun, CodeXml, Database, GitBranch, Globe2, Radio } from 'lucide-react'
import { Link } from 'react-router-dom'
import ROUTES from '../../routes/RouteConstants'
import { panelClass } from '../observability/display'
import { ProductLogo } from '../observability/ui'

const options = [
  { id: 'open-meteo', name: 'Open-Meteo', icon: CloudSun, kind: 'Public weather API',
    summary: 'Track temperature, humidity, and wind. Start with Delhi or supply your own coordinates.' },
  { id: 'usgs', name: 'USGS', icon: Radio, kind: 'Public earthquake feed',
    summary: 'Track recent earthquakes from the global magnitude 4.5+ feed.' },
  { id: 'github', name: 'GitHub', icon: GitBranch, kind: 'Public repositories',
    summary: 'Choose a public repository and monitor its stars, forks, and open issues.' },
  { id: 'world-bank', name: 'World Bank', icon: Database, kind: 'Public economic data',
    summary: 'Track a World Bank indicator. Start with India’s annual population series.' },
  { id: 'api', name: 'Custom JSON API', icon: CodeXml, kind: 'HTTP GET',
    summary: 'Connect a public JSON endpoint and configure source freshness and field checks.' },
  { id: 'website', name: 'Website', icon: Globe2, kind: 'HTTP HEAD',
    summary: 'Monitor availability and response time for a public website.' },
]

export function IntegrationCards({ featured = false }) {
  const [query, setQuery] = useState('')
  const items = featured ? options.slice(0, 3) : options.filter(({ name, kind }) => (
    `${name} ${kind}`.toLowerCase().includes(query.trim().toLowerCase())
  ))

  return (
    <div className="grid gap-4">
      {!featured && (
        <label className="grid w-full max-w-sm gap-1.5 text-sm">
          Find an integration
          <input className="ops-control" type="search" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search by provider or type" />
        </label>
      )}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {items.map(({ id, name, icon: Icon, kind, summary }) => (
          <article key={id} className={`${panelClass} flex flex-col gap-3 p-5`}>
            <Icon size={21} strokeWidth={1.6} aria-hidden="true" />
            <div className="grid gap-1">
              <h3 className="text-base font-semibold">{name}</h3>
              <p className="text-xs text-muted">{kind}</p>
            </div>
            <p className="text-sm text-muted">{summary}</p>
            <Link className="ops-button mt-auto self-start" to={`${ROUTES.RESOURCE_ONBOARD}?integration=${id}`} aria-label={`Connect ${name}`}>
              Set up <ArrowRight size={14} aria-hidden="true" />
            </Link>
          </article>
        ))}
      </div>
      {!items.length && <p className="text-sm text-muted">No integrations match your search.</p>}
    </div>
  )
}

export default function IntegrationDirectory() {
  return (
    <div className="ops-ui min-h-screen">
      <header className="border-b border-edge">
        <div className="mx-auto flex max-w-[1280px] items-center justify-between gap-2 px-5 py-4 sm:px-8">
          <ProductLogo />
          <Link className="ops-button" to={ROUTES.DASHBOARD_HUB}>Open workspace</Link>
        </div>
      </header>
      <main className="mx-auto grid max-w-[1280px] gap-6 px-5 py-9 sm:px-8 sm:py-12">
        <div className="grid gap-2">
          <h1 className="text-3xl font-semibold tracking-tight">Integrations</h1>
          <p className="text-sm text-muted">Choose a public source, configure the checks you need, and add it to your workspace.</p>
        </div>
        <IntegrationCards />
      </main>
    </div>
  )
}
