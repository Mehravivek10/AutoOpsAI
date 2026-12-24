import { useEffect, useState } from 'react'
import { ArrowRight, Check } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { useAuthStore } from '../../store/authStore'
import ApiClient from '../../services/api/ApiClient'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'
import ROUTES from '../../routes/RouteConstants'
import { monoClass, panelClass } from '../observability/display'
import { ProductLogo } from '../observability/ui'

const tiers = [
  { id: 'STARTER', name: 'Starter', description: 'For individuals getting started with website and API monitoring.' },
  { id: 'PRO', name: 'Pro', description: 'For teams checking more services. Includes twice Starter’s active-monitor and saved-resource capacity.' },
  { id: 'ENTERPRISE', name: 'Enterprise', description: 'For larger endpoint inventories. Includes four times Starter’s active-monitor and saved-resource capacity.' },
]

function formatPrice(price) {
  return new Intl.NumberFormat(undefined, { style: 'currency', currency: price.currency })
    .format(price.amount / (10 ** price.decimalPlaces))
}

export function Pricing({ accountPage = false }) {
  const session = useAuthStore((state) => state.session)
  const { search } = useLocation()
  const query = new URLSearchParams(search)
  const selectedPlan = query.get('plan')
  const returned = query.get('checkout')
  const [interval, setIntervalValue] = useState(() => query.get('term') === 'year' ? 'year' : 'month')
  const [plans, setPlans] = useState(null)
  const [account, setAccount] = useState(null)
  const [busy, setBusy] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    ApiClient.get(API_ENDPOINTS.BILLING_PLANS, { signal: controller.signal })
      .then(({ data }) => { if (!controller.signal.aborted) setPlans(data.data) })
      .catch(() => { if (!controller.signal.aborted) setError('Pricing is temporarily unavailable.') })
    return () => controller.abort()
  }, [])

  useEffect(() => {
    if (!session) return
    const controller = new AbortController()
    let attempts = 0
    let timer
    async function load() {
      try {
        const { data } = await ApiClient.get(API_ENDPOINTS.BILLING_ACCOUNT, { signal: controller.signal })
        if (controller.signal.aborted) return
        setAccount(data.data)
        if (returned === 'complete' && data.data.plan === 'STARTER' && attempts++ < 5) {
          timer = window.setTimeout(load, 3000)
        }
      } catch {
        if (!controller.signal.aborted && accountPage) setError('Could not check your subscription status.')
      }
    }
    void load()
    return () => { controller.abort(); window.clearTimeout(timer) }
  }, [session, returned, accountPage])

  async function openStripe(plan) {
    setBusy(plan)
    setError('')
    try {
      const response = plan === 'portal'
        ? await ApiClient.post(API_ENDPOINTS.BILLING_PORTAL)
        : await ApiClient.post(API_ENDPOINTS.BILLING_CHECKOUT, { plan, interval })
      window.location.assign(response.data.data.url)
    } catch (err) {
      setError(err.response?.data?.error || 'Could not open Stripe. Try again.')
      setBusy(null)
    }
  }

  return (
    <section id="pricing" aria-labelledby="pricing-title" className="scroll-mt-20">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div className="grid gap-2">
          <h2 id="pricing-title" className="text-3xl font-semibold tracking-tight sm:text-4xl">{accountPage ? 'Plans and billing' : 'Pricing'}</h2>
          <p className="text-sm text-muted">Every plan includes website and public API checks, incident history, and time-range charts.</p>
        </div>
        <div className="flex gap-1" aria-label="Billing term">
          {[['month', 'Monthly'], ['year', 'Yearly']].map(([value, label]) => (
            <button key={value} type="button" className={`ops-button ${interval === value ? 'ops-active' : ''}`}
              aria-pressed={interval === value} onClick={() => setIntervalValue(value)}>{label}</button>
          ))}
        </div>
      </div>
      {(error || plans?.testMode || plans?.configured === false || returned === 'canceled' || returned === 'complete') && (
        <div role={error ? 'alert' : 'status'} className={`${panelClass} mb-4 grid gap-1 p-3 text-sm`}>
          {error && <p>{error}</p>}
          {plans?.testMode && <p>Stripe test mode is enabled. Checkout will not charge real money.</p>}
          {plans?.configured === false && <p>Paid checkout is unavailable until the workspace administrator connects Stripe.</p>}
          {returned === 'canceled' && <p>Checkout was canceled. You can choose a plan again.</p>}
          {returned === 'complete' && <p>{account?.plan && account.plan !== 'STARTER'
            ? `Your ${tiers.find((tier) => tier.id === account.plan)?.name} plan is active.`
            : 'Returned from Stripe. Your plan will update after Stripe confirms the subscription.'}</p>}
        </div>
      )}
      {accountPage && account?.portalAvailable && (
        <div className={`${panelClass} mb-4 flex flex-wrap items-center justify-between gap-3 p-4`}>
          <div>
            <p className="text-sm font-semibold">Subscription · {tiers.find((tier) => tier.id === account.plan)?.name}</p>
            <p className="text-xs text-muted">{account.subscriptionStatus.replaceAll('_', ' ')}</p>
          </div>
          <button className="ops-button" disabled={busy != null} onClick={() => openStripe('portal')}>
            {busy === 'portal' ? 'Opening Stripe…' : 'Manage billing'}
          </button>
        </div>
      )}
      <div className="grid gap-3 md:grid-cols-3">
        {tiers.map((tier) => {
          const starter = tier.id === 'STARTER'
          const selected = account?.plan === tier.id
          const hasSubscription = account && !['none', 'canceled', 'incomplete_expired'].includes(account.subscriptionStatus)
          const plan = plans?.items.find((item) => item.plan === tier.id)
          const price = plan?.prices.find((item) => item.interval === interval)
          const amount = starter ? 'Free' : price ? formatPrice(price) : 'Unavailable'
          const style = `ops-button mt-auto ${tier.id === 'PRO' ? 'ops-button-primary' : ''}`
          const choices = plan ? [
            `${plan.limits.maxActive} active monitors`,
            `${plan.limits.maxResources} saved resources`,
            `Polling intervals from ${plan.limits.minIntervalSeconds} seconds`,
          ] : []
          return (
            <article key={tier.id} className={`${panelClass} flex flex-col gap-4 p-5 sm:p-6 ${tier.id === 'PRO' || selectedPlan === tier.id ? 'border-action!' : ''}`}>
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-base font-semibold">{tier.name}</h3>
                {selected && <span className="text-xs text-muted">Current plan</span>}
              </div>
              <div className="flex flex-wrap items-baseline gap-1.5">
                <span className={`${monoClass} text-2xl font-semibold tracking-tight`}>{amount}</span>
                {price && <span className="text-xs text-muted">/ {interval}</span>}
              </div>
              <p className="text-sm text-muted">{tier.description}</p>
              <ul className="grid gap-2 text-sm">
                {choices.map((item) => <li key={item} className="flex items-center gap-2"><Check size={14} aria-hidden="true" />{item}</li>)}
              </ul>
              {starter && !hasSubscription ? (
                <Link to={session ? ROUTES.DASHBOARD_HUB : ROUTES.LOGIN} state={session ? undefined : { register: true }} className={style}>
                  {session ? 'Open workspace' : 'Create free account'}<ArrowRight size={14} aria-hidden="true" />
                </Link>
              ) : hasSubscription ? (
                <button type="button" className={style} disabled={busy != null || !account.portalAvailable} onClick={() => openStripe('portal')}>
                  Manage in Stripe<ArrowRight size={14} aria-hidden="true" />
                </button>
              ) : !session && price ? (
                <Link to={ROUTES.LOGIN} state={{ returnPath: ROUTES.BILLING, returnSearch: `?plan=${tier.id}&term=${interval}` }} className={style}>
                  Subscribe to {tier.name}<ArrowRight size={14} aria-hidden="true" />
                </Link>
              ) : (
                <button type="button" className={style} disabled={!price || busy != null} onClick={() => openStripe(tier.id)}>
                  {busy === tier.id ? 'Opening Stripe…' : `Subscribe to ${tier.name}`}<ArrowRight size={14} aria-hidden="true" />
                </button>
              )}
            </article>
          )
        })}
      </div>
    </section>
  )
}

export default function BillingPage() {
  return (
    <div className="ops-ui min-h-screen">
      <header className="border-b border-edge">
        <div className="mx-auto flex max-w-[1280px] items-center justify-between gap-2 px-5 py-4 sm:px-8">
          <ProductLogo />
          <Link className="ops-button" to={ROUTES.DASHBOARD_HUB}>Open workspace</Link>
        </div>
      </header>
      <main className="mx-auto max-w-[1280px] px-5 py-9 sm:px-8 sm:py-12">
        <Pricing accountPage />
      </main>
    </div>
  )
}
