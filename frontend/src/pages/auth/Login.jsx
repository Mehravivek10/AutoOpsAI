import { useState } from 'react'
import { Alert, Button, IconButton, InputAdornment, TextField } from '@mui/material'
import { ArrowRight, Eye, EyeOff } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { ProductLogo } from '../../modules/observability/ui'
import { signIn } from '../../services/api/SessionService'
import ROUTES from '../../routes/RouteConstants'
import { API_ENDPOINTS } from '../../services/api/ApiEndpoints'

function AccountForm({ registration, returnState }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [invitationCode, setInvitationCode] = useState('')
  const [passwordVisible, setPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  async function submit(event) {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const endpoint = registration ? API_ENDPOINTS.AUTH.REGISTER : API_ENDPOINTS.AUTH.LOGIN
      const credentials = registration ? { username, password, invitationCode: invitationCode.trim() } : { username, password }
      await signIn(endpoint, credentials)
    } catch (err) {
      setError(err.response?.data?.error || (registration
        ? 'Could not create your account. Try again.'
        : 'Could not sign in. Check your credentials and try again.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="w-full max-w-[27rem] rounded-lg border border-edge bg-panel p-6 sm:p-9">
      <h1 className="font-serif text-[2rem] font-medium leading-tight tracking-[-0.035em] sm:text-[2.25rem]">
        {registration ? 'Accept an invitation' : 'Sign in'}
      </h1>
      <p className="mt-2! text-sm leading-relaxed text-muted">
        {registration ? 'Use the username and code from your invitation.' : 'Access your monitors and incident history.'}
      </p>
      <form className="mt-7 grid gap-5" onSubmit={submit} aria-busy={submitting}>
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
        {registration && (
          <TextField label="Invitation code" value={invitationCode} onChange={(event) => setInvitationCode(event.target.value)}
            required fullWidth inputProps={{ maxLength: 64, spellCheck: false, autoCapitalize: 'none', autoComplete: 'off' }}
            sx={{ '& .MuiInputBase-root': { minHeight: 48 } }} />
        )}
        <Button type="submit" variant="contained" fullWidth disabled={submitting}
          endIcon={!submitting && <ArrowRight size={16} aria-hidden="true" />} sx={{ minHeight: 48 }}>
          {submitting
            ? (registration ? 'Creating account…' : 'Signing in…')
            : (registration ? 'Create account' : 'Sign in')}
        </Button>
      </form>
      <p className="mt-6! border-t border-edge pt-5 text-sm text-muted">
        {registration ? 'Already have an account?' : 'Have an invitation?'}{' '}
        <Link to={registration ? ROUTES.LOGIN : ROUTES.REGISTER} state={returnState}
          className="font-semibold text-ink! underline! underline-offset-4">
          {registration ? 'Sign in' : 'Accept invitation'}
        </Link>
      </p>
    </div>
  )
}

export default function Login() {
  const { pathname, state } = useLocation()
  const registration = pathname === ROUTES.REGISTER

  return (
    <div className="ops-ui grid min-h-dvh grid-rows-[auto_1fr]">
      <header className="border-b border-edge bg-panel">
        <div className="mx-auto flex min-h-16 max-w-[1440px] items-center px-5 sm:px-8">
          <ProductLogo />
        </div>
      </header>
      <main className="grid place-items-center px-5 py-10 sm:py-16">
        <AccountForm key={registration ? 'register' : 'login'} registration={registration} returnState={state} />
      </main>
    </div>
  )
}
