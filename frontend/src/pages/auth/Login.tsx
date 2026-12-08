import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Smartphone } from 'lucide-react'
import { Alert, Button, Field, Input } from '../../components/ui'
import { ApiError, api } from '../../lib/api'
import { useAuth, type SignInStep } from '../../lib/auth'
import type { AuthProviders } from '../../lib/types'
import { AuthLayout, SocialButtons } from './AuthLayout'
import { PasswordInput } from './PasswordInput'

const OAUTH_ERRORS: Record<string, string> = {
  oauth_failed: 'Sign-in with that provider did not complete. Please try again.',
  email_unavailable: 'That account has no verified email address we can use. Verify an email with the provider, or sign up with email instead.',
  account_suspended: 'This account has been suspended.',
}

const BACK = 'text-sm font-medium text-primary hover:underline'

function problem(caught: unknown): string {
  return caught instanceof ApiError ? caught.message : 'Could not reach the server. Is it running?'
}

/** The second step for accounts with two-factor sign-in. */
function TwoFactorStep({ challenge, onDone, onCancel }: { challenge: string; onDone: () => void; onCancel: () => void }) {
  const { completeTwoFactor } = useAuth()
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await completeTwoFactor(challenge, code.trim())
      onDone()
    } catch (caught) {
      setError(problem(caught))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Two-factor sign-in" subtitle="Enter the six-digit code from your authenticator app, or one of your recovery codes.">
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="Code" htmlFor="tfa-code">
          <Input id="tfa-code" autoFocus autoComplete="one-time-code" inputMode="text" maxLength={20} value={code} onChange={(e) => setCode(e.target.value)} placeholder="123456" />
        </Field>
        <Button type="submit" loading={busy} disabled={code.trim().length < 6} className="w-full">
          Verify
        </Button>
        <p className="text-center">
          <button type="button" onClick={onCancel} className={BACK}>
            Use a different account
          </button>
        </p>
      </form>
    </AuthLayout>
  )
}

/** Sign in with a code texted to a phone number the account has confirmed. */
function PhoneSignIn({ onStep, onCancel }: { onStep: (step: SignInStep) => void; onCancel: () => void }) {
  const { loginWithPhone } = useAuth()
  const [phone, setPhone] = useState('')
  const [code, setCode] = useState('')
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      if (!sent) {
        await api('/api/auth/phone/request', { method: 'POST', body: { phone: phone.trim() } })
        setSent(true)
      } else {
        onStep(await loginWithPhone(phone.trim(), code.trim()))
      }
    } catch (caught) {
      setError(problem(caught))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Sign in with your phone" subtitle={sent ? `If an account uses ${phone}, a six-digit code is on its way.` : 'We text a code to a phone number you confirmed in Settings.'}>
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="Phone number" htmlFor="phone" hint="International format, starting with + and the country code.">
          <Input id="phone" type="tel" autoComplete="tel" autoFocus disabled={sent} value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="+919876543210" />
        </Field>
        {sent && (
          <Field label="Code" htmlFor="phone-code">
            <Input id="phone-code" autoFocus autoComplete="one-time-code" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value)} />
          </Field>
        )}
        <Button type="submit" loading={busy} disabled={sent ? code.trim().length !== 6 : phone.trim().length < 9} className="w-full">
          {sent ? 'Sign in' : 'Send code'}
        </Button>
        <p className="text-center">
          <button type="button" onClick={onCancel} className={BACK}>
            Back to password sign-in
          </button>
        </p>
      </form>
    </AuthLayout>
  )
}

export function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState(OAUTH_ERRORS[params.get('error') ?? ''] ?? '')
  const [busy, setBusy] = useState(false)
  const [challenge, setChallenge] = useState<string | null>(null)
  const [byPhone, setByPhone] = useState(false)

  const { data: providers } = useQuery({ queryKey: ['auth-providers'], queryFn: () => api<AuthProviders>('/api/auth/providers'), staleTime: Infinity })

  const finish = () => navigate(params.get('next') || '/', { replace: true })
  const handle = (step: SignInStep) => (step.challenge ? setChallenge(step.challenge) : finish())

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      handle(await login(identifier.trim(), password))
    } catch (caught) {
      setError(problem(caught))
    } finally {
      setBusy(false)
    }
  }

  if (challenge) {
    return (
      <TwoFactorStep
        challenge={challenge}
        onDone={finish}
        onCancel={() => {
          setChallenge(null)
          setPassword('')
        }}
      />
    )
  }
  if (byPhone) return <PhoneSignIn onStep={handle} onCancel={() => setByPhone(false)} />

  return (
    <AuthLayout
      title="Welcome back"
      subtitle="Sign in to pick up where you left off."
      footer={
        <>
          New here?{' '}
          <Link to="/register" className="font-medium text-primary hover:underline">
            Create an account
          </Link>
        </>
      }
    >
      <SocialButtons />
      <form onSubmit={submit} className="space-y-4" noValidate>
        {params.get('reset') === 'done' && !error && <Alert tone="success">Password changed. Sign in with your new password.</Alert>}
        {error && <Alert>{error}</Alert>}
        <Field label="Email or username" htmlFor="identifier">
          <Input id="identifier" autoComplete="username" autoFocus required value={identifier} onChange={(e) => setIdentifier(e.target.value)} />
        </Field>
        <Field label="Password" htmlFor="password">
          <PasswordInput id="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <div className="text-right text-sm">
          <Link to="/forgot-password" className="text-primary hover:underline">
            Forgot your password?
          </Link>
        </div>
        <Button type="submit" loading={busy} disabled={!identifier || !password} className="w-full">
          Sign in
        </Button>
        {providers?.phone && (
          <Button type="button" variant="secondary" className="w-full" onClick={() => setByPhone(true)}>
            <Smartphone className="size-4" /> Sign in with a phone code
          </Button>
        )}
      </form>
    </AuthLayout>
  )
}
