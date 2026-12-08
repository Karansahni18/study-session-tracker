import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChevronLeft, ChevronRight, Clock, Pencil, Plus, Trash2 } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Alert, Badge, Button, Card, EmptyState, Field, Input, Modal, Select, Spinner, Textarea, toast } from '../components/ui'
import { api } from '../lib/api'
import { dateLabel, minutesLabel, todayIso } from '../lib/format'
import type { Paged, StudySession, Subject } from '../lib/types'

interface SessionInput {
  topic: string
  durationMinutes: number
  sessionDate: string
  notes: string | null
  subjectId: number
}

function SessionForm({ initial, subjects, busy, error, onSubmit }: { initial: SessionInput; subjects: Subject[]; busy: boolean; error?: string; onSubmit: (input: SessionInput) => void }) {
  const [form, setForm] = useState(initial)
  const set = <K extends keyof SessionInput>(key: K, value: SessionInput[K]) => setForm((current) => ({ ...current, [key]: value }))

  function submit(event: FormEvent) {
    event.preventDefault()
    onSubmit({ ...form, topic: form.topic.trim() })
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      {error && <Alert>{error}</Alert>}
      <Field label="Subject" htmlFor="session-subject">
        <Select id="session-subject" required value={form.subjectId || ''} onChange={(e) => set('subjectId', Number(e.target.value))}>
          <option value="" disabled>
            Choose a subject
          </option>
          {subjects.map((subject) => (
            <option key={subject.id} value={subject.id}>
              {subject.name}
            </option>
          ))}
        </Select>
      </Field>
      <Field label="Topic" htmlFor="session-topic">
        <Input id="session-topic" required maxLength={100} value={form.topic} onChange={(e) => set('topic', e.target.value)} placeholder="Binary search trees" />
      </Field>
      <div className="grid grid-cols-2 gap-4">
        <Field label="Minutes" htmlFor="session-minutes">
          <Input id="session-minutes" type="number" min={1} max={1440} required value={form.durationMinutes || ''} onChange={(e) => set('durationMinutes', Number(e.target.value))} />
        </Field>
        <Field label="Date" htmlFor="session-date">
          <Input id="session-date" type="date" required max={todayIso()} value={form.sessionDate} onChange={(e) => set('sessionDate', e.target.value)} />
        </Field>
      </div>
      <Field label="Notes" htmlFor="session-notes" hint="Optional. What clicked, what to revisit.">
        <Textarea id="session-notes" maxLength={1000} value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value || null)} />
      </Field>
      <div className="flex justify-end">
        <Button type="submit" loading={busy} disabled={!form.subjectId || !form.topic.trim() || form.durationMinutes < 1}>
          Save session
        </Button>
      </div>
    </form>
  )
}

export function Sessions() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<StudySession | 'new' | null>(null)

  const { data: subjects = [] } = useQuery({ queryKey: ['subjects'], queryFn: () => api<Subject[]>('/api/subjects') })
  const { data, isLoading } = useQuery({
    queryKey: ['sessions', page],
    queryFn: () => api<Paged<StudySession>>('/api/sessions', { query: { page, size: 10 } }),
    placeholderData: keepPreviousData,
  })

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['stats'] })
    return queryClient.invalidateQueries({ queryKey: ['sessions'] })
  }

  const save = useMutation({
    mutationFn: (input: SessionInput) =>
      editing && editing !== 'new' ? api(`/api/sessions/${editing.id}`, { method: 'PUT', body: input }) : api('/api/sessions', { method: 'POST', body: input }),
    onSuccess: () => {
      setEditing(null)
      toast.success('Session saved')
      return refresh()
    },
  })
  const remove = useMutation({
    mutationFn: (id: number) => api<void>(`/api/sessions/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast.success('Session deleted')
      return refresh()
    },
    onError: (error: Error) => toast.error(error.message),
  })

  const initial: SessionInput =
    editing && editing !== 'new'
      ? { topic: editing.topic, durationMinutes: editing.durationMinutes, sessionDate: editing.sessionDate, notes: editing.notes, subjectId: editing.subjectId }
      : { topic: '', durationMinutes: 30, sessionDate: todayIso(), notes: null, subjectId: subjects[0]?.id ?? 0 }

  return (
    <>
      <PageHeader
        title="Study sessions"
        subtitle={data ? `${data.totalElements} logged, newest first.` : undefined}
        action={
          <Button onClick={() => setEditing('new')} disabled={!subjects.length}>
            <Plus className="size-4" /> Log session
          </Button>
        }
      />

      <Card className="p-0">
        {isLoading ? (
          <Spinner />
        ) : !subjects.length ? (
          <EmptyState icon={<Clock className="size-5" />} title="Add a subject first">
            Sessions belong to a subject. Create one on the <Link to="/subjects" className="text-primary hover:underline">Subjects</Link> page.
          </EmptyState>
        ) : !data?.content.length ? (
          <EmptyState icon={<Clock className="size-5" />} title="No sessions yet">
            Log your first one with the button above.
          </EmptyState>
        ) : (
          <>
            <ul className="divide-y divide-border">
              {data.content.map((session) => (
                <li key={session.id} className="group flex items-center gap-4 px-5 py-3.5">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium">{session.topic}</p>
                    <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted">
                      <Badge tone="primary">{session.subjectName}</Badge>
                      <span>{dateLabel(session.sessionDate)}</span>
                      {session.notes && <span className="hidden max-w-md truncate sm:inline">{session.notes}</span>}
                    </div>
                  </div>
                  <span className="shrink-0 text-sm font-semibold tabular-nums">{minutesLabel(session.durationMinutes)}</span>
                  <div className="flex shrink-0">
                    <button type="button" onClick={() => setEditing(session)} aria-label={`Edit ${session.topic}`} className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-text">
                      <Pencil className="size-4" />
                    </button>
                    <button type="button" onClick={() => window.confirm(`Delete the session "${session.topic}"?`) && remove.mutate(session.id)} aria-label={`Delete ${session.topic}`} className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-danger">
                      <Trash2 className="size-4" />
                    </button>
                  </div>
                </li>
              ))}
            </ul>
            {data.totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-border px-5 py-3 text-sm text-muted">
                <span>
                  Page {data.page + 1} of {data.totalPages}
                </span>
                <div className="flex gap-2">
                  <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage((current) => current - 1)}>
                    <ChevronLeft className="size-4" /> Newer
                  </Button>
                  <Button variant="secondary" size="sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage((current) => current + 1)}>
                    Older <ChevronRight className="size-4" />
                  </Button>
                </div>
              </div>
            )}
          </>
        )}
      </Card>

      <Modal open={editing !== null} title={editing === 'new' ? 'Log a study session' : 'Edit session'} onClose={() => setEditing(null)}>
        <SessionForm key={editing === 'new' || editing === null ? 'new' : editing.id} initial={initial} subjects={subjects} busy={save.isPending} error={save.error?.message} onSubmit={(input) => save.mutate(input)} />
      </Modal>
    </>
  )
}
