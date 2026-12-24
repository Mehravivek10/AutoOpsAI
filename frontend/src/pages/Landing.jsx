import { useState } from 'react'
import { Activity, ArrowRight, Bell, ChevronRight, Globe2, Menu, Radio, Signal, Webhook, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { ProductLogo, StatusDot, UptimeBars } from '../modules/observability/ui'
import { monoClass, panelClass } from '../modules/observability/display'
import ROUTES from '../routes/RouteConstants'

const nav = [['Features', '#features'], ['Integrations', '#integrations'], ['Status', '#status'], ['Pricing', '#pricing']]
const regions = ['US-East', 'EU-Central', 'AP-South']
const features = [
  [Activity, 'Real-time telemetry', 'Inspect response latency, uptime, and the data your APIs return.'],
  [Bell, 'Instant incident alerts', 'See how an incident could surface the failing check and when it started.', 'Preview'],
  [Globe2, 'Multi-region checks', 'Compare example probe results across three locations.', 'Preview'],
  [Radio, 'Public status pages', 'Preview a shareable health summary for services and regions.', 'Preview'],
]
const plans = [
  { name: 'Starter', cost: '$0', summary: 'For a small monitoring workspace.', items: ['Website and API checks', 'Shared live data catalog', 'Time-range history'] },
  { name: 'Pro', cost: '$29', annual: '$24', summary: 'For teams managing production services.', items: ['Expanded monitoring quotas', 'Incident review', 'Multi-region monitoring'] },
  { name: 'Enterprise', cost: 'Custom', summary: 'For teams with tailored operating requirements.', items: ['Tailored retention', 'Organization access controls', 'Dedicated support'] },
]
const demoUptime = Array.from({ length: 30 }, (_, index) => ({ status: index === 12 ? 'degraded' : 'up' }))
const chartPreview = {
  Latency: { value: '142 ms', detail: 'Median response time', line: '0,69 20,58 37,66 59,52 80,65 99,44 118,49 137,37 157,48 177,30 197,32 217,49 239,38 259,48 280,34 300,46 320,27 339,39 360,24 380,31' },
  Uptime: { value: '99.98%', detail: 'Successful checks', line: '0,18 45,18 55,61 67,18 135,18 164,18 176,46 185,18 248,18 272,18 280,37 290,18 380,18' },
  Errors: { value: '0.02%', detail: 'Failed checks', line: '0,78 35,78 55,45 72,78 120,78 170,78 189,57 208,78 249,78 278,67 292,78 335,78 380,78' },
}
const outer = 'mx-auto w-full max-w-[1312px] px-5 sm:px-8 lg:px-12'
const sectionTitle = 'text-3xl leading-tight font-semibold tracking-tight sm:text-4xl'

function DashboardPreview() {
  const [metric, setMetric] = useState('Latency')
  const selected = chartPreview[metric]

  return (
    <section aria-label="Monitoring dashboard preview" className={`${panelClass} overflow-hidden`}>
      <div className="flex items-center justify-between gap-2 border-b border-solid border-edge px-4 py-3 sm:px-5">
        <div className="flex min-w-0 items-center gap-2 text-xs font-semibold"><Activity size={15} /> API overview</div>
        <span className={`${monoClass} inline-flex shrink-0 items-center gap-2 text-[10px] text-muted`}><StatusDot pulse /> Simulated</span>
      </div>
      <div className="px-4 py-4 sm:px-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-xs text-muted">{selected.detail}</p>
            <p className={`${monoClass} text-[1.7rem] font-semibold tracking-tight`}>{selected.value}</p>
          </div>
          <div className="flex flex-wrap gap-1" aria-label="Preview metric">
            {Object.keys(chartPreview).map((key) => (
              <button type="button" key={key} className={`ops-button min-h-0! px-2! py-1! text-[11px]! ${key === metric ? 'ops-active' : ''}`}
                aria-pressed={metric === key} onClick={() => setMetric(key)}>{key}</button>
            ))}
          </div>
        </div>
        <svg viewBox="0 0 380 100" className="block h-[108px] w-full" preserveAspectRatio="none" aria-label={`${metric} sample trend`} role="img">
          {[18, 42, 66, 90].map((y) => <line key={y} x1="0" x2="380" y1={y} y2={y} stroke="var(--ops-edge)" vectorEffect="non-scaling-stroke" />)}
          <polygon points={`0,99 ${selected.line} 380,99`} fill="var(--ops-ink)" fillOpacity=".07" />
          <polyline points={selected.line} fill="none" stroke="var(--ops-ink)" strokeWidth="1.5" vectorEffect="non-scaling-stroke" />
        </svg>
        <div className={`${monoClass} flex justify-between text-[10px] text-muted`}><span>09:00</span><span>09:30</span><span>10:00</span></div>
        <div className="mt-4 border-t border-solid border-edge pt-3">
          <div className="mb-2 flex justify-between gap-2 text-xs"><span>30-day uptime</span><span className={`${monoClass} text-muted`}>99.98%</span></div>
          <UptimeBars days={demoUptime} small />
        </div>
      </div>
    </section>
  )
}

function Pricing({ start }) {
  const [annual, setAnnual] = useState(false)
  return (
    <section id="pricing" className={`${outer} scroll-mt-24 pb-20 pt-16`}>
      <div className="mb-7 flex flex-wrap items-end justify-between gap-4">
        <div className="space-y-2"><h2 className={sectionTitle}>Pricing</h2><p className="text-sm text-muted">Illustrative plans. Billing is not enabled.</p></div>
        <div className="flex gap-1" aria-label="Billing period">
          <button type="button" className={`ops-button ${!annual ? 'ops-active' : ''}`} aria-pressed={!annual} onClick={() => setAnnual(false)}>Monthly</button>
          <button type="button" className={`ops-button ${annual ? 'ops-active' : ''}`} aria-pressed={annual} onClick={() => setAnnual(true)}>Yearly</button>
        </div>
      </div>
      <div className="grid gap-3 md:grid-cols-3">
        {plans.map((plan) => (
          <article key={plan.name} className={`${panelClass} flex flex-col gap-4 p-5 sm:p-6 ${plan.name === 'Pro' ? 'border-action!' : ''}`}>
            <h3 className="text-base font-semibold">{plan.name}</h3>
            <div className="flex items-baseline gap-1.5">
              <span className={`${monoClass} text-3xl font-semibold tracking-tight`}>{annual && plan.annual ? plan.annual : plan.cost}</span>
              {plan.cost !== 'Custom' && <span className="text-xs text-muted">/ month</span>}
            </div>
            <p className="text-sm text-muted">{plan.summary}</p>
            <ul className="grid gap-2 text-sm">
              {plan.items.map((item) => <li key={item} className="flex items-center gap-2"><ChevronRight size={14} aria-hidden="true" />{item}</li>)}
            </ul>
            <Link to={plan.name === 'Starter' ? start : ROUTES.DEMO} className={`ops-button mt-auto ${plan.name === 'Pro' ? 'ops-button-primary' : ''}`}>
              {plan.name === 'Starter' ? 'Get started' : 'Explore preview'}<ArrowRight size={14} aria-hidden="true" />
            </Link>
          </article>
        ))}
      </div>
    </section>
  )
}

export default function Landing() {
  const signedIn = useAuthStore((state) => Boolean(state.session))
  const [menu, setMenu] = useState(false)
  const start = signedIn ? ROUTES.DASHBOARD_HUB : ROUTES.LOGIN

  return (
    <div className="ops-ui min-h-screen">
      <header className="sticky top-0 z-20 border-b border-solid border-edge bg-[#09090bef] backdrop-blur-md">
        <div className={`${outer} flex min-h-16 items-center justify-between gap-3`}>
          <ProductLogo />
          <nav aria-label="Main navigation" className="hidden items-center gap-6 md:flex">
            {nav.map(([label, href]) => <a key={href} href={href} className="text-sm text-muted! hover:text-ink!">{label}</a>)}
          </nav>
          <div className="flex items-center gap-3">
            <Link to={start} className="hidden text-sm font-medium sm:block">{signedIn ? 'Dashboard' : 'Log in'}</Link>
            <Link to={start} className="ops-button ops-button-primary hidden! sm:inline-flex!">Start Monitoring <ArrowRight size={14} aria-hidden="true" /></Link>
            <button type="button" className="ops-button px-2! md:hidden!" aria-label={menu ? 'Close navigation' : 'Open navigation'}
              aria-expanded={menu} aria-controls="mobile-navigation" onClick={() => setMenu(!menu)}>{menu ? <X size={18} /> : <Menu size={18} />}</button>
          </div>
        </div>
        <nav id="mobile-navigation" aria-label="Mobile navigation" hidden={!menu} className={`${outer} grid gap-4 border-t border-solid border-edge py-4 md:hidden`}>
          {nav.map(([label, href]) => <a key={href} href={href} onClick={() => setMenu(false)} className="text-sm">{label}</a>)}
          <Link to={start} className="ops-button ops-button-primary">{signedIn ? 'Dashboard' : 'Log in'}</Link>
        </nav>
      </header>

      <main>
        <section className="relative isolate overflow-hidden">
          <div aria-hidden="true" className="ops-grid-background pointer-events-none absolute inset-0 -z-10" />
          <div className={`${outer} grid items-center gap-8 pb-14 pt-14 md:grid-cols-[1fr_0.92fr] md:gap-10 md:py-[88px] lg:gap-14`}>
            <div className="space-y-5">
              <div className={`${monoClass} inline-flex items-center gap-1.5 rounded-full border border-solid border-edge bg-panel px-2.5 py-1.5 text-[10px] text-muted sm:text-xs`}>
                <Signal size={12} aria-hidden="true" /> 99.99% Uptime SLA • Sub-second Alerts
              </div>
              <h1 className="text-[clamp(2.75rem,5vw,4.4rem)] leading-[1.02] font-semibold tracking-[-0.07em]">Monitor resources. <span className="block">Catch outages.</span></h1>
              <p className="max-w-[47ch] text-[15px] leading-relaxed text-muted sm:text-base">Track infrastructure and APIs in real time. Inspect latency, catch failures, and see whether the data behind your services is still fresh.</p>
              <div className="flex flex-wrap gap-2.5">
                <Link to={start} className="ops-button ops-button-primary">Start Monitoring <ArrowRight size={15} aria-hidden="true" /></Link>
                <Link to={ROUTES.DEMO} className="ops-button"><Activity size={15} aria-hidden="true" /> View dashboard demo</Link>
              </div>
              <p className="text-xs text-muted">SLA and alert speed shown for illustration.</p>
            </div>
            <DashboardPreview />
          </div>
        </section>

        <section id="status" aria-label="Simulated regional status" className="scroll-mt-20 border-y border-solid border-edge bg-panel">
          <div className={`${outer} flex min-h-14 flex-wrap items-center justify-between gap-x-5 gap-y-2 py-3`}>
            <span className={`${monoClass} text-[11px] text-muted`}>REGIONAL STATUS · SIMULATED</span>
            <ul className="flex flex-wrap gap-x-6 gap-y-2">
              {regions.map((region) => <li key={region} className={`${monoClass} flex items-center gap-2 text-[11px]`}><StatusDot pulse /> <span>{region}</span><span className="sr-only">Operational</span></li>)}
            </ul>
          </div>
        </section>

        <section id="features" className={`${outer} scroll-mt-16 py-16`}>
          <h2 className={`${sectionTitle} mb-6!`}>Inside the monitoring workspace</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            {features.map(([Icon, title, detail, flag]) => (
              <article key={title} className={`${panelClass} flex min-h-36 flex-col justify-between gap-4 p-5 sm:p-6`}>
                <div className="flex justify-between gap-2"><Icon size={21} strokeWidth={1.6} aria-hidden="true" />{flag && <span className={`${monoClass} text-[10px] text-muted`}>{flag}</span>}</div>
                <div className="space-y-1"><h3 className="text-base font-semibold">{title}</h3><p className="text-sm text-muted">{detail}</p></div>
              </article>
            ))}
          </div>
        </section>

        <section id="integrations" className="scroll-mt-16 border-y border-solid border-edge bg-panel">
          <div className={`${outer} flex flex-wrap items-center justify-between gap-5 py-10`}>
            <div className="space-y-2"><h2 className="text-2xl font-semibold tracking-tight">Integrations</h2><p className="text-sm text-muted">Explore built-in feeds or monitor a public API endpoint.</p></div>
            <div className="flex flex-wrap gap-2">
              {['Open-Meteo', 'USGS', 'GitHub'].map((source) => (
                <Link key={source} className="ops-button" to={ROUTES.LIVE_DATA}><Webhook size={14} aria-hidden="true" />{source}</Link>
              ))}
            </div>
          </div>
        </section>
        <Pricing start={start} />
      </main>
      <footer className="border-t border-solid border-edge bg-panel">
        <div className={`${outer} flex flex-wrap items-center justify-between gap-4 py-5`}>
          <ProductLogo />
          <a href="#status" className={`${monoClass} inline-flex items-center gap-2 text-[11px]`}><StatusDot /> All Systems Operational <span className="text-muted">· Preview</span></a>
        </div>
      </footer>
    </div>
  )
}
