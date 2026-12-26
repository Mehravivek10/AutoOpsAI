import { useState } from 'react'
import { Alert, Button, IconButton, InputAdornment, TextField } from '@mui/material'
import { Activity, ArrowLeft, ArrowRight, CircleAlert, Clock3, Eye, EyeOff } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ProductLogo } from '../../modules/observability/ui'
import { signIn } from '../../services/api/SessionService'
import ROUTES from '../../routes/RouteConstants'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'

const returnPaths = new Set([
  ROUTES.LIVE_DATA, ROUTES.RESOURCE_ONBOARD, ROUTES.MONITORS, ROUTES.DASHBOARD_HUB, ROUTES.BILLING,
])

const capabilities = [
  [Activity, 'Availability and latency', 'Track how your endpoints respond.'],
  [Clock3, 'API data freshness', 'Catch stale or invalid responses.'],
  [CircleAlert, 'Incident history', 'Review checks from failure through recovery.'],
]

function AccountForm({ registration, returnState }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [passwordVisible, setPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const navigate = useNavigate()

  async function submit(event) {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const endpoint = registration ? API_ENDPOINTS.AUTH.REGISTER : API_ENDPOINTS.AUTH.LOGIN
      await signIn(endpoint, { username, password })
      const pathname = returnPaths.has(returnState?.returnPath) ? returnState.returnPath : ROUTES.DASHBOARD_HUB
      const search = typeof returnState?.returnSearch === 'string' && returnState.returnSearch.startsWith('?')
        ? returnState.returnSearch : ''
      navigate({ pathname, search }, { replace: true })
    } catch (err) {
      setError(err.response?.data?.error || (registration
        ? 'Could not create your account. Try again.'
        : 'Could not sign in. Check your credentials and try again.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto w-full max-w-[24rem]">
      <h1 className="text-[2rem] font-semibold leading-tight tracking-[-0.045em] sm:text-[2.4rem]">
        {registration ? 'Create your account' : 'Sign in'}
      </h1>
      <p className="mt-2! text-sm leading-relaxed text-muted">
        {registration ? 'Set up your monitoring workspace.' : 'Access your monitors and incident history.'}
      </p>
      <form className="mt-8 grid gap-5" onSubmit={submit} aria-busy={submitting}>
        {error && <Alert severity="error">{error}</Alert>}
        <TextField label="Username" autoComplete="username" value={username}
          onChange={(event) => setUsername(event.target.value)} required fullWidth
          inputProps={{ maxLength: 150, spellCheck: false, autoCapitalize: 'none' }}
          sx={{ '& .MuiInputBase-root': { minHeight: 48 } }} />
        <TextField label="Password" type={passwordVisible ? 'text' : 'password'}
          autoComplete={registration ? 'new-password' : 'current-password'}
          helperText={registration ? 'Use at least 12 characters.' : undefined}
          value={password} onChange={(event) => setPassword(event.target.value)} required fullWidth
          inputProps={{ minLength: registration ? 12 : undefined, maxLength: 72 }}
          sx={{ '& .MuiInputBase-root': { minHeight: 48 } }}
          InputProps={{ endAdornment: (
            <InputAdornment position="end">
              <IconButton type="button" edge="end" size="small" aria-label={passwordVisible ? 'Hide password' : 'Show password'}
                onClick={() => setPasswordVisible((visible) => !visible)}>
                {passwordVisible ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
              </IconButton>
            </InputAdornment>
          ) }} />
        <Button type="submit" variant="contained" fullWidth disabled={submitting}
          endIcon={!submitting && <ArrowRight size={16} aria-hidden="true" />} sx={{ minHeight: 48 }}>
          {submitting
            ? (registration ? 'Creating account…' : 'Signing in…')
            : (registration ? 'Create account' : 'Sign in')}
        </Button>
      </form>
      <p className="mt-6! border-t border-edge pt-5 text-sm text-muted">
        {registration ? 'Already have an account?' : 'New to AutoOpsAI?'}{' '}
        <Link to={registration ? ROUTES.LOGIN : ROUTES.REGISTER} state={{ ...returnState, register: false }}
          className="font-semibold text-ink! underline! underline-offset-4">
          {registration ? 'Sign in' : 'Create an account'}
        </Link>
      </p>
    </div>
  )
}

export default function Login() {
  const { pathname, state } = useLocation()
  const registration = pathname === ROUTES.REGISTER || state?.register === true

  return (
    <div className="ops-ui grid min-h-dvh grid-rows-[auto_1fr]">
      <header className="border-b border-edge">
        <div className="mx-auto flex min-h-16 max-w-[1440px] items-center justify-between gap-3 px-5 sm:px-8">
          <ProductLogo />
          <Link to={ROUTES.HOME} className="inline-flex items-center gap-2 text-sm text-muted! hover:text-ink!">
            <ArrowLeft size={15} aria-hidden="true" /> Back to home
          </Link>
        </div>
      </header>
      <main className="mx-auto grid w-full max-w-[1440px] lg:grid-cols-[1fr_0.9fr]">
        <section aria-label={registration ? 'Create your account' : 'Sign in'} className="grid items-center px-5 py-12 sm:px-8 lg:py-20">
          <AccountForm key={registration ? 'register' : 'login'} registration={registration} returnState={state} />
        </section>
        <aside className="ops-preview relative isolate hidden overflow-hidden border-l border-edge px-10 py-14 lg:grid lg:items-center xl:px-16">
          <div aria-hidden="true" className="ops-grid-background pointer-events-none absolute inset-0 -z-10" />
          <div className="mx-auto w-full max-w-[26rem]">
            <h2 className="max-w-[15ch] text-[2.6rem] leading-[1.08] font-semibold tracking-[-0.05em]">Know when a critical API fails.</h2>
            <ul aria-label="Monitoring capabilities" className="mt-8! divide-y divide-edge rounded-xl border border-edge bg-canvas">
              {capabilities.map(([Icon, title, detail]) => (
                <li key={title} className="flex gap-4 px-5 py-4">
                  <Icon size={18} aria-hidden="true" className="mt-0.5 shrink-0 text-muted" />
                  <div><p className="text-sm font-semibold">{title}</p><p className="text-xs text-muted">{detail}</p></div>
                </li>
              ))}
            </ul>
          </div>
        </aside>
      </main>
    </div>
  )
}
