import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Megaphone, Pencil, Plus, Trash2 } from 'lucide-react'
import { Alert, Badge, Button, Card, CardTitle, EmptyState, Field, Input, Select, Spinner, Textarea, Toggle, toast } from '../../components/ui'
import { api } from '../../lib/api'
import { dateTimeLabel } from '../../lib/format'
import type { AdminProblem, Announcement, ProblemInput } from '../../lib/types'

const onError = (error: Error) => toast.error(error.message)

/* ---------- Announcements ---------- */

export function AnnouncementsTab() {
  const queryClient = useQueryClient()
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [days, setDays] = useState('7')

  const { data: announcements } = useQuery({ queryKey: ['admin-announcements'], queryFn: () => api<Announcement[]>('/api/admin/announcements') })
  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['announcements'] })
    return queryClient.invalidateQueries({ queryKey: ['admin-announcements'] })
  }

  const publish = useMutation({
    mutationFn: () => api<Announcement>('/api/admin/announcements', { method: 'POST', body: { title: title.trim(), body: body.trim(), expiresInDays: days ? Number(days) : null } }),
    onSuccess: () => {
      setTitle('')
      setBody('')
      toast.success('Announcement published')
      return refresh()
    },
  })
  const remove = useMutation({
    mutationFn: (id: number) => api<void>(`/api/admin/announcements/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
    onError,
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    publish.mutate()
  }

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_1.2fr]">
      <Card>
        <CardTitle>New announcement</CardTitle>
        <form onSubmit={submit} className="space-y-4">
          {publish.error && <Alert>{publish.error.message}</Alert>}
          <Field label="Title" htmlFor="announcement-title">
            <Input id="announcement-title" maxLength={150} value={title} onChange={(e) => setTitle(e.target.value)} />
          </Field>
          <Field label="Message" htmlFor="announcement-body" hint="Shown on every user's dashboard.">
            <Textarea id="announcement-body" rows={4} maxLength={2000} value={body} onChange={(e) => setBody(e.target.value)} />
          </Field>
          <Field label="Keep it up for" htmlFor="announcement-days">
            <Select id="announcement-days" value={days} onChange={(e) => setDays(e.target.value)}>
              <option value="1">1 day</option>
              <option value="3">3 days</option>
              <option value="7">7 days</option>
              <option value="30">30 days</option>
              <option value="">Until I remove it</option>
            </Select>
          </Field>
          <Button type="submit" loading={publish.isPending} disabled={!title.trim() || !body.trim()}>
            <Megaphone className="size-4" /> Publish
          </Button>
        </form>
      </Card>

      <Card className="p-0">
        {!announcements ? (
          <Spinner />
        ) : announcements.length === 0 ? (
          <EmptyState icon={<Megaphone className="size-5" />} title="No announcements yet" />
        ) : (
          <ul className="divide-y divide-border">
            {announcements.map((item) => {
              const expired = !!item.expiresAt && new Date(item.expiresAt) < new Date()
              return (
                <li key={item.id} className="flex gap-3 px-5 py-4">
                  <div className="min-w-0 flex-1">
                    <p className="flex flex-wrap items-center gap-2 text-sm font-medium">
                      {item.title} {expired && <Badge>Expired</Badge>}
                    </p>
                    <p className="mt-1 whitespace-pre-wrap text-sm text-muted">{item.body}</p>
                    <p className="mt-1 text-xs text-muted">
                      {item.authorName} · {dateTimeLabel(item.createdAt)}
                      {item.expiresAt ? ` · until ${dateTimeLabel(item.expiresAt)}` : ' · no end date'}
                    </p>
                  </div>
                  <button type="button" aria-label={`Remove "${item.title}"`} onClick={() => window.confirm(`Remove the announcement "${item.title}"?`) && remove.mutate(item.id)} className="h-fit rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-danger">
                    <Trash2 className="size-4" />
                  </button>
                </li>
              )
            })}
          </ul>
        )}
      </Card>
    </div>
  )
}

/* ---------- Code Lab problems ---------- */

const NEW_PROBLEM: ProblemInput = {
  slug: '',
  title: '',
  difficulty: 'EASY',
  category: 'DSA',
  tags: [],
  statement: 'Describe the task.\n\n### Input\n...\n\n### Output\n...\n',
  published: false,
  tests: [{ input: '', output: '', sample: true }],
}

function ProblemEditor({ id, onClose }: { id: number | 'new'; onClose: () => void }) {
  const queryClient = useQueryClient()
  const { data: loaded, isLoading } = useQuery({ queryKey: ['admin-problem', id], queryFn: () => api<ProblemInput>(`/api/admin/problems/${id}`), enabled: id !== 'new', gcTime: 0 })

  if (id !== 'new' && (isLoading || !loaded)) return <Spinner />
  return <ProblemForm key={String(id)} id={id} initial={id === 'new' ? NEW_PROBLEM : loaded!} onSaved={() => { queryClient.invalidateQueries({ queryKey: ['admin-problems'] }); queryClient.invalidateQueries({ queryKey: ['code-problems'] }); onClose() }} onClose={onClose} />
}

function ProblemForm({ id, initial, onSaved, onClose }: { id: number | 'new'; initial: ProblemInput; onSaved: () => void; onClose: () => void }) {
  const [form, setForm] = useState<ProblemInput>(initial)
  const [tags, setTags] = useState(initial.tags.join(', '))
  const set = <K extends keyof ProblemInput>(key: K, value: ProblemInput[K]) => setForm((current) => ({ ...current, [key]: value }))
  const setTest = (index: number, change: Partial<ProblemInput['tests'][number]>) => set('tests', form.tests.map((test, i) => (i === index ? { ...test, ...change } : test)))

  const save = useMutation({
    mutationFn: () => {
      const body: ProblemInput = { ...form, slug: form.slug.trim(), title: form.title.trim(), tags: tags.split(',').map((tag) => tag.trim()).filter(Boolean) }
      return id === 'new' ? api('/api/admin/problems', { method: 'POST', body }) : api(`/api/admin/problems/${id}`, { method: 'PUT', body })
    },
    onSuccess: () => {
      toast.success('Problem saved')
      onSaved()
    },
  })

  const samples = form.tests.filter((test) => test.sample).length

  return (
    <form
      className="space-y-5"
      onSubmit={(event) => {
        event.preventDefault()
        save.mutate()
      }}
    >
      <button type="button" onClick={onClose} className="flex items-center gap-1.5 text-sm font-medium text-primary hover:underline">
        <ArrowLeft className="size-4" /> Back to all problems
      </button>

      {save.error && <Alert>{save.error.message}</Alert>}

      <Card>
        <CardTitle
          action={
            <label className="flex items-center gap-2 text-sm">
              {form.published ? 'Published' : 'Draft (admins only)'}
              <Toggle label="Published" checked={form.published} onChange={(value) => set('published', value)} />
            </label>
          }
        >
          {id === 'new' ? 'New problem' : 'Edit problem'}
        </CardTitle>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Title" htmlFor="problem-title">
            <Input id="problem-title" maxLength={150} value={form.title} onChange={(e) => set('title', e.target.value)} />
          </Field>
          <Field label="Slug" htmlFor="problem-slug" hint="Lower-case words joined by dashes. It becomes the address.">
            <Input id="problem-slug" maxLength={80} value={form.slug} onChange={(e) => set('slug', e.target.value)} placeholder="reverse-a-string" />
          </Field>
          <Field label="Difficulty" htmlFor="problem-difficulty">
            <Select id="problem-difficulty" value={form.difficulty} onChange={(e) => set('difficulty', e.target.value as ProblemInput['difficulty'])}>
              <option value="EASY">Easy</option>
              <option value="MEDIUM">Medium</option>
              <option value="HARD">Hard</option>
            </Select>
          </Field>
          <Field label="Category" htmlFor="problem-category" hint="Machine-learning problems run in Python with NumPy only.">
            <Select id="problem-category" value={form.category} onChange={(e) => set('category', e.target.value as ProblemInput['category'])}>
              <option value="DSA">Data structures and algorithms</option>
              <option value="ML">Machine learning</option>
            </Select>
          </Field>
          <div className="sm:col-span-2">
            <Field label="Tags" htmlFor="problem-tags" hint="Separated by commas.">
              <Input id="problem-tags" value={tags} onChange={(e) => setTags(e.target.value)} placeholder="arrays, hashing" />
            </Field>
          </div>
          <div className="sm:col-span-2">
            <Field label="Statement" htmlFor="problem-statement" hint="Markdown. Maths goes between $ signs. Say exactly what is read from input and what must be printed.">
              <Textarea id="problem-statement" rows={12} maxLength={20000} className="font-mono text-xs" value={form.statement} onChange={(e) => set('statement', e.target.value)} />
            </Field>
          </div>
        </div>
      </Card>

      <Card>
        <CardTitle
          action={
            <Button type="button" variant="secondary" size="sm" disabled={form.tests.length >= 30} onClick={() => set('tests', [...form.tests, { input: '', output: '', sample: false }])}>
              <Plus className="size-4" /> Add test
            </Button>
          }
        >
          Tests <span className="ml-1 text-sm font-normal text-muted">{samples} shown as samples, {form.tests.length - samples} hidden</span>
        </CardTitle>
        <p className="mb-4 text-sm text-muted">A submission is accepted when its output matches every test, ignoring trailing spaces and blank lines at the end.</p>
        <ul className="space-y-4">
          {form.tests.map((test, index) => (
            <li key={index} className="rounded-xl border border-border p-3">
              <div className="mb-2 flex items-center gap-3 text-sm">
                <span className="font-medium">Test {index + 1}</span>
                <label className="flex items-center gap-2 text-muted">
                  <input type="checkbox" checked={test.sample} onChange={(e) => setTest(index, { sample: e.target.checked })} className="size-4 accent-primary" />
                  Show as a sample
                </label>
                <button type="button" aria-label={`Remove test ${index + 1}`} disabled={form.tests.length === 1} onClick={() => set('tests', form.tests.filter((_, i) => i !== index))} className="ml-auto rounded-md p-1 text-muted hover:text-danger disabled:opacity-40">
                  <Trash2 className="size-4" />
                </button>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <Textarea aria-label={`Input of test ${index + 1}`} rows={3} className="font-mono text-xs" placeholder="Input" value={test.input} onChange={(e) => setTest(index, { input: e.target.value })} />
                <Textarea aria-label={`Expected output of test ${index + 1}`} rows={3} className="font-mono text-xs" placeholder="Expected output" value={test.output} onChange={(e) => setTest(index, { output: e.target.value })} />
              </div>
            </li>
          ))}
        </ul>
      </Card>

      <div className="flex gap-2">
        <Button type="submit" loading={save.isPending} disabled={!form.title.trim() || !form.slug.trim() || !form.statement.trim()}>
          Save problem
        </Button>
        <Button type="button" variant="ghost" onClick={onClose}>
          Cancel
        </Button>
      </div>
    </form>
  )
}

export function ProblemsTab() {
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const { data: problems } = useQuery({ queryKey: ['admin-problems'], queryFn: () => api<AdminProblem[]>('/api/admin/problems') })

  const remove = useMutation({
    mutationFn: (id: number) => api<void>(`/api/admin/problems/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['code-problems'] })
      return queryClient.invalidateQueries({ queryKey: ['admin-problems'] })
    },
    onError,
  })

  if (editing !== null) return <ProblemEditor id={editing} onClose={() => setEditing(null)} />

  return (
    <Card className="p-0">
      <div className="flex items-center justify-between gap-3 border-b border-border p-4">
        <p className="text-sm text-muted">Problems in the Code Lab. Drafts are visible to admins only.</p>
        <Button onClick={() => setEditing('new')}>
          <Plus className="size-4" /> New problem
        </Button>
      </div>
      {!problems ? (
        <Spinner />
      ) : (
        <ul className="divide-y divide-border">
          {problems.map((problem) => (
            <li key={problem.id} className="flex items-center gap-3 px-5 py-3">
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium">{problem.title}</p>
                <p className="truncate text-xs text-muted">
                  {problem.slug} · {problem.category} · {problem.difficulty.toLowerCase()} · {problem.testCount} tests
                </p>
              </div>
              <Badge tone={problem.published ? 'success' : 'neutral'}>{problem.published ? 'Published' : 'Draft'}</Badge>
              <button type="button" aria-label={`Edit ${problem.title}`} onClick={() => setEditing(problem.id)} className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-text">
                <Pencil className="size-4" />
              </button>
              <button
                type="button"
                aria-label={`Delete ${problem.title}`}
                onClick={() => window.confirm(`Delete "${problem.title}", its tests and everyone's submissions to it? To only hide it, edit it and switch off "Published".`) && remove.mutate(problem.id)}
                className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-danger"
              >
                <Trash2 className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}
