import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { CheckCircle2, MailCheck, XCircle } from 'lucide-react'
import { Alert, Button, Field, Input, Spinner } from '../../components/ui'
import { ApiError, api, refreshSession } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { AuthLayout } from './AuthLayout'
import { PasswordInput } from './PasswordInput'

const BACK_TO_SIGN_IN = (
  <Link to="/login" className="font-medium text-primary hover:underline">
    Back to sign in
  </Link>
)

export function ForgotPassword() {
  const [email, setEmail] = useState('')
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await api('/api/auth/forgot-password', { method: 'POST', body: { email: email.trim() } })
      setSent(true)
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server.')
    } finally {
      setBusy(false)
    }
  }

  if (sent) {
    return (
      <AuthLayout title="Check your inbox" footer={BACK_TO_SIGN_IN}>
        <div className="flex gap-3 rounded-xl bg-primary-soft p-4 text-sm">
          <MailCheck className="mt-0.5 size-5 shrink-0 text-primary" />
          <p>
            If an account uses <strong>{email}</strong>, a link to choose a new password is on its way. It works for 30 minutes.
          </p>
        </div>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout title="Forgot your password?" subtitle="Enter your email and we will send you a link to choose a new one." footer={BACK_TO_SIGN_IN}>
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="Email" htmlFor="email">
          <Input id="email" type="email" autoComplete="email" autoFocus value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Button type="submit" loading={busy} disabled={!email} className="w-full">
          Send reset link
        </Button>
      </form>
    </AuthLayout>
  )
}

export function ResetPassword() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const token = params.get('token') ?? ''
  const [password, setPassword] = useState('')
  const [error, setError] = useState(token ? '' : 'This link is incomplete. Request a new one.')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await api('/api/auth/reset-password', { method: 'POST', body: { token, newPassword: password } })
      navigate('/login?reset=done', { replace: true })
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Choose a new password" subtitle="You will be signed out on every device." footer={BACK_TO_SIGN_IN}>
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="New password" htmlFor="password" hint="At least 10 characters.">
          <PasswordInput id="password" autoComplete="new-password" autoFocus meter value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <Button type="submit" loading={busy} disabled={!token || password.length < 10} className="w-full">
          Change password
        </Button>
      </form>
    </AuthLayout>
  )
}

export function VerifyEmail() {
  const [params] = useSearchParams()
  const { status, reload } = useAuth()
  const [state, setState] = useState<'working' | 'done' | 'failed'>('working')
  const [message, setMessage] = useState('')
  const started = useRef(false)

  useEffect(() => {
    // The link is single-use, so it must be sent exactly once (React runs effects twice in development).
    if (started.current) return
    started.current = true

    api<{ message: string }>('/api/auth/verify-email', { method: 'POST', body: { token: params.get('token') ?? '' } })
      .then(() => setState('done'))
      .catch((caught) => {
        setMessage(caught instanceof ApiError ? caught.message : 'Could not reach the server.')
        setState('failed')
      })
  }, [params])

  useEffect(() => {
    // Pick up the new "verified" flag (and a possible role change) if this browser is signed in.
    if (state === 'done' && status === 'signedIn') void reload()
  }, [state, status, reload])

  return (
    <AuthLayout title="Email confirmation">
      {state === 'working' && <Spinner label="Confirming your email" />}
      {state === 'done' && (
        <div className="space-y-4">
          <div className="flex gap-3 rounded-xl bg-success-soft p-4 text-sm text-success">
            <CheckCircle2 className="mt-0.5 size-5 shrink-0" />
            <p>Your email address is confirmed. Reminders can now reach you by email.</p>
          </div>
          <Link to="/" className="block">
            <Button className="w-full">Continue</Button>
          </Link>
        </div>
      )}
      {state === 'failed' && (
        <div className="space-y-4">
          <div className="flex gap-3 rounded-xl bg-danger-soft p-4 text-sm text-danger">
            <XCircle className="mt-0.5 size-5 shrink-0" />
            <p>{message}</p>
          </div>
          <p className="text-sm text-muted">You can ask for a new link from Settings after signing in.</p>
          <Link to="/" className="block">
            <Button variant="secondary" className="w-full">
              Go to the app
            </Button>
          </Link>
        </div>
      )}
    </AuthLayout>
  )
}

/** Where Google or GitHub sign-in lands. The server has set the refresh cookie; trade it for a session. */
export function OAuthCallback() {
  const navigate = useNavigate()
  const started = useRef(false)

  useEffect(() => {
    if (started.current) return
    started.current = true
    refreshSession().then((user) => {
      if (!user) navigate('/login?error=oauth_failed', { replace: true })
      else navigate(user.onboarded ? '/' : '/onboarding', { replace: true })
    })
  }, [navigate])

  return (
    <div className="flex min-h-full items-center justify-center">
      <Spinner label="Signing you in" />
    </div>
  )
}
