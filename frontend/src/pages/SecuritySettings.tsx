import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Download, ShieldCheck, Trash2 } from 'lucide-react'
import { Alert, Badge, Button, Card, CardTitle, Field, Input, Spinner, toast } from '../components/ui'
import { ApiError, api, clearSession } from '../lib/api'
import { useAuth } from '../lib/auth'
import type { AuthProviders, User } from '../lib/types'
import { PasswordInput } from './auth/PasswordInput'

const message = (error: unknown) => (error instanceof ApiError ? error.message : 'Could not reach the server.')

interface TwoFactorStatus {
  enabled: boolean
  recoveryCodesLeft: number
}

/** Two-factor sign-in with an authenticator app. */
export function TwoFactorCard() {
  const { reload } = useAuth()
  const queryClient = useQueryClient()
  const [setup, setSetup] = useState<{ secret: string; qr: string } | null>(null)
  const [code, setCode] = useState('')
  const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null)

  const { data: status } = useQuery({ queryKey: ['two-factor'], queryFn: () => api<TwoFactorStatus>('/api/account/2fa') })
  const refresh = () => {
    void reload()
    return queryClient.invalidateQueries({ queryKey: ['two-factor'] })
  }

  const begin = useMutation({
    mutationFn: async () => {
      const result = await api<{ secret: string; otpauthUri: string }>('/api/account/2fa/setup', { method: 'POST' })
      // The QR code is drawn here in the browser; the secret is never sent to an outside service.
      const QRCode = await import('qrcode')
      return { secret: result.secret, qr: await QRCode.toDataURL(result.otpauthUri, { margin: 1, width: 200 }) }
    },
    onSuccess: setSetup,
    onError: (error) => toast.error(message(error)),
  })

  const enable = useMutation({
    mutationFn: () => api<{ recoveryCodes: string[] }>('/api/account/2fa/enable', { method: 'POST', body: { code: code.trim() } }),
    onSuccess: (result) => {
      setRecoveryCodes(result.recoveryCodes)
      setSetup(null)
      setCode('')
      return refresh()
    },
  })

  const disable = useMutation({
    mutationFn: () => api<void>('/api/account/2fa/disable', { method: 'POST', body: { code: code.trim() } }),
    onSuccess: () => {
      setCode('')
      setRecoveryCodes(null)
      toast.success('Two-factor sign-in is off')
      return refresh()
    },
  })

  const submit = (action: () => void) => (event: FormEvent) => {
    event.preventDefault()
    action()
  }

  return (
    <Card>
      <CardTitle action={status ? <Badge tone={status.enabled ? 'success' : 'neutral'}>{status.enabled ? 'On' : 'Off'}</Badge> : undefined}>Two-factor sign-in</CardTitle>

      {!status ? (
        <Spinner />
      ) : recoveryCodes ? (
        <div className="space-y-3">
          <Alert tone="success">Two-factor sign-in is on. From now on, signing in with your password also asks for a code from your app.</Alert>
          <p className="text-sm">
            <strong>Save these recovery codes now.</strong> Each one works once if you lose your phone, and they are not shown again.
          </p>
          <ul className="grid grid-cols-2 gap-2 rounded-xl bg-surface-2 p-3 font-mono text-sm sm:grid-cols-4">
            {recoveryCodes.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
          <div className="flex gap-2">
            <Button variant="secondary" size="sm" onClick={() => void navigator.clipboard.writeText(recoveryCodes.join('\n')).then(() => toast.success('Recovery codes copied'))}>
              Copy codes
            </Button>
            <Button size="sm" onClick={() => setRecoveryCodes(null)}>
              I have saved them
            </Button>
          </div>
        </div>
      ) : status.enabled ? (
        <form className="space-y-3" onSubmit={submit(() => disable.mutate())}>
          <p className="text-sm text-muted">
            Signing in with your password also asks for a code from your authenticator app. You have {status.recoveryCodesLeft} recovery {status.recoveryCodesLeft === 1 ? 'code' : 'codes'} left. Sign-in through Google or GitHub relies on that provider's own protection instead.
          </p>
          {disable.error && <Alert>{message(disable.error)}</Alert>}
          <div className="flex flex-wrap items-end gap-2">
            <Field label="Code from your app, or a recovery code" htmlFor="tfa-disable">
              <Input id="tfa-disable" autoComplete="one-time-code" maxLength={20} className="w-56" value={code} onChange={(e) => setCode(e.target.value)} />
            </Field>
            <Button type="submit" variant="danger" loading={disable.isPending} disabled={code.trim().length < 6}>
              Turn off
            </Button>
          </div>
        </form>
      ) : setup ? (
        <form className="space-y-4" onSubmit={submit(() => enable.mutate())}>
          <ol className="list-decimal space-y-1 pl-5 text-sm">
            <li>Open an authenticator app (Google Authenticator, Microsoft Authenticator, Authy).</li>
            <li>Scan this code, or type the key in by hand.</li>
            <li>Enter the six-digit code the app shows.</li>
          </ol>
          <div className="flex flex-wrap items-center gap-4">
            <img src={setup.qr} alt="QR code for your authenticator app" className="size-44 rounded-lg border border-border bg-white p-1" />
            <div className="min-w-0 space-y-1">
              <p className="text-xs font-medium uppercase tracking-wide text-muted">Key</p>
              <p className="break-all font-mono text-sm">{setup.secret.match(/.{1,4}/g)?.join(' ')}</p>
            </div>
          </div>
          {enable.error && <Alert>{message(enable.error)}</Alert>}
          <div className="flex flex-wrap items-end gap-2">
            <Field label="Six-digit code" htmlFor="tfa-enable">
              <Input id="tfa-enable" autoComplete="one-time-code" inputMode="numeric" maxLength={6} className="w-40" value={code} onChange={(e) => setCode(e.target.value)} />
            </Field>
            <Button type="submit" loading={enable.isPending} disabled={code.trim().length !== 6}>
              Turn on
            </Button>
            <Button type="button" variant="ghost" onClick={() => setSetup(null)}>
              Cancel
            </Button>
          </div>
        </form>
      ) : (
        <div className="space-y-3">
          <p className="text-sm text-muted">Add a second step to signing in: a code from an app on your phone. Even someone who learns your password cannot get in without it. Recommended for admin accounts.</p>
          <Button loading={begin.isPending} onClick={() => begin.mutate()}>
            <ShieldCheck className="size-4" /> Set up two-factor sign-in
          </Button>
        </div>
      )}
    </Card>
  )
}

/** Confirming a phone number with a texted code, which SMS and WhatsApp reminders and phone sign-in need. */
export function PhoneCard() {
  const { user, setUser } = useAuth()
  const [phone, setPhone] = useState(user?.phone ?? '')
  const [code, setCode] = useState('')
  const [awaitingCode, setAwaitingCode] = useState(false)

  const { data: providers } = useQuery({ queryKey: ['auth-providers'], queryFn: () => api<AuthProviders>('/api/auth/providers'), staleTime: Infinity })

  const send = useMutation({
    mutationFn: () => api<{ message: string }>('/api/account/phone', { method: 'POST', body: { phone: phone.trim() } }),
    onSuccess: (result) => {
      setAwaitingCode(true)
      toast.success(result.message)
      if (user) setUser({ ...user, phone: phone.trim(), phoneVerified: false })
    },
  })
  const verify = useMutation({
    mutationFn: () => api<User>('/api/account/phone/verify', { method: 'POST', body: { code: code.trim() } }),
    onSuccess: (updated) => {
      setUser(updated)
      setAwaitingCode(false)
      setCode('')
      toast.success('Phone number confirmed')
    },
  })

  const unchanged = phone.trim() === (user?.phone ?? '')
  const error = send.error ?? verify.error

  return (
    <Card>
      <CardTitle
        action={user?.phone ? <Badge tone={user.phoneVerified ? 'success' : 'warning'}>{user.phoneVerified ? 'Confirmed' : 'Not confirmed'}</Badge> : undefined}
      >
        Phone number
      </CardTitle>
      {providers && !providers.phone ? (
        <p className="text-sm text-muted">Text messages are not set up on this server, so a phone number cannot be confirmed yet. Reminders by SMS and WhatsApp and sign-in by phone code become available once the owner adds a messaging account.</p>
      ) : (
        <div className="space-y-3">
          <p className="text-sm text-muted">A confirmed number can receive SMS and WhatsApp reminders and be used to sign in with a texted code.</p>
          {error && <Alert>{message(error)}</Alert>}
          <form
            className="flex flex-wrap items-end gap-2"
            onSubmit={(event) => {
              event.preventDefault()
              send.mutate()
            }}
          >
            <Field label="Number, in international format" htmlFor="account-phone">
              <Input id="account-phone" type="tel" autoComplete="tel" className="w-56" placeholder="+919876543210" value={phone} onChange={(e) => setPhone(e.target.value)} />
            </Field>
            <Button type="submit" variant="secondary" loading={send.isPending} disabled={phone.trim().length < 9 || (unchanged && !!user?.phoneVerified)}>
              {awaitingCode ? 'Send again' : 'Send code'}
            </Button>
          </form>
          {awaitingCode && (
            <form
              className="flex flex-wrap items-end gap-2"
              onSubmit={(event) => {
                event.preventDefault()
                verify.mutate()
              }}
            >
              <Field label="Code from the text message" htmlFor="account-phone-code">
                <Input id="account-phone-code" autoFocus autoComplete="one-time-code" inputMode="numeric" maxLength={6} className="w-40" value={code} onChange={(e) => setCode(e.target.value)} />
              </Field>
              <Button type="submit" loading={verify.isPending} disabled={code.trim().length !== 6}>
                Confirm
              </Button>
            </form>
          )}
        </div>
      )}
    </Card>
  )
}

/** Download everything you have stored, or delete the account for good. */
export function DataCard() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [confirming, setConfirming] = useState(false)
  const [password, setPassword] = useState('')

  const exportData = useMutation({
    mutationFn: () => api<unknown>('/api/account/export'),
    onSuccess: (data) => {
      const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }))
      const link = document.createElement('a')
      link.href = url
      link.download = 'study-session-tracker-export.json'
      link.click()
      URL.revokeObjectURL(url)
    },
    onError: (error) => toast.error(message(error)),
  })

  const remove = useMutation({
    mutationFn: () => api<void>('/api/account/delete', { method: 'POST', body: { currentPassword: password || null } }),
    onSuccess: () => {
      clearSession()
      queryClient.clear()
      navigate('/login', { replace: true })
    },
  })

  const isOwner = user?.role === 'SUPER_ADMIN'

  return (
    <Card>
      <CardTitle>Your data</CardTitle>
      <div className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p className="text-sm text-muted">Download your profile, subjects, sessions, tasks and tutor chats as one JSON file.</p>
          <Button variant="secondary" loading={exportData.isPending} onClick={() => exportData.mutate()}>
            <Download className="size-4" /> Download my data
          </Button>
        </div>

        <div className="border-t border-border pt-4">
          {isOwner ? (
            <p className="text-sm text-muted">The super admin account cannot be deleted, so the app always has an owner.</p>
          ) : !confirming ? (
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-sm text-muted">Delete your account and everything in it. This cannot be undone.</p>
              <Button variant="danger" onClick={() => setConfirming(true)}>
                <Trash2 className="size-4" /> Delete my account
              </Button>
            </div>
          ) : (
            <form
              className="space-y-3"
              onSubmit={(event) => {
                event.preventDefault()
                remove.mutate()
              }}
            >
              <Alert>This permanently deletes your account, subjects, study sessions, tasks, tutor chats and code submissions. There is no way to get them back.</Alert>
              {remove.error && <Alert>{message(remove.error)}</Alert>}
              <div className="flex flex-wrap items-end gap-2">
                {user?.hasPassword && (
                  <Field label="Your password, to confirm" htmlFor="delete-password">
                    <PasswordInput id="delete-password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />
                  </Field>
                )}
                <Button type="submit" variant="danger" loading={remove.isPending} disabled={!!user?.hasPassword && !password}>
                  Delete everything
                </Button>
                <Button type="button" variant="ghost" onClick={() => setConfirming(false)}>
                  Cancel
                </Button>
              </div>
            </form>
          )}
        </div>
      </div>
    </Card>
  )
}
