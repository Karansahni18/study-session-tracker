import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Alert, Button, Field, Input } from '../../components/ui'
import { ApiError } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { AuthLayout, SocialButtons } from './AuthLayout'
import { PasswordInput } from './PasswordInput'

const OAUTH_ERRORS: Record<string, string> = {
  oauth_failed: 'Sign-in with that provider did not complete. Please try again.',
  email_unavailable: 'That account has no verified email address we can use. Verify an email with the provider, or sign up with email instead.',
  account_suspended: 'This account has been suspended.',
}

export function Login() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState(OAUTH_ERRORS[params.get('error') ?? ''] ?? '')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await login(identifier.trim(), password)
      navigate(params.get('next') || '/', { replace: true })
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server. Is it running?')
    } finally {
      setBusy(false)
    }
  }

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
      </form>
    </AuthLayout>
  )
}
