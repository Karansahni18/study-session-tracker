import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Alert, Button, Field, Input } from '../../components/ui'
import { ApiError } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { AuthLayout, SocialButtons } from './AuthLayout'
import { PasswordInput } from './PasswordInput'

export function Register() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ displayName: '', username: '', email: '', password: '' })
  const [fields, setFields] = useState<Record<string, string>>({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const set = (key: keyof typeof form) => (event: React.ChangeEvent<HTMLInputElement>) => {
    setForm((current) => ({ ...current, [key]: event.target.value }))
    setFields((current) => ({ ...current, [key]: '' }))
  }

  function validate(): Record<string, string> {
    const problems: Record<string, string> = {}
    if (!/^[A-Za-z0-9_.-]{3,20}$/.test(form.username)) problems.username = '3 to 20 letters, digits, dots, dashes or underscores'
    if (!/^\S+@\S+\.\S+$/.test(form.email)) problems.email = 'Enter a valid email address'
    if (form.password.length < 10) problems.password = 'Use at least 10 characters'
    return problems
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    const problems = validate()
    setFields(problems)
    setError('')
    if (Object.keys(problems).length) return

    setBusy(true)
    try {
      await register({
        username: form.username.trim(),
        email: form.email.trim(),
        password: form.password,
        displayName: form.displayName.trim() || undefined,
      })
      navigate('/onboarding', { replace: true })
    } catch (caught) {
      if (caught instanceof ApiError) {
        setFields(caught.fields)
        if (!Object.keys(caught.fields).length) setError(caught.message)
      } else {
        setError('Could not reach the server. Is it running?')
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout
      title="Create your account"
      subtitle="Free, and it takes under a minute."
      footer={
        <>
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-primary hover:underline">
            Sign in
          </Link>
        </>
      }
    >
      <SocialButtons />
      <form onSubmit={submit} className="space-y-4" noValidate>
        {error && <Alert>{error}</Alert>}
        <Field label="Your name" htmlFor="displayName" hint="Optional. Shown in greetings and emails.">
          <Input id="displayName" autoComplete="name" maxLength={60} value={form.displayName} onChange={set('displayName')} />
        </Field>
        <Field label="Username" htmlFor="username" error={fields.username}>
          <Input id="username" autoComplete="username" invalid={!!fields.username} value={form.username} onChange={set('username')} />
        </Field>
        <Field label="Email" htmlFor="email" error={fields.email}>
          <Input id="email" type="email" autoComplete="email" invalid={!!fields.email} value={form.email} onChange={set('email')} />
        </Field>
        <Field label="Password" htmlFor="password" error={fields.password} hint="At least 10 characters. A short sentence works well.">
          <PasswordInput id="password" autoComplete="new-password" meter invalid={!!fields.password} value={form.password} onChange={set('password')} />
        </Field>
        <Button type="submit" loading={busy} className="w-full">
          Create account
        </Button>
      </form>
    </AuthLayout>
  )
}
