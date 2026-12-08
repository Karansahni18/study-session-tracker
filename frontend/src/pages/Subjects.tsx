import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, Pencil, Plus, Tags, Trash2, X } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Button, Card, EmptyState, Input, Spinner, toast } from '../components/ui'
import { api } from '../lib/api'
import type { Subject } from '../lib/types'

export function Subjects() {
  const queryClient = useQueryClient()
  const [name, setName] = useState('')
  const [editing, setEditing] = useState<{ id: number; name: string } | null>(null)

  const { data: subjects, isLoading } = useQuery({ queryKey: ['subjects'], queryFn: () => api<Subject[]>('/api/subjects') })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['subjects'] })
  const onError = (error: Error) => toast.error(error.message)

  const create = useMutation({
    mutationFn: (value: string) => api<Subject>('/api/subjects', { method: 'POST', body: { name: value } }),
    onSuccess: () => {
      setName('')
      return refresh()
    },
    onError,
  })
  const rename = useMutation({
    mutationFn: (subject: { id: number; name: string }) => api<Subject>(`/api/subjects/${subject.id}`, { method: 'PUT', body: { name: subject.name } }),
    onSuccess: () => {
      setEditing(null)
      queryClient.invalidateQueries({ queryKey: ['sessions'] })
      return refresh()
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api<void>(`/api/subjects/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
    onError,
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (name.trim()) create.mutate(name.trim())
  }

  return (
    <>
      <PageHeader title="Subjects" subtitle="What you study. Sessions and tasks are grouped by these." />

      <Card>
        <form onSubmit={submit} className="mb-4 flex gap-2">
          <Input aria-label="New subject name" placeholder="Add a subject, e.g. Operating Systems" maxLength={50} value={name} onChange={(e) => setName(e.target.value)} />
          <Button type="submit" loading={create.isPending} disabled={!name.trim()}>
            <Plus className="size-4" /> Add
          </Button>
        </form>

        {isLoading ? (
          <Spinner />
        ) : !subjects?.length ? (
          <EmptyState icon={<Tags className="size-5" />} title="No subjects yet">
            Add your first one above to start logging sessions.
          </EmptyState>
        ) : (
          <ul className="divide-y divide-border">
            {subjects.map((subject) => (
              <li key={subject.id} className="flex items-center gap-2 py-2.5">
                {editing?.id === subject.id ? (
                  <form
                    className="flex flex-1 gap-2"
                    onSubmit={(event) => {
                      event.preventDefault()
                      if (editing.name.trim()) rename.mutate({ id: subject.id, name: editing.name.trim() })
                    }}
                  >
                    <Input autoFocus aria-label="Subject name" maxLength={50} value={editing.name} onChange={(e) => setEditing({ id: subject.id, name: e.target.value })} />
                    <Button type="submit" size="md" loading={rename.isPending} aria-label="Save">
                      <Check className="size-4" />
                    </Button>
                    <Button type="button" variant="secondary" onClick={() => setEditing(null)} aria-label="Cancel">
                      <X className="size-4" />
                    </Button>
                  </form>
                ) : (
                  <>
                    <span className="flex-1 truncate text-sm font-medium">{subject.name}</span>
                    <button type="button" onClick={() => setEditing({ id: subject.id, name: subject.name })} aria-label={`Rename ${subject.name}`} className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-text">
                      <Pencil className="size-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => window.confirm(`Delete "${subject.name}"? This only works if it has no sessions.`) && remove.mutate(subject.id)}
                      aria-label={`Delete ${subject.name}`}
                      className="rounded-md p-1.5 text-muted hover:bg-surface-2 hover:text-danger"
                    >
                      <Trash2 className="size-4" />
                    </button>
                  </>
                )}
              </li>
            ))}
          </ul>
        )}
      </Card>
    </>
  )
}
