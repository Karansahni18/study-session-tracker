import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Laptop, MailCheck } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Alert, Badge, Button, Card, CardTitle, Field, Input, Select, Spinner, Toggle, toast } from '../components/ui'
import { ApiError, acceptSession, api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { dateTimeLabel, minutesLabel } from '../lib/format'
import type { AuthResponse, DeviceSession, NotificationPreferences, SpotifyStatus, User, UserType } from '../lib/types'
import { PasswordInput } from './auth/PasswordInput'
import { DataCard, PhoneCard, TwoFactorCard } from './SecuritySettings'

function message(error: unknown): string {
  return error instanceof ApiError ? error.message : 'Could not reach the server.'
}

function ProfileCard() {
  const { user, setUser } = useAuth()
  const [displayName, setDisplayName] = useState(user?.displayName ?? '')
  const [userType, setUserType] = useState<UserType>(user?.userType ?? 'NON_DEVELOPER')
  const [timezone, setTimezone] = useState(user?.timezone ?? 'UTC')
  const zones = typeof Intl.supportedValuesOf === 'function' ? Intl.supportedValuesOf('timeZone') : [timezone]

  const save = useMutation({
    mutationFn: () => api<User>('/api/account/me', { method: 'PATCH', body: { displayName, userType, timezone } }),
    onSuccess: (updated) => {
      setUser(updated)
      toast.success('Profile saved')
    },
    onError: (error) => toast.error(message(error)),
  })

  return (
    <Card>
      <CardTitle action={<Badge tone="primary">{user?.role.replace('_', ' ')}</Badge>}>Profile</CardTitle>
      <form
        className="grid gap-4 sm:grid-cols-2"
        onSubmit={(event) => {
          event.preventDefault()
          save.mutate()
        }}
      >
        <Field label="Name" htmlFor="profile-name">
          <Input id="profile-name" maxLength={60} value={displayName} onChange={(e) => setDisplayName(e.target.value)} />
        </Field>
        <Field label="Username" htmlFor="profile-username" hint="Cannot be changed.">
          <Input id="profile-username" value={user?.username ?? ''} disabled readOnly />
        </Field>
        <Field label="I am a" htmlFor="profile-type" hint="Developers get the Code Lab when it arrives.">
          <Select id="profile-type" value={userType} onChange={(e) => setUserType(e.target.value as UserType)}>
            <option value="DEVELOPER">Developer</option>
            <option value="NON_DEVELOPER">Non-developer</option>
          </Select>
        </Field>
        <Field label="Timezone" htmlFor="profile-zone" hint="Daily tasks reset at midnight here.">
          <Select id="profile-zone" value={timezone} onChange={(e) => setTimezone(e.target.value)}>
            {!zones.includes(timezone) && <option value={timezone}>{timezone}</option>}
            {zones.map((zone) => (
              <option key={zone} value={zone}>
                {zone}
              </option>
            ))}
          </Select>
        </Field>
        <div className="sm:col-span-2">
          <Button type="submit" loading={save.isPending}>
            Save profile
          </Button>
        </div>
      </form>
    </Card>
  )
}

function EmailCard() {
  const { user, setUser } = useAuth()
  const [email, setEmail] = useState('')
  const [currentPassword, setCurrentPassword] = useState('')

  const save = useMutation({
    mutationFn: () => api<User>('/api/account/email', { method: 'POST', body: { email: email.trim(), currentPassword: currentPassword || null } }),
    onSuccess: (updated) => {
      setUser(updated)
      setEmail('')
      setCurrentPassword('')
      toast.success(`Confirmation link sent to ${updated.email}`)
    },
  })

  return (
    <Card>
      <CardTitle>Email address</CardTitle>
      <p className="mb-4 flex flex-wrap items-center gap-2 text-sm">
        {user?.email ? (
          <>
            <MailCheck className="size-4 text-muted" /> {user.email}
            <Badge tone={user.emailVerified ? 'success' : 'warning'}>{user.emailVerified ? 'Confirmed' : 'Not confirmed'}</Badge>
          </>
        ) : (
          <span className="text-muted">No email on this account yet. Without one you cannot reset a forgotten password.</span>
        )}
      </p>
      <form
        className="grid gap-4 sm:grid-cols-2"
        onSubmit={(event) => {
          event.preventDefault()
          save.mutate()
        }}
      >
        {save.error && (
          <div className="sm:col-span-2">
            <Alert>{message(save.error)}</Alert>
          </div>
        )}
        <Field label={user?.email ? 'New email address' : 'Email address'} htmlFor="new-email">
          <Input id="new-email" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        {user?.hasPassword && (
          <Field label="Current password" htmlFor="email-password">
            <PasswordInput id="email-password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
          </Field>
        )}
        <div className="sm:col-span-2">
          <Button type="submit" loading={save.isPending} disabled={!email || (user?.hasPassword && !currentPassword)}>
            {user?.email ? 'Change email' : 'Add email'}
          </Button>
        </div>
      </form>
    </Card>
  )
}

function PasswordCard() {
  const { user } = useAuth()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')

  const save = useMutation({
    mutationFn: () => api<AuthResponse>('/api/account/password', { method: 'POST', body: { currentPassword: currentPassword || null, newPassword } }),
    onSuccess: (response) => {
      // Every other device was signed out; this one continues with the new tokens.
      acceptSession(response)
      setCurrentPassword('')
      setNewPassword('')
      toast.success('Password changed. Other devices were signed out.')
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <Card>
      <CardTitle>{user?.hasPassword ? 'Change password' : 'Set a password'}</CardTitle>
      {!user?.hasPassword && <p className="mb-4 text-sm text-muted">You signed up with Google or GitHub. Adding a password lets you sign in with your email as well.</p>}
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={submit}>
        {save.error && (
          <div className="sm:col-span-2">
            <Alert>{message(save.error)}</Alert>
          </div>
        )}
        {user?.hasPassword && (
          <Field label="Current password" htmlFor="current-password">
            <PasswordInput id="current-password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
          </Field>
        )}
        <Field label="New password" htmlFor="new-password" hint="At least 10 characters.">
          <PasswordInput id="new-password" autoComplete="new-password" meter value={newPassword} onChange={(e) => setNewPassword(e.target.value)} />
        </Field>
        <div className="sm:col-span-2">
          <Button type="submit" loading={save.isPending} disabled={newPassword.length < 10 || (user?.hasPassword && !currentPassword)}>
            Save password
          </Button>
        </div>
      </form>
    </Card>
  )
}

function NotificationsCard() {
  const queryClient = useQueryClient()
  const { data } = useQuery({ queryKey: ['notification-preferences'], queryFn: () => api<NotificationPreferences>('/api/account/notifications') })
  const [form, setForm] = useState<NotificationPreferences | null>(null)

  useEffect(() => {
    if (data) setForm(data)
  }, [data])

  const save = useMutation({
    mutationFn: (next: NotificationPreferences) =>
      api<NotificationPreferences>('/api/account/notifications', {
        method: 'PUT',
        body: { email: next.email, inApp: next.inApp, sms: next.sms, whatsapp: next.whatsapp, quietStart: next.quietStart || null, quietEnd: next.quietEnd || null, phone: next.phone || '' },
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(['notification-preferences'], updated)
      toast.success('Notification settings saved')
    },
    onError: (error) => toast.error(message(error)),
  })

  if (!form) {
    return (
      <Card>
        <Spinner />
      </Card>
    )
  }

  const set = <K extends keyof NotificationPreferences>(key: K, value: NotificationPreferences[K]) => setForm((current) => (current ? { ...current, [key]: value } : current))

  const channels: { key: 'inApp' | 'email' | 'sms' | 'whatsapp'; label: string; note: string; available: boolean }[] = [
    { key: 'inApp', label: 'In the app', note: 'Under the bell icon.', available: true },
    { key: 'email', label: 'Email', note: form.emailUsable ? 'To your confirmed address.' : 'Confirm your email address first.', available: form.emailUsable },
    { key: 'sms', label: 'SMS', note: form.smsAvailable ? 'To your phone number.' : 'Not switched on for this server yet.', available: form.smsAvailable },
    { key: 'whatsapp', label: 'WhatsApp', note: form.whatsappAvailable ? 'To your phone number.' : 'Not switched on for this server yet.', available: form.whatsappAvailable },
  ]

  return (
    <Card>
      <CardTitle>Reminders</CardTitle>
      <p className="mb-4 text-sm text-muted">When a task with a reminder passes its time without being ticked, you are told once on each channel below.</p>
      <ul className="divide-y divide-border">
        {channels.map((channel) => (
          <li key={channel.key} className="flex items-center justify-between gap-4 py-3">
            <div>
              <p className="text-sm font-medium">{channel.label}</p>
              <p className="text-sm text-muted">{channel.note}</p>
            </div>
            <Toggle label={channel.label} checked={form[channel.key] && channel.available} disabled={!channel.available} onChange={(value) => set(channel.key, value)} />
          </li>
        ))}
      </ul>
      <div className="mt-4 grid gap-4 sm:grid-cols-3">
        <Field label="Quiet from" htmlFor="quiet-start" hint="No reminders in this window.">
          <Input id="quiet-start" type="time" value={form.quietStart?.slice(0, 5) ?? ''} onChange={(e) => set('quietStart', e.target.value || null)} />
        </Field>
        <Field label="Quiet until" htmlFor="quiet-end">
          <Input id="quiet-end" type="time" value={form.quietEnd?.slice(0, 5) ?? ''} onChange={(e) => set('quietEnd', e.target.value || null)} />
        </Field>
        <Field label="Phone number" htmlFor="phone" hint="For SMS and WhatsApp later.">
          <Input id="phone" type="tel" placeholder="+919876543210" value={form.phone ?? ''} onChange={(e) => set('phone', e.target.value)} />
        </Field>
      </div>
      <Button className="mt-4" loading={save.isPending} onClick={() => save.mutate(form)}>
        Save reminders
      </Button>
    </Card>
  )
}

function DevicesCard() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const { logout } = useAuth()
  const { data: sessions } = useQuery({ queryKey: ['device-sessions'], queryFn: () => api<DeviceSession[]>('/api/account/sessions') })

  const end = useMutation({
    mutationFn: (id: number) => api<void>(`/api/account/sessions/${id}`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['device-sessions'] }),
    onError: (error) => toast.error(message(error)),
  })
  const endAll = useMutation({
    mutationFn: () => api<void>('/api/account/logout-all', { method: 'POST' }),
    onSuccess: async () => {
      await logout()
      navigate('/login', { replace: true })
    },
  })

  return (
    <Card>
      <CardTitle
        action={
          <Button variant="secondary" size="sm" loading={endAll.isPending} onClick={() => window.confirm('Sign out on every device, including this one?') && endAll.mutate()}>
            Sign out everywhere
          </Button>
        }
      >
        Signed-in devices
      </CardTitle>
      {!sessions ? (
        <Spinner />
      ) : (
        <ul className="divide-y divide-border">
          {sessions.map((session) => (
            <li key={session.id} className="flex items-center gap-3 py-3">
              <Laptop className="size-5 shrink-0 text-muted" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm">{session.device ?? 'Unknown device'}</p>
                <p className="text-xs text-muted">
                  {session.ipAddress ?? 'Unknown address'} · active {dateTimeLabel(session.lastActiveAt)}
                </p>
              </div>
              {session.current ? (
                <Badge tone="success">This device</Badge>
              ) : (
                <Button variant="ghost" size="sm" onClick={() => end.mutate(session.id)}>
                  Sign out
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

function GoalsCard() {
  const { user, setUser } = useAuth()
  const queryClient = useQueryClient()
  const [daily, setDaily] = useState(user?.dailyGoalMinutes ? String(user.dailyGoalMinutes) : '')
  const [weekly, setWeekly] = useState(user?.weeklyGoalMinutes ? String(user.weeklyGoalMinutes) : '')

  const save = useMutation({
    mutationFn: () => api<User>('/api/account/goals', { method: 'PUT', body: { dailyMinutes: daily ? Number(daily) : null, weeklyMinutes: weekly ? Number(weekly) : null } }),
    onSuccess: (updated) => {
      setUser(updated)
      queryClient.invalidateQueries({ queryKey: ['stats'] })
      toast.success('Goals saved')
    },
  })

  return (
    <Card>
      <CardTitle>Study goals</CardTitle>
      <form
        className="grid gap-4 sm:grid-cols-2"
        onSubmit={(event) => {
          event.preventDefault()
          save.mutate()
        }}
      >
        {save.error && (
          <div className="sm:col-span-2">
            <Alert>{message(save.error)}</Alert>
          </div>
        )}
        <Field label="Minutes per day" htmlFor="goal-daily" hint={daily ? `That is ${minutesLabel(Number(daily))} a day.` : 'Leave empty for no daily goal.'}>
          <Input id="goal-daily" type="number" min={5} max={1440} step={5} value={daily} onChange={(e) => setDaily(e.target.value)} placeholder="90" />
        </Field>
        <Field label="Minutes per week" htmlFor="goal-weekly" hint={weekly ? `That is ${minutesLabel(Number(weekly))} a week, Monday to Sunday.` : 'Leave empty for no weekly goal.'}>
          <Input id="goal-weekly" type="number" min={5} max={10080} step={5} value={weekly} onChange={(e) => setWeekly(e.target.value)} placeholder="600" />
        </Field>
        <div className="sm:col-span-2">
          <Button type="submit" loading={save.isPending}>
            Save goals
          </Button>
        </div>
      </form>
    </Card>
  )
}

const SPOTIFY_OUTCOMES: Record<string, [boolean, string]> = {
  connected: [true, 'Spotify connected. Open the music button in the top bar.'],
  declined: [false, 'Spotify was not connected: the request was declined.'],
  failed: [false, 'Spotify could not be connected. Please try again.'],
}

function SpotifyCard() {
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()
  const { data: status } = useQuery({ queryKey: ['spotify-status'], queryFn: () => api<SpotifyStatus>('/api/spotify/status') })

  // Coming back from Spotify, the address carries ?spotify=connected (or declined / failed).
  useEffect(() => {
    const outcome = SPOTIFY_OUTCOMES[params.get('spotify') ?? '']
    if (!outcome) return
    if (outcome[0]) toast.success(outcome[1])
    else toast.error(outcome[1])
    setParams({}, { replace: true })
    void queryClient.invalidateQueries({ queryKey: ['spotify-status'] })
  }, [params, setParams, queryClient])

  const connect = useMutation({
    mutationFn: () => api<{ message: string }>('/api/spotify/connect'),
    onSuccess: (result) => {
      window.location.href = result.message
    },
    onError: (error) => toast.error(message(error)),
  })
  const disconnect = useMutation({
    mutationFn: () => api<void>('/api/spotify', { method: 'DELETE' }),
    onSuccess: () => {
      toast.success('Spotify disconnected')
      return queryClient.invalidateQueries({ queryKey: ['spotify-status'] })
    },
    onError: (error) => toast.error(message(error)),
  })

  return (
    <Card>
      <CardTitle>Spotify</CardTitle>
      {!status ? (
        <Spinner />
      ) : !status.configured ? (
        <p className="text-sm text-muted">Connecting an account is not set up on this server. The music button in the top bar still plays Spotify's focus playlists.</p>
      ) : status.connected ? (
        <div className="flex flex-wrap items-center gap-3">
          <p className="text-sm">
            Connected as <strong>{status.displayName ?? 'your Spotify account'}</strong>
          </p>
          <Badge tone={status.premium ? 'success' : 'warning'}>{status.premium ? 'Premium' : 'Not Premium'}</Badge>
          <Button variant="secondary" size="sm" className="ml-auto" loading={disconnect.isPending} onClick={() => disconnect.mutate()}>
            Disconnect
          </Button>
          {!status.premium && <p className="w-full text-sm text-muted">Spotify only allows full playback inside other sites for Premium accounts, so the embedded player is used instead.</p>}
        </div>
      ) : (
        <div className="space-y-3">
          <p className="text-sm text-muted">Connect a Spotify Premium account to play your own playlists in full from the music button in the top bar. Only a playback permission is requested, and you can disconnect at any time.</p>
          <Button loading={connect.isPending} onClick={() => connect.mutate()}>
            Connect Spotify
          </Button>
        </div>
      )}
    </Card>
  )
}

export function SettingsPage() {
  return (
    <>
      <PageHeader title="Settings" subtitle="Your profile, sign-in details and reminders." />
      <div className="space-y-5">
        <ProfileCard />
        <GoalsCard />
        <NotificationsCard />
        <SpotifyCard />
        <EmailCard />
        <PasswordCard />
        <TwoFactorCard />
        <PhoneCard />
        <DevicesCard />
        <DataCard />
      </div>
    </>
  )
}
