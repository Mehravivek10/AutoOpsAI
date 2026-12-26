import { useCallback, useEffect, useRef, useState } from 'react'
import {
  Activity, ArrowRight, Bell, ChevronDown, CircleAlert, Clock3, Database, FileText, LayoutDashboard,
  LogOut, Menu, Moon, PanelLeftClose, PanelLeftOpen, Plus, Search, Settings, Sun, X,
} from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { useTheme } from '@mui/material/styles'
import useDashboardPolling from '../dashboard/useDashboardPolling'
import { useAuthStore } from '../../store/authStore'
import ApiClient from '../../services/api/ApiClient'
import { signOut } from '../../services/api/SessionService'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'
import ROUTES from '../../routes/RouteConstants'
import { demoOverview, ranges } from './overviewData'
import { IncidentFeed, Sparkline, TelemetryChart, UptimeHistory } from './DashboardCharts'
import { ProductLogo, StatusDot } from './ui'
import { monoClass, number, panelClass, statusLabels } from './display'

const navigation = [
  ['Overview', LayoutDashboard], ['Monitors', Activity], ['Incidents', CircleAlert],
  ['Logs', FileText], ['Alerts', Bell], ['Settings', Settings],
]
const filters = [['all', 'All'], ['up', 'Operational'], ['degraded', 'Degraded'], ['down', 'Down']]
const time = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', second: '2-digit' })
const timeLabel = (value) => value ? time.format(new Date(value)) : '—'

function RangePicker({ value, onChange }) {
  return (
    <div className="inline-flex flex-wrap gap-0.5 rounded-md border border-solid border-edge bg-panel p-0.5" aria-label="Time range">
      {ranges.map(([key]) => (
        <button type="button" key={key} aria-pressed={value === key} onClick={() => onChange(key)}
          className={`${monoClass} min-h-8 rounded-sm border-0 bg-transparent px-2.5 text-[11px]! ${value === key ? 'ops-active' : 'text-muted!'}`}>{key}</button>
      ))}
    </div>
  )
}

function Sidebar({ demo, collapsed, onCollapse, section, onSection, username, mobile, setMobile, onSignOut }) {
  return (
    <>
      {mobile && <button aria-label="Close menu" className="fixed inset-0 z-30 border-0 bg-black/65 lg:hidden" onClick={() => setMobile(false)} />}
      <aside className={`fixed inset-y-0 left-0 z-40 flex w-[240px] flex-col gap-5 border-r border-solid border-edge bg-panel p-3
        lg:sticky lg:top-0 lg:z-10 lg:h-dvh ${collapsed ? 'lg:w-[65px]' : 'lg:w-[240px]'} ${mobile ? 'flex' : 'hidden lg:flex'}`}>
        <div className={`flex min-h-10 items-center gap-2 ${collapsed ? 'lg:justify-center' : 'justify-between'}`}>
          <div className={collapsed ? 'lg:hidden' : ''}><ProductLogo /></div>
          <button type="button" className="ops-button hidden! min-h-8! px-2! lg:inline-flex!"
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} aria-expanded={!collapsed} onClick={onCollapse}>
            {collapsed ? <PanelLeftOpen size={16} /> : <PanelLeftClose size={16} />}
          </button>
          <button type="button" aria-label="Close sidebar" className="ops-button ml-auto px-2! lg:hidden!" onClick={() => setMobile(false)}><X size={16} /></button>
        </div>
        <details className={`relative rounded-md border border-solid border-edge bg-canvas ${collapsed ? 'lg:hidden' : ''}`}>
          <summary className="flex min-h-10 cursor-pointer list-none items-center justify-between px-2.5 text-xs font-semibold">
            {demo ? 'Demo workspace' : 'My workspace'}<ChevronDown size={13} aria-hidden="true" />
          </summary>
          <div className="grid gap-1 border-t border-solid border-edge p-1.5">
            <Link to={demo ? ROUTES.DASHBOARD_HUB : ROUTES.DEMO} className="ops-button">{demo ? 'My workspace' : 'Demo workspace'}</Link>
            <Link to={ROUTES.LIVE_DATA} className="ops-button">Live data catalog</Link>
          </div>
        </details>
        <nav aria-label="Workspace navigation" className="grid gap-1">
          {navigation.map(([label, Icon]) => (
            <button type="button" key={label} aria-current={section === label ? 'page' : undefined} title={collapsed ? label : undefined}
              onClick={() => { onSection(label); setMobile(false) }}
              className={`flex min-h-9 items-center gap-2 rounded-md border-0 bg-transparent px-2.5 text-left text-xs! font-medium! ${collapsed ? 'lg:px-0 lg:justify-center' : ''} ${section === label ? 'ops-active' : 'text-muted! hover:text-ink!'}`}>
              <Icon size={16} aria-hidden="true" /><span className={collapsed ? 'lg:sr-only' : ''}>{label}</span>
            </button>
          ))}
        </nav>
        <div className="mt-auto border-t border-solid border-edge pt-3">
          <div className={`flex items-center gap-2 ${collapsed ? 'lg:justify-center' : ''}`}>
            <span className="grid size-8 shrink-0 place-items-center rounded-md border border-solid border-edge bg-canvas text-sm font-semibold" aria-hidden="true">{username[0]?.toUpperCase()}</span>
            <div className={`min-w-0 flex-1 ${collapsed ? 'lg:hidden' : ''}`}>
              <p className="truncate text-xs font-semibold">{username}</p><p className="text-[10px] text-muted">{demo ? 'Preview' : 'Signed in'}</p>
            </div>
            {!demo && <button type="button" aria-label="Sign out" className={`ops-button min-h-8! px-2! ${collapsed ? 'lg:hidden!' : ''}`} onClick={onSignOut}><LogOut size={14} /></button>}
          </div>
        </div>
      </aside>
    </>
  )
}

function Summary({ data, demo, light, range }) {
  const items = [
    ['Overall uptime', data?.summary.uptime, '%', data?.telemetry.map((point) => point.errorRate == null ? null : 100 - point.errorRate), demo ? '+0.02 pp' : range + ' window', 'var(--ops-chart-volume)'],
    ['Avg response time', data?.summary.averageLatency, ' ms', data?.telemetry.map((point) => point.mean), demo ? '−18 ms' : range + ' window', 'var(--ops-chart-latency)'],
    ['Active incidents', data?.summary.incidents, '', [], demo ? '1 open' : 'Current'],
    [demo ? 'Total requests/min' : 'Checks/min', data?.summary.checksPerMinute, '', data?.telemetry.map((point) => point.checks), demo ? '+6.2%' : range + ' window', 'var(--ops-chart-volume)'],
  ]
  return (
    <section aria-label="Monitoring summary" className="grid grid-cols-2 gap-2.5 xl:grid-cols-4">
      {items.map(([name, value, suffix, series, delta, color]) => (
        <article key={name} className={`${panelClass} p-3 sm:p-4`}>
          <p className="text-xs font-medium text-muted">{name}</p>
          <div className="my-2 flex min-w-0 items-end justify-between gap-2">
            <p className={`${monoClass} text-lg leading-none font-semibold tracking-tight sm:text-2xl`}>{typeof value === 'number' ? number.format(value) + suffix : '—'}</p>
            {light && <span className="hidden xl:block"><Sparkline values={series || []} color={color} /></span>}
          </div>
          <span className={`${monoClass} inline-flex rounded-sm border border-solid border-edge px-1.5 py-0.5 text-[10px] text-muted`}>{delta}</span>
        </article>
      ))}
    </section>
  )
}

function EndpointsTable({ endpoints, filter, setFilter, query, setQuery, searchRef, demo, light }) {
  const search = query.trim().toLowerCase()
  const rows = endpoints.filter((item) => (filter === 'all' || item.status === filter)
    && [item.name, item.url, item.region].some((value) => value?.toLowerCase().includes(search)))
  const headers = light
    ? ['Service / endpoint', 'SSL expiry', 'Response time', 'Health', '24h uptime']
    : ['Status', 'Endpoint', 'Method', 'Region', 'Last check', 'Latency', '24h uptime']
  const td = 'border-t border-solid border-edge px-3 py-2.5 align-middle'
  return (
    <section className={panelClass} aria-labelledby="endpoint-title">
      <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-3 sm:px-4">
        <h2 id="endpoint-title" className="text-sm font-semibold sm:text-base">{light ? 'Service health matrix' : 'Monitored endpoints'}</h2>
        <div className="flex min-w-0 flex-wrap items-center gap-2 text-xs">
          <div className="flex items-center gap-0.5" aria-label="Filter by status">
            {filters.map(([value, label]) => (
              <button type="button" key={value} aria-pressed={filter === value} onClick={() => setFilter(value)}
                className={`rounded-sm border-0 bg-transparent px-1.5 py-1.5 text-[11px]! sm:px-2 ${filter === value ? 'ops-active' : 'text-muted!'}`}>{label}</button>
            ))}
          </div>
          <label className="ops-control flex items-center gap-2">
            <Search size={14} aria-hidden="true" /><input ref={searchRef} aria-label="Search endpoints" placeholder="Search endpoints" value={query}
              onChange={(event) => setQuery(event.target.value)} className="w-27 border-0 bg-transparent p-0 text-xs! outline-none! placeholder:text-muted sm:w-32" />
            <kbd className="hidden rounded-sm border border-solid border-edge px-1 font-mono text-[9px] text-muted sm:inline">⌘ K</kbd>
          </label>
        </div>
      </div>
      <div className="overflow-x-auto">
        <table className="w-full min-w-[620px] border-collapse text-left text-xs">
          <thead className="bg-rail text-muted">
            <tr>{headers.map((name) => <th scope="col" key={name} className="border-t border-solid border-edge px-3 py-2.5 text-[11px] font-semibold whitespace-nowrap">{name}</th>)}</tr>
          </thead>
          <tbody>
            {rows.map((item) => {
              const status = <span className="inline-flex items-center gap-2 whitespace-nowrap"><StatusDot status={item.status} />{statusLabels[item.status]}</span>
              const endpoint = <>
                {demo ? <strong className="font-semibold">{item.name}</strong> : <Link to={ROUTES.MONITORS} state={{ resourceId: item.id }} className="font-semibold hover:underline">{item.name}</Link>}
                <div title={item.url} className={`${monoClass} max-w-[27ch] truncate text-[10px] text-muted sm:max-w-[39ch]`}>{item.url}</div>
              </>
              const latency = item.latency == null ? '—' : `${number.format(item.latency)} ms`
              const percent = item.uptime == null ? '—' : `${number.format(item.uptime)}%`
              return (
                <tr key={item.id} className="hover:bg-rail">
                  {light ? <>
                    <th scope="row" className={`${td} font-normal`}>{endpoint}</th>
                    <td className={`${td} ${monoClass}`}>{item.sslDays == null ? '—' : `${item.sslDays} days`}</td>
                    <td className={`${td} ${monoClass}`}>
                      <div className="flex min-w-36 items-center gap-2"><span className="min-w-[63px]">{latency}</span>
                        {item.latency != null && <span aria-hidden="true" className="block h-1.5 w-14 rounded-full bg-edge">
                          <span className="block h-1.5 rounded-full bg-ink" style={{ width: Math.min(100, Math.round(item.latency / 5)) + '%' }} />
                        </span>}</div>
                    </td>
                    <td className={td}>{status}</td><td className={`${td} ${monoClass}`}>{percent}</td>
                  </> : <>
                    <td className={td}>{status}</td>
                    <th scope="row" className={`${td} font-normal`}>{endpoint}</th>
                    <td className={`${td} ${monoClass}`}>{item.method}</td>
                    <td className={`${td} ${monoClass} whitespace-nowrap`}>{item.region || '—'}</td>
                    <td className={`${td} ${monoClass} whitespace-nowrap text-muted`}>{timeLabel(item.checked)}</td>
                    <td className={`${td} ${monoClass} whitespace-nowrap`}>{latency}</td><td className={`${td} ${monoClass}`}>{percent}</td>
                  </>}
                </tr>
              )
            })}
            {!rows.length && <tr><td className={`${td} py-6! text-center text-muted`} colSpan={headers.length}>
              {endpoints.length ? 'No endpoints match your search and filters.' : 'Add a monitor to start collecting checks.'}
            </td></tr>}
          </tbody>
        </table>
      </div>
    </section>
  )
}

export default function MonitoringDashboard({ demo = false, onThemeToggle }) {
  const mode = useTheme().palette.mode
  const light = mode === 'light'
  const session = useAuthStore((state) => state.session)
  const [searchParams, setSearchParams] = useSearchParams()
  const requestedView = searchParams.get('view')
  const section = navigation.some(([name]) => name === requestedView) ? requestedView : 'Overview'
  const setSection = useCallback((view) => {
    setSearchParams(view === 'Overview' ? {} : { view }, { replace: true })
  }, [setSearchParams])
  const [range, setRange] = useState('24h')
  const [enabled, setEnabled] = useState(true)
  const [environment, setEnvironment] = useState('Production')
  const [collapsed, setCollapsed] = useState(false)
  const [mobile, setMobile] = useState(false)
  const [filter, setFilter] = useState('all')
  const [query, setQuery] = useState('')
  const [now, setNow] = useState(Date.now)
  const [remote, setRemote] = useState(null)
  const [error, setError] = useState('')
  const searchRef = useRef(null)
  const searchRequested = useRef(false)
  const showTable = section === 'Overview' || section === 'Monitors'

  useEffect(() => {
    if (showTable && searchRequested.current) {
      searchRef.current?.focus()
      searchRequested.current = false
    }
  }, [showTable])

  useEffect(() => {
    function search(event) {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        if (searchRef.current) searchRef.current.focus()
        else {
          searchRequested.current = true
          setSection('Monitors')
        }
      }
    }
    window.addEventListener('keydown', search)
    return () => window.removeEventListener('keydown', search)
  }, [setSection])

  const load = useCallback(async (signal) => {
    if (demo) {
      setNow(Date.now())
      return
    }
    try {
      const { data } = await ApiClient.get(API_ENDPOINTS.WORKSPACE_OVERVIEW, { params: { range }, signal })
      if (!signal.aborted) {
        setRemote({ range, data: data.data })
        setError('')
      }
    } catch (err) {
      if (!signal.aborted) setError(err.response?.data?.error || 'Unable to load workspace telemetry.')
    }
  }, [demo, range])
  useDashboardPolling(load, enabled, 0)
  const data = demo ? demoOverview(range, environment, now) : remote?.range === range ? remote.data : null
  const endpoints = data?.endpoints ?? []
  const checked = [...endpoints].filter((item) => item.checked).sort((a, b) => Date.parse(b.checked) - Date.parse(a.checked))

  async function logout() {
    try {
      await signOut()
    } catch {
      setError('Unable to sign out. Try again.')
    }
  }

  return (
    <div className="ops-ui min-h-screen lg:flex">
      <Sidebar demo={demo} collapsed={collapsed} onCollapse={() => setCollapsed(!collapsed)}
        section={section} onSection={setSection} username={demo ? 'Demo operator' : session?.username || 'Operator'}
        mobile={mobile} setMobile={setMobile} onSignOut={logout} />
      <div className="min-w-0 flex-1 bg-rail">
        <header className="sticky top-0 z-20 flex flex-wrap items-center justify-between gap-2 border-b border-solid border-edge bg-canvas/95 px-3 py-2.5 backdrop-blur-md sm:px-5">
          <div className="flex items-center gap-2.5">
            <button type="button" aria-label="Open sidebar" className="ops-button min-h-8! px-2! lg:hidden!" onClick={() => setMobile(true)}><Menu size={16} /></button>
            <Link to={demo ? ROUTES.HOME : ROUTES.DASHBOARD_HUB} className="text-xs text-muted!">{demo ? 'Demo' : 'Workspace'}</Link>
            <span className="text-xs text-muted">/</span><span className="text-xs font-semibold">{section}</span>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {demo && <select className="ops-control text-xs!" aria-label="Environment" value={environment} onChange={(event) => setEnvironment(event.target.value)}>
              <option>Production</option><option>Staging</option>
            </select>}
            <RangePicker value={range} onChange={setRange} />
            <button type="button" role="switch" aria-label="Live refresh" aria-checked={enabled} onClick={() => setEnabled(!enabled)}
              className="ops-button min-h-9! px-2.5!"><StatusDot status={enabled ? 'up' : 'paused'} pulse={enabled} />{enabled ? 'Live' : 'Paused'}</button>
            <button type="button" className="ops-button min-h-9! px-2.5!" aria-label={light ? 'Switch to dark mode' : 'Switch to light mode'} onClick={onThemeToggle}>
              {light ? <Moon size={15} /> : <Sun size={15} />}
            </button>
            <Link to={ROUTES.RESOURCE_ONBOARD} className="ops-button ops-button-primary min-h-9! px-2.5!"><Plus size={15} aria-hidden="true" />{light ? 'Add Check' : 'New Monitor'}</Link>
          </div>
        </header>

        <main className="mx-auto grid max-w-[1480px] gap-4 p-3 sm:p-5 lg:gap-5 lg:p-7">
          <div className="flex flex-wrap items-end justify-between gap-2">
            <div className="grid gap-1">
              <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">{section === 'Overview' ? 'Monitoring overview' : section}</h1>
              <p className="text-xs text-muted">{demo ? `Simulated telemetry · ${environment}` : 'Account-owned monitors and check results'}</p>
            </div>
            {!demo && <Link to={ROUTES.LIVE_DATA} className="ops-button min-h-9!"><Database size={14} aria-hidden="true" />Live data</Link>}
          </div>

          {error && <p role="alert" className={`${panelClass} p-3 text-sm`}>{error}</p>}
          {!demo && !data && !error && <p role="status" className="text-sm text-muted">Loading workspace telemetry…</p>}
          {section === 'Overview' && <>
            <Summary data={data} demo={demo} light={light} range={range} />
            <div className="grid min-w-0 gap-3 xl:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
              <TelemetryChart data={data?.telemetry || []} range={range} light={light} demo={demo} />
              {light ? <IncidentFeed endpoints={endpoints} /> : <UptimeHistory days={data?.uptime || []} now={data?.to || now} />}
            </div>
          </>}
          {showTable && <EndpointsTable endpoints={endpoints} filter={filter} setFilter={setFilter}
            query={query} setQuery={setQuery} searchRef={searchRef} demo={demo} light={light} />}
          {section === 'Monitors' && !demo && <Link to={ROUTES.MONITORS} className="ops-button justify-self-start">Manage monitor settings <ArrowRight size={14} /></Link>}
          {['Incidents', 'Alerts'].includes(section) && <>
            <IncidentFeed endpoints={endpoints} />
            {section === 'Alerts' && <p className="text-xs text-muted">This feed shows current check failures. Delivery channels are not configured here.</p>}
          </>}
          {section === 'Logs' && <section className={`${panelClass} p-4`}>
            <h2 className="mb-3! text-sm font-semibold">Latest check activity</h2>
            {!checked.length && <p className="text-sm text-muted">No checks have been recorded.</p>}
            <ul className="grid gap-2">
              {checked.map((item) => <li key={item.id} className="flex flex-wrap items-center gap-2 border-t border-solid border-edge pt-2 text-xs">
                <Clock3 size={13} aria-hidden="true" /><time className={monoClass} dateTime={item.checked}>{timeLabel(item.checked)}</time>
                <span>{item.name}</span><StatusDot status={item.status} /><span className="text-muted">{statusLabels[item.status]}</span>
              </li>)}
            </ul>
          </section>}
          {section === 'Settings' && <section className={`${panelClass} grid gap-3 p-4`}>
            <h2 className="text-sm font-semibold">Appearance</h2>
            <button type="button" className="ops-button justify-self-start" onClick={onThemeToggle}>{light ? 'Use dark mode' : 'Use light mode'}</button>
            {!demo && <Link to={ROUTES.BILLING} className="ops-button justify-self-start">Plans and billing</Link>}
            {!demo && <Link to={ROUTES.INTEGRATIONS} className="ops-button justify-self-start">Integrations</Link>}
            {!demo && <button type="button" className="ops-button justify-self-start" onClick={logout}><LogOut size={14} />Sign out</button>}
          </section>}
        </main>
      </div>
    </div>
  )
}
