import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, BookOpenCheck, CheckCheck, Clock, Code2, LayoutDashboard, ListChecks, LogOut, Menu, Moon, Search, Settings, Shield, Sparkles, Sun, Tags, Timer, X } from 'lucide-react'
import { api } from '../lib/api'
import { isAdmin, useAuth } from '../lib/auth'
import { cx, timeAgo } from '../lib/format'
import type { NotificationList } from '../lib/types'
import { clock, useFocus } from '../lib/focus'
import { CommandPalette } from './CommandPalette'
import { MusicPlayer } from './MusicPlayer'
import { Button, toast } from './ui'

const NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/tasks', label: 'Tasks', icon: ListChecks },
  { to: '/focus', label: 'Focus timer', icon: Timer },
  { to: '/tutor', label: 'AI tutor', icon: Sparkles },
  { to: '/sessions', label: 'Sessions', icon: Clock },
  { to: '/subjects', label: 'Subjects', icon: Tags },
  { to: '/settings', label: 'Settings', icon: Settings },
]

function useTheme(): [boolean, () => void] {
  const [dark, setDark] = useState(() => document.documentElement.classList.contains('dark'))
  const toggle = () => {
    const next = !dark
    document.documentElement.classList.toggle('dark', next)
    localStorage.setItem('theme', next ? 'dark' : 'light')
    setDark(next)
  }
  return [dark, toggle]
}

/** Closes a popover when the user clicks elsewhere or presses Escape. */
function useDismiss(open: boolean, close: () => void) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!open) return
    const onPointer = (event: PointerEvent) => {
      if (ref.current && !ref.current.contains(event.target as Node)) close()
    }
    const onKey = (event: KeyboardEvent) => event.key === 'Escape' && close()
    document.addEventListener('pointerdown', onPointer)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('pointerdown', onPointer)
      document.removeEventListener('keydown', onKey)
    }
  }, [open, close])
  return ref
}

function NotificationBell() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const ref = useDismiss(open, () => setOpen(false))

  const { data } = useQuery({
    queryKey: ['notifications'],
    queryFn: () => api<NotificationList>('/api/notifications'),
    refetchInterval: 60_000,
  })

  const markAll = useMutation({
    mutationFn: () => api<void>('/api/notifications/read-all', { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  })
  const markOne = useMutation({
    mutationFn: (id: number) => api<void>(`/api/notifications/${id}/read`, { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  })

  const unread = data?.unreadCount ?? 0

  return (
    <div className="relative" ref={ref}>
      <button
        type="button"
        onClick={() => setOpen((current) => !current)}
        aria-label={unread ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-expanded={open}
        className="relative flex size-9 items-center justify-center rounded-lg text-muted hover:bg-surface-2 hover:text-text"
      >
        <Bell className="size-5" />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex min-w-4 animate-pop items-center justify-center rounded-full bg-danger px-1 text-[10px] font-semibold text-white">
            {unread > 9 ? '9+' : unread}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 z-30 mt-2 w-[min(88vw,22rem)] animate-slide-up rounded-2xl border border-border bg-surface shadow-xl">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <p className="font-semibold">Notifications</p>
            {unread > 0 && (
              <button type="button" onClick={() => markAll.mutate()} className="flex items-center gap-1 text-xs font-medium text-primary hover:underline">
                <CheckCheck className="size-3.5" /> Mark all read
              </button>
            )}
          </div>
          <ul className="max-h-80 overflow-y-auto">
            {!data?.items.length && <li className="px-4 py-8 text-center text-sm text-muted">Nothing yet. Reminders for missed tasks appear here.</li>}
            {data?.items.map((item) => (
              <li key={item.id}>
                <button
                  type="button"
                  onClick={() => {
                    if (!item.read) markOne.mutate(item.id)
                    setOpen(false)
                    if (item.link) navigate(item.link)
                  }}
                  className={cx('flex w-full gap-3 px-4 py-3 text-left hover:bg-surface-2', !item.read && 'bg-primary-soft/50')}
                >
                  <span className={cx('mt-1.5 size-2 shrink-0 rounded-full', item.read ? 'bg-transparent' : 'bg-primary')} />
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-medium">{item.title}</span>
                    {item.body && <span className="block text-sm text-muted">{item.body}</span>}
                    <span className="mt-0.5 block text-xs text-muted">{timeAgo(item.createdAt)}</span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}

/** While a focus block or break is in progress, the time left stays visible on every page. */
function FocusChip() {
  const focus = useFocus()
  if (focus.phase === 'idle') return null
  return (
    <NavLink
      to="/focus"
      aria-label={`${focus.phase === 'focus' ? 'Focus' : 'Break'} timer, ${clock(focus.remaining)} left`}
      className={cx('mr-1 flex h-8 items-center gap-1.5 rounded-full px-3 text-sm font-medium tabular-nums', focus.phase === 'focus' ? 'bg-primary-soft text-primary' : 'bg-success-soft text-success')}
    >
      <Timer className="size-4" />
      {clock(focus.remaining)}
      {!focus.running && <span className="font-normal">paused</span>}
    </NavLink>
  )
}

function EmailBanner() {
  const { user } = useAuth()
  const resend = useMutation({
    mutationFn: () => api<{ message: string }>('/api/account/resend-verification', { method: 'POST' }),
    onSuccess: (result) => toast.success(result.message),
    onError: (error: Error) => toast.error(error.message),
  })

  if (!user || user.emailVerified) return null

  return (
    <div className="flex flex-wrap items-center justify-between gap-2 bg-warning-soft px-4 py-2 text-sm text-warning lg:px-8">
      {user.email ? (
        <>
          <span>
            Please confirm <strong>{user.email}</strong> so reminders and password reset can reach you.
          </span>
          <Button size="sm" variant="secondary" loading={resend.isPending} onClick={() => resend.mutate()}>
            Resend link
          </Button>
        </>
      ) : (
        <>
          <span>Your account has no email address yet. Add one so you can recover your password and get reminders.</span>
          <NavLink to="/settings" className="font-medium underline">
            Add email
          </NavLink>
        </>
      )}
    </div>
  )
}

export function AppShell() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [dark, toggleTheme] = useTheme()
  const [menuOpen, setMenuOpen] = useState(false)

  const items = [
    ...NAV.slice(0, 4),
    ...(user?.userType === 'DEVELOPER' ? [{ to: '/code', label: 'Code Lab', icon: Code2 }] : []),
    ...NAV.slice(4),
    ...(isAdmin(user) ? [{ to: '/admin', label: 'Admin', icon: Shield }] : []),
  ]
  const name = user?.displayName || user?.username || ''

  const sidebar = (
    <nav className="flex h-full flex-col gap-1 p-3" aria-label="Main">
      <div className="mb-4 flex items-center gap-2 px-2 py-2 font-semibold">
        <span className="flex size-8 items-center justify-center rounded-lg bg-primary text-white dark:text-[#0d1017]">
          <BookOpenCheck className="size-4" />
        </span>
        Study Tracker
      </div>
      {items.map(({ to, label, icon: Icon, end }: { to: string; label: string; icon: typeof Bell; end?: boolean }) => (
        <NavLink
          key={to}
          to={to}
          end={end}
          onClick={() => setMenuOpen(false)}
          className={({ isActive }) =>
            cx(
              'flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
              isActive ? 'bg-primary-soft text-primary' : 'text-muted hover:bg-surface-2 hover:text-text',
            )
          }
        >
          <Icon className="size-4.5" />
          {label}
        </NavLink>
      ))}
      <div className="mt-auto rounded-xl border border-border p-3">
        <p className="truncate text-sm font-medium">{name}</p>
        <p className="truncate text-xs text-muted">{user?.role === 'USER' ? user.email ?? `@${user.username}` : user?.role.replace('_', ' ').toLowerCase()}</p>
        <button
          type="button"
          onClick={async () => {
            await logout()
            navigate('/login', { replace: true })
          }}
          className="mt-3 flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-sm text-muted hover:bg-surface-2 hover:text-text"
        >
          <LogOut className="size-4" /> Sign out
        </button>
      </div>
    </nav>
  )

  return (
    <div className="flex min-h-full">
      <aside className="sticky top-0 hidden h-screen w-60 shrink-0 border-r border-border bg-surface lg:block">{sidebar}</aside>

      {menuOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 animate-fade-in bg-black/50" onClick={() => setMenuOpen(false)} />
          <aside className="absolute inset-y-0 left-0 w-64 animate-slide-up border-r border-border bg-surface">{sidebar}</aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-14 items-center gap-2 border-b border-border bg-surface/90 px-4 backdrop-blur lg:px-8">
          <button type="button" onClick={() => setMenuOpen((current) => !current)} aria-label="Menu" className="flex size-9 items-center justify-center rounded-lg text-muted hover:bg-surface-2 lg:hidden">
            {menuOpen ? <X className="size-5" /> : <Menu className="size-5" />}
          </button>
          <button
            type="button"
            onClick={() => window.dispatchEvent(new KeyboardEvent('keydown', { key: 'k', ctrlKey: true }))}
            className="hidden h-9 items-center gap-2 rounded-lg border border-border px-3 text-sm text-muted hover:bg-surface-2 sm:flex"
          >
            <Search className="size-4" /> Go to…
            <kbd className="rounded border border-border px-1.5 text-[10px]">Ctrl K</kbd>
          </button>
          <div className="ml-auto flex items-center gap-1">
            <button type="button" onClick={toggleTheme} aria-label={dark ? 'Use light theme' : 'Use dark theme'} className="flex size-9 items-center justify-center rounded-lg text-muted hover:bg-surface-2 hover:text-text">
              {dark ? <Sun className="size-5" /> : <Moon className="size-5" />}
            </button>
            <FocusChip />
            <MusicPlayer />
            <NotificationBell />
          </div>
        </header>
        <CommandPalette />
        <EmailBanner />
        <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}

export function PageHeader({ title, subtitle, action }: { title: string; subtitle?: string; action?: React.ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl font-semibold">{title}</h1>
        {subtitle && <p className="mt-1 text-sm text-muted">{subtitle}</p>}
      </div>
      {action}
    </div>
  )
}
