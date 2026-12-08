import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { BookOpen, Check, Code2 } from 'lucide-react'
import { Alert, Button, Field, Input } from '../../components/ui'
import { ApiError, api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { cx } from '../../lib/format'
import type { User, UserType } from '../../lib/types'

const CHOICES: { type: UserType; icon: typeof Code2; title: string; text: string }[] = [
  { type: 'DEVELOPER', icon: Code2, title: 'Developer', text: 'I am learning to code: DSA, projects, machine learning. Show me the Code Lab when it arrives.' },
  { type: 'NON_DEVELOPER', icon: BookOpen, title: 'Non-developer', text: 'I am studying other subjects. Keep the app focused on sessions, tasks and revision.' },
]

/** Two quick questions after the first sign-in: what kind of learner, and a first subject. */
export function Onboarding() {
  const { user, setUser } = useAuth()
  const navigate = useNavigate()
  const [userType, setUserType] = useState<UserType | null>(user?.userType ?? null)
  const [displayName, setDisplayName] = useState(user?.displayName ?? '')
  const [subject, setSubject] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const timezone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'

  async function finish() {
    if (!userType) return
    setBusy(true)
    setError('')
    try {
      const updated = await api<User>('/api/account/me', {
        method: 'PATCH',
        body: { userType, timezone, displayName: displayName.trim() },
      })
      if (subject.trim()) {
        await api('/api/subjects', { method: 'POST', body: { name: subject.trim() } })
      }
      setUser(updated)
      navigate('/', { replace: true })
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex min-h-full items-center justify-center px-5 py-10">
      <div className="w-full max-w-xl animate-slide-up space-y-6">
        <div>
          <p className="text-sm font-medium text-primary">Welcome{user?.displayName ? `, ${user.displayName}` : ''}</p>
          <h1 className="mt-1 text-2xl font-semibold">Let us set things up for you</h1>
          <p className="mt-1 text-sm text-muted">You can change all of this later in Settings.</p>
        </div>

        {error && <Alert>{error}</Alert>}

        <fieldset>
          <legend className="mb-2 text-sm font-medium">What describes you best?</legend>
          <div className="grid gap-3 sm:grid-cols-2">
            {CHOICES.map(({ type, icon: Icon, title, text }) => {
              const selected = userType === type
              return (
                <button
                  key={type}
                  type="button"
                  role="radio"
                  aria-checked={selected}
                  onClick={() => setUserType(type)}
                  className={cx(
                    'relative rounded-2xl border bg-surface p-4 text-left transition-all',
                    selected ? 'border-primary ring-2 ring-primary/25' : 'border-border hover:border-primary/50',
                  )}
                >
                  {selected && (
                    <span className="absolute right-3 top-3 flex size-5 animate-pop items-center justify-center rounded-full bg-primary text-white">
                      <Check className="size-3" />
                    </span>
                  )}
                  <span className="flex size-10 items-center justify-center rounded-xl bg-primary-soft text-primary">
                    <Icon className="size-5" />
                  </span>
                  <span className="mt-3 block font-medium">{title}</span>
                  <span className="mt-1 block text-sm text-muted">{text}</span>
                </button>
              )
            })}
          </div>
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="What should we call you?" htmlFor="name">
            <Input id="name" maxLength={60} value={displayName} onChange={(e) => setDisplayName(e.target.value)} placeholder={user?.username} />
          </Field>
          <Field label="First subject" htmlFor="subject" hint="Optional. For example: Data Structures.">
            <Input id="subject" maxLength={50} value={subject} onChange={(e) => setSubject(e.target.value)} />
          </Field>
        </div>

        <p className="text-sm text-muted">
          Your timezone looks like <strong className="text-text">{timezone}</strong>. Daily tasks reset at midnight there.
        </p>

        <Button onClick={finish} loading={busy} disabled={!userType} className="w-full sm:w-auto">
          Start studying
        </Button>
      </div>
    </div>
  )
}
