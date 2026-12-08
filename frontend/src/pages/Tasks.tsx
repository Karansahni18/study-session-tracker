import { useState, type DragEvent, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, Check, Flame, GripVertical, ListChecks, Pencil, Plus, Repeat, Trash2 } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Alert, Badge, Button, Card, EmptyState, Field, Input, Modal, Select, Spinner, Textarea, Toggle, toast } from '../components/ui'
import { api } from '../lib/api'
import { cx, dateLabel, timeLabel } from '../lib/format'
import type { Subject, Task, TaskInput } from '../lib/types'

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const EMPTY: TaskInput = { title: '', notes: null, subjectId: null, autoReset: true, repeatDays: [1, 2, 3, 4, 5, 6, 7], dueDate: null, dueTime: null, reminderEnabled: false }

function repeatLabel(task: Task): string {
  if (!task.autoReset) return task.dueDate ? `Due ${dateLabel(task.dueDate)}` : 'One-off'
  if (task.repeatDays.length === 7) return 'Every day'
  if (task.repeatDays.join() === '1,2,3,4,5') return 'Weekdays'
  return task.repeatDays.map((day) => DAYS[day - 1]).join(', ')
}

function TaskForm({ initial, subjects, onSubmit, busy, error }: { initial: TaskInput; subjects: Subject[]; onSubmit: (input: TaskInput) => void; busy: boolean; error?: string }) {
  const [form, setForm] = useState<TaskInput>(initial)
  const set = <K extends keyof TaskInput>(key: K, value: TaskInput[K]) => setForm((current) => ({ ...current, [key]: value }))

  function submit(event: FormEvent) {
    event.preventDefault()
    onSubmit({ ...form, title: form.title.trim(), reminderEnabled: form.reminderEnabled && !!form.dueTime })
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      {error && <Alert>{error}</Alert>}
      <Field label="What needs doing?" htmlFor="task-title">
        <Input id="task-title" autoFocus required maxLength={120} value={form.title} onChange={(e) => set('title', e.target.value)} placeholder="Solve two graph problems" />
      </Field>

      <div className="flex items-start justify-between gap-4 rounded-xl border border-border p-3">
        <div>
          <p className="text-sm font-medium">Reset automatically</p>
          <p className="text-sm text-muted">{form.autoReset ? 'A habit: unticks itself at midnight on the days you choose.' : 'A one-off task: stays done once you tick it.'}</p>
        </div>
        <Toggle label="Reset automatically" checked={form.autoReset} onChange={(value) => set('autoReset', value)} />
      </div>

      {form.autoReset ? (
        <Field label="Repeat on">
          <div className="flex flex-wrap gap-1.5">
            {DAYS.map((day, index) => {
              const number = index + 1
              const on = form.repeatDays.includes(number)
              return (
                <button
                  key={day}
                  type="button"
                  aria-pressed={on}
                  onClick={() => set('repeatDays', on ? form.repeatDays.filter((d) => d !== number) : [...form.repeatDays, number].sort())}
                  className={cx('h-9 w-11 rounded-lg border text-sm font-medium transition-colors', on ? 'border-primary bg-primary-soft text-primary' : 'border-border text-muted hover:bg-surface-2')}
                >
                  {day}
                </button>
              )
            })}
          </div>
        </Field>
      ) : (
        <Field label="Due date" htmlFor="task-date" hint="Optional.">
          <Input id="task-date" type="date" value={form.dueDate ?? ''} onChange={(e) => set('dueDate', e.target.value || null)} />
        </Field>
      )}

      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Finish by" htmlFor="task-time" hint="Needed for reminders.">
          <Input id="task-time" type="time" value={form.dueTime?.slice(0, 5) ?? ''} onChange={(e) => set('dueTime', e.target.value || null)} />
        </Field>
        <Field label="Subject" htmlFor="task-subject">
          <Select id="task-subject" value={form.subjectId ?? ''} onChange={(e) => set('subjectId', e.target.value ? Number(e.target.value) : null)}>
            <option value="">None</option>
            {subjects.map((subject) => (
              <option key={subject.id} value={subject.id}>
                {subject.name}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <div className="flex items-start justify-between gap-4 rounded-xl border border-border p-3">
        <div>
          <p className="text-sm font-medium">Remind me if I miss it</p>
          <p className="text-sm text-muted">{form.dueTime ? 'Sent once after the time above, on the channels chosen in Settings.' : 'Set a "finish by" time first.'}</p>
        </div>
        <Toggle label="Remind me if I miss it" checked={form.reminderEnabled && !!form.dueTime} disabled={!form.dueTime} onChange={(value) => set('reminderEnabled', value)} />
      </div>

      <Field label="Notes" htmlFor="task-notes">
        <Textarea id="task-notes" maxLength={500} value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value || null)} />
      </Field>

      <div className="flex justify-end">
        <Button type="submit" loading={busy} disabled={!form.title.trim() || (form.autoReset && form.repeatDays.length === 0)}>
          Save task
        </Button>
      </div>
    </form>
  )
}

export function Tasks() {
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState<Task | 'new' | null>(null)
  const [dragId, setDragId] = useState<number | null>(null)

  const { data: tasks, isLoading } = useQuery({ queryKey: ['tasks'], queryFn: () => api<Task[]>('/api/tasks') })
  const { data: subjects = [] } = useQuery({ queryKey: ['subjects'], queryFn: () => api<Subject[]>('/api/subjects') })

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['tasks'] })

  const save = useMutation({
    mutationFn: (input: TaskInput) =>
      editing && editing !== 'new' ? api<Task>(`/api/tasks/${editing.id}`, { method: 'PUT', body: input }) : api<Task>('/api/tasks', { method: 'POST', body: input }),
    onSuccess: () => {
      setEditing(null)
      toast.success('Task saved')
      return refresh()
    },
  })

  const toggle = useMutation({
    mutationFn: (task: Task) => api<Task>(`/api/tasks/${task.id}/done`, { method: task.done ? 'DELETE' : 'POST' }),
    // Flip the tick at once; the server's answer replaces it a moment later.
    onMutate: async (task) => {
      await queryClient.cancelQueries({ queryKey: ['tasks'] })
      queryClient.setQueryData<Task[]>(['tasks'], (current) => current?.map((t) => (t.id === task.id ? { ...t, done: !t.done, overdue: false } : t)))
    },
    onError: (error: Error) => toast.error(error.message),
    onSettled: refresh,
  })

  const remove = useMutation({
    mutationFn: (task: Task) => api<void>(`/api/tasks/${task.id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast.success('Task deleted')
      return refresh()
    },
    onError: (error: Error) => toast.error(error.message),
  })

  const reorder = useMutation({
    mutationFn: (ids: number[]) => api<void>('/api/tasks/order', { method: 'PUT', body: { ids } }),
    onError: (error: Error) => toast.error(error.message),
    onSettled: refresh,
  })

  function drop(event: DragEvent, targetId: number) {
    event.preventDefault()
    if (dragId === null || dragId === targetId || !tasks) return
    const ordered = tasks.filter((task) => task.id !== dragId)
    ordered.splice(ordered.findIndex((task) => task.id === targetId), 0, tasks.find((task) => task.id === dragId)!)
    queryClient.setQueryData(['tasks'], ordered)
    reorder.mutate(ordered.map((task) => task.id))
    setDragId(null)
  }

  const initial: TaskInput =
    editing && editing !== 'new'
      ? { title: editing.title, notes: editing.notes, subjectId: editing.subjectId, autoReset: editing.autoReset, repeatDays: editing.autoReset ? editing.repeatDays : EMPTY.repeatDays, dueDate: editing.dueDate, dueTime: editing.dueTime, reminderEnabled: editing.reminderEnabled }
      : EMPTY

  const open = (tasks ?? []).filter((task) => !task.done && (task.scheduledToday || !task.autoReset)).length

  return (
    <>
      <PageHeader
        title="Tasks"
        subtitle={tasks?.length ? `${open} still open today. Drag to reorder.` : 'Habits that reset every day, and one-off tasks that stay done.'}
        action={
          <Button onClick={() => setEditing('new')}>
            <Plus className="size-4" /> New task
          </Button>
        }
      />

      <Card className="p-2">
        {isLoading ? (
          <Spinner />
        ) : !tasks?.length ? (
          <EmptyState icon={<ListChecks className="size-5" />} title="Your checklist is empty">
            Start with one small daily habit, like "Revise yesterday's notes for 15 minutes".
          </EmptyState>
        ) : (
          <ul>
            {tasks.map((task) => (
              <li
                key={task.id}
                draggable
                onDragStart={() => setDragId(task.id)}
                onDragEnd={() => setDragId(null)}
                onDragOver={(event) => event.preventDefault()}
                onDrop={(event) => drop(event, task.id)}
                className={cx('group flex items-center gap-2 rounded-xl px-2 py-2.5 transition-colors hover:bg-surface-2', dragId === task.id && 'opacity-40', !task.scheduledToday && 'opacity-60')}
              >
                <GripVertical className="size-4 shrink-0 cursor-grab text-muted/50" aria-hidden />
                <button
                  type="button"
                  onClick={() => toggle.mutate(task)}
                  aria-pressed={task.done}
                  aria-label={task.done ? `Mark "${task.title}" as not done` : `Mark "${task.title}" as done`}
                  className={cx('flex size-6 shrink-0 items-center justify-center rounded-lg border-2 transition-colors', task.done ? 'animate-pop border-success bg-success text-white dark:text-[#0d1017]' : 'border-border hover:border-primary')}
                >
                  {task.done && <Check className="size-4" />}
                </button>

                <div className="min-w-0 flex-1">
                  <p className={cx('truncate text-sm font-medium', task.done && 'text-muted line-through')}>{task.title}</p>
                  <div className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted">
                    <span className="inline-flex items-center gap-1">
                      {task.autoReset && <Repeat className="size-3" />} {repeatLabel(task)}
                    </span>
                    {task.dueTime && (
                      <span className="inline-flex items-center gap-1">
                        {task.reminderEnabled && <Bell className="size-3" />} by {timeLabel(task.dueTime)}
                      </span>
                    )}
                    {task.subjectName && <span>{task.subjectName}</span>}
                    {!task.scheduledToday && <span>Not today</span>}
                  </div>
                </div>

                {task.overdue && <Badge tone="warning">Overdue</Badge>}
                {task.streak > 1 && (
                  <Badge tone="primary">
                    <Flame className="size-3" /> {task.streak} days
                  </Badge>
                )}
                <div className="flex opacity-0 transition-opacity focus-within:opacity-100 group-hover:opacity-100">
                  <button type="button" onClick={() => setEditing(task)} aria-label={`Edit "${task.title}"`} className="rounded-md p-1.5 text-muted hover:bg-surface hover:text-text">
                    <Pencil className="size-4" />
                  </button>
                  <button type="button" onClick={() => window.confirm(`Delete "${task.title}" and its history?`) && remove.mutate(task)} aria-label={`Delete "${task.title}"`} className="rounded-md p-1.5 text-muted hover:bg-surface hover:text-danger">
                    <Trash2 className="size-4" />
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Modal open={editing !== null} title={editing === 'new' ? 'New task' : 'Edit task'} onClose={() => setEditing(null)}>
        <TaskForm key={editing === 'new' || editing === null ? 'new' : editing.id} initial={initial} subjects={subjects} busy={save.isPending} error={save.error?.message} onSubmit={(input) => save.mutate(input)} />
      </Modal>
    </>
  )
}
