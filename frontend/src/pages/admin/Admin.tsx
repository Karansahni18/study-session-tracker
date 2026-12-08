import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, ChevronLeft, ChevronRight, LogOut, RotateCcw, Search, ShieldCheck, ShieldOff, Trash2 } from 'lucide-react'
import { PageHeader } from '../../components/AppShell'
import { Badge, Button, Card, Input, Spinner, toast } from '../../components/ui'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { cx, dateLabel, dateTimeLabel } from '../../lib/format'
import type { AdminStats, AdminUser, AuditEntry, Paged, Role } from '../../lib/types'
import { AnnouncementsTab, ProblemsTab } from './AdminExtras'

const ROLE_TONE: Record<Role, 'neutral' | 'primary' | 'success'> = { USER: 'neutral', ADMIN: 'primary', SUPER_ADMIN: 'success' }

function Pager({ page, totalPages, onChange }: { page: number; totalPages: number; onChange: (page: number) => void }) {
  if (totalPages <= 1) return null
  return (
    <div className="flex items-center justify-between border-t border-border px-5 py-3 text-sm text-muted">
      <span>
        Page {page + 1} of {totalPages}
      </span>
      <div className="flex gap-2">
        <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => onChange(page - 1)}>
          <ChevronLeft className="size-4" /> Previous
        </Button>
        <Button variant="secondary" size="sm" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
          Next <ChevronRight className="size-4" />
        </Button>
      </div>
    </div>
  )
}

function IconAction({ label, onClick, danger, children }: { label: string; onClick: () => void; danger?: boolean; children: React.ReactNode }) {
  return (
    <button type="button" title={label} aria-label={label} onClick={onClick} className={cx('rounded-md p-1.5 text-muted hover:bg-surface-2', danger ? 'hover:text-danger' : 'hover:text-text')}>
      {children}
    </button>
  )
}

function UsersTab() {
  const { user: me } = useAuth()
  const queryClient = useQueryClient()
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const isSuperAdmin = me?.role === 'SUPER_ADMIN'

  const { data, isLoading } = useQuery({
    queryKey: ['admin-users', query, page],
    queryFn: () => api<Paged<AdminUser>>('/api/admin/users', { query: { q: query, page, size: 20 } }),
    placeholderData: keepPreviousData,
  })

  const act = useMutation({
    mutationFn: (action: { path: string; method: 'PATCH' | 'POST' | 'DELETE'; body?: unknown; done: string }) => api<unknown>(action.path, { method: action.method, body: action.body }),
    onSuccess: (_result, action) => {
      toast.success(action.done)
      queryClient.invalidateQueries({ queryKey: ['admin-stats'] })
      queryClient.invalidateQueries({ queryKey: ['admin-audit'] })
      return queryClient.invalidateQueries({ queryKey: ['admin-users'] })
    },
    onError: (error: Error) => toast.error(error.message),
  })

  return (
    <Card className="p-0">
      <form
        className="flex gap-2 border-b border-border p-4"
        onSubmit={(event) => {
          event.preventDefault()
          setPage(0)
          setQuery(search.trim())
        }}
      >
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-3 size-4 text-muted" />
          <Input aria-label="Search users" placeholder="Search by name, username or email" className="pl-9" value={search} onChange={(e) => setSearch(e.target.value)} />
        </div>
        <Button type="submit" variant="secondary">
          Search
        </Button>
      </form>

      {isLoading || !data ? (
        <Spinner />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[44rem] text-sm">
            <thead>
              <tr className="border-b border-border text-left text-xs uppercase tracking-wide text-muted">
                <th className="px-5 py-2.5 font-medium">User</th>
                <th className="px-3 py-2.5 font-medium">Role</th>
                <th className="px-3 py-2.5 font-medium">Status</th>
                <th className="px-3 py-2.5 font-medium">Joined</th>
                <th className="px-3 py-2.5 font-medium">Last sign-in</th>
                <th className="px-5 py-2.5 text-right font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {data.content.map((user) => (
                <tr key={user.id}>
                  <td className="px-5 py-3">
                    <p className="font-medium">
                      {user.displayName || user.username} {user.id === me?.id && <span className="font-normal text-muted">(you)</span>}
                    </p>
                    <p className="text-xs text-muted">
                      @{user.username}
                      {user.email ? ` · ${user.email}` : ''}
                    </p>
                  </td>
                  <td className="px-3 py-3">
                    <Badge tone={ROLE_TONE[user.role]}>{user.role.replace('_', ' ')}</Badge>
                  </td>
                  <td className="px-3 py-3">
                    <Badge tone={user.status === 'ACTIVE' ? 'success' : 'danger'}>{user.status === 'ACTIVE' ? 'Active' : 'Suspended'}</Badge>
                  </td>
                  <td className="px-3 py-3 text-muted">{dateLabel(user.createdAt)}</td>
                  <td className="px-3 py-3 text-muted">{dateTimeLabel(user.lastLoginAt)}</td>
                  <td className="px-5 py-3">
                    {user.manageable ? (
                      <div className="flex justify-end">
                        {user.status === 'ACTIVE' ? (
                          <IconAction label="Suspend account" danger onClick={() => window.confirm(`Suspend ${user.username}? They are signed out immediately.`) && act.mutate({ path: `/api/admin/users/${user.id}/status`, method: 'PATCH', body: { status: 'SUSPENDED' }, done: `${user.username} suspended` })}>
                            <Ban className="size-4" />
                          </IconAction>
                        ) : (
                          <IconAction label="Reactivate account" onClick={() => act.mutate({ path: `/api/admin/users/${user.id}/status`, method: 'PATCH', body: { status: 'ACTIVE' }, done: `${user.username} reactivated` })}>
                            <RotateCcw className="size-4" />
                          </IconAction>
                        )}
                        <IconAction label="Sign out on all devices" onClick={() => act.mutate({ path: `/api/admin/users/${user.id}/logout`, method: 'POST', done: `${user.username} signed out everywhere` })}>
                          <LogOut className="size-4" />
                        </IconAction>
                        {isSuperAdmin &&
                          (user.role === 'USER' ? (
                            <IconAction label="Make admin" onClick={() => window.confirm(`Make ${user.username} an admin?`) && act.mutate({ path: `/api/admin/users/${user.id}/role`, method: 'PATCH', body: { role: 'ADMIN' }, done: `${user.username} is now an admin` })}>
                              <ShieldCheck className="size-4" />
                            </IconAction>
                          ) : (
                            <IconAction label="Remove admin role" onClick={() => window.confirm(`Remove the admin role from ${user.username}?`) && act.mutate({ path: `/api/admin/users/${user.id}/role`, method: 'PATCH', body: { role: 'USER' }, done: `${user.username} is a normal user again` })}>
                              <ShieldOff className="size-4" />
                            </IconAction>
                          ))}
                        {isSuperAdmin && (
                          <IconAction label="Delete account" danger onClick={() => window.confirm(`Permanently delete ${user.username} and all of their subjects, sessions and tasks? This cannot be undone.`) && act.mutate({ path: `/api/admin/users/${user.id}`, method: 'DELETE', done: `${user.username} deleted` })}>
                            <Trash2 className="size-4" />
                          </IconAction>
                        )}
                      </div>
                    ) : (
                      <p className="text-right text-xs text-muted">{user.id === me?.id ? 'Your account' : 'Not manageable'}</p>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {data.content.length === 0 && <p className="py-10 text-center text-sm text-muted">No users match that search.</p>}
        </div>
      )}
      {data && <Pager page={data.page} totalPages={data.totalPages} onChange={setPage} />}
    </Card>
  )
}

function AuditTab() {
  const [page, setPage] = useState(0)
  const { data, isLoading } = useQuery({
    queryKey: ['admin-audit', page],
    queryFn: () => api<Paged<AuditEntry>>('/api/admin/audit', { query: { page, size: 50 } }),
    placeholderData: keepPreviousData,
  })

  return (
    <Card className="p-0">
      {isLoading || !data ? (
        <Spinner />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[40rem] text-sm">
            <thead>
              <tr className="border-b border-border text-left text-xs uppercase tracking-wide text-muted">
                <th className="px-5 py-2.5 font-medium">When</th>
                <th className="px-3 py-2.5 font-medium">Event</th>
                <th className="px-3 py-2.5 font-medium">By</th>
                <th className="px-3 py-2.5 font-medium">Detail</th>
                <th className="px-5 py-2.5 font-medium">Address</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {data.content.map((entry) => (
                <tr key={entry.id}>
                  <td className="whitespace-nowrap px-5 py-2.5 text-muted">{dateTimeLabel(entry.createdAt)}</td>
                  <td className="px-3 py-2.5">
                    <Badge tone={/FAILED|LOCKED|REUSE|SUSPENDED|DELETED/.test(entry.action) ? 'warning' : 'neutral'}>{entry.action.replaceAll('_', ' ').toLowerCase()}</Badge>
                  </td>
                  <td className="px-3 py-2.5">{entry.actorName ?? 'System'}</td>
                  <td className="px-3 py-2.5 text-muted">
                    {entry.detail}
                    {entry.targetUserId && entry.targetUserId !== entry.actorUserId ? ` (user #${entry.targetUserId})` : ''}
                  </td>
                  <td className="px-5 py-2.5 text-muted">{entry.ipAddress}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {data && <Pager page={data.page} totalPages={data.totalPages} onChange={setPage} />}
    </Card>
  )
}

export function Admin() {
  const [tab, setTab] = useState<'users' | 'audit' | 'announcements' | 'problems'>('users')
  const { data: stats } = useQuery({ queryKey: ['admin-stats'], queryFn: () => api<AdminStats>('/api/admin/stats') })

  const tiles = stats
    ? [
        ['Users', stats.totalUsers],
        ['New this week', stats.signUpsLast7Days],
        ['Admins', stats.admins],
        ['Suspended', stats.suspendedUsers],
        ['Subjects', stats.totalSubjects],
        ['Sessions logged', stats.totalStudySessions],
      ]
    : []

  return (
    <>
      <PageHeader title="Admin" subtitle="Accounts and security events. Users' study content is never shown here." />

      <div className="mb-5 grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
        {tiles.map(([label, value]) => (
          <Card key={label} className="p-4">
            <p className="text-sm text-muted">{label}</p>
            <p className="mt-1 text-2xl font-semibold tabular-nums">{value}</p>
          </Card>
        ))}
      </div>

      <div className="mb-4 inline-flex rounded-xl border border-border bg-surface p-1" role="tablist">
        {(['users', 'announcements', 'problems', 'audit'] as const).map((id) => (
          <button
            key={id}
            type="button"
            role="tab"
            aria-selected={tab === id}
            onClick={() => setTab(id)}
            className={cx('rounded-lg px-4 py-1.5 text-sm font-medium transition-colors', tab === id ? 'bg-primary-soft text-primary' : 'text-muted hover:text-text')}
          >
            {{ users: 'Users', announcements: 'Announcements', problems: 'Code Lab problems', audit: 'Audit log' }[id]}
          </button>
        ))}
      </div>

      {tab === 'users' ? <UsersTab /> : tab === 'announcements' ? <AnnouncementsTab /> : tab === 'problems' ? <ProblemsTab /> : <AuditTab />}
    </>
  )
}
