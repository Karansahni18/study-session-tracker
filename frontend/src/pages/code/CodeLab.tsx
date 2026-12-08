import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, ChevronLeft, ChevronRight, CircleDashed, ExternalLink } from 'lucide-react'
import { PageHeader } from '../../components/AppShell'
import { Alert, Badge, Button, Card, Input, Select, Spinner, toast } from '../../components/ui'
import { api } from '../../lib/api'
import { cx } from '../../lib/format'
import type { CodeProgress, CodeforcesPage, ProblemSummary } from '../../lib/types'

const DIFFICULTY_TONE = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' } as const

const CODEFORCES_TAGS = ['implementation', 'math', 'greedy', 'dp', 'data structures', 'brute force', 'constructive algorithms', 'graphs', 'sortings', 'binary search', 'dfs and similar', 'trees', 'strings', 'number theory', 'two pointers', 'bitmasks']

const OTHER_SITES = [
  { name: 'LeetCode', url: 'https://leetcode.com/problemset/', text: 'The standard place to practise interview-style data structures and algorithms problems.' },
  { name: 'Deep-ML', url: 'https://www.deep-ml.com/problems', text: 'Implement machine-learning building blocks from scratch: losses, layers, optimisers.' },
  { name: 'TensorTonic', url: 'https://www.tensortonic.com/', text: 'Machine-learning coding problems in the style of an online judge.' },
]

function ProblemsTab() {
  const [category, setCategory] = useState<'ALL' | 'DSA' | 'ML'>('ALL')
  const [difficulty, setDifficulty] = useState<'ALL' | 'EASY' | 'MEDIUM' | 'HARD'>('ALL')

  const { data: problems, isLoading } = useQuery({ queryKey: ['code-problems'], queryFn: () => api<ProblemSummary[]>('/api/code/problems') })
  const { data: progress } = useQuery({ queryKey: ['code-progress'], queryFn: () => api<CodeProgress>('/api/code/progress') })

  const shown = (problems ?? []).filter((problem) => (category === 'ALL' || problem.category === category) && (difficulty === 'ALL' || problem.difficulty === difficulty))

  return (
    <div className="space-y-5">
      {progress && (
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          {[
            ['Solved', `${progress.solved} of ${progress.total}`],
            ['Easy', String(progress.easySolved)],
            ['Medium', String(progress.mediumSolved)],
            ['Hard', String(progress.hardSolved)],
          ].map(([label, value]) => (
            <Card key={label} className="p-4">
              <p className="text-sm text-muted">{label}</p>
              <p className="mt-1 text-2xl font-semibold tabular-nums">{value}</p>
            </Card>
          ))}
        </div>
      )}

      <Card className="p-0">
        <div className="flex flex-wrap gap-3 border-b border-border p-4">
          <Select aria-label="Category" className="w-56" value={category} onChange={(e) => setCategory(e.target.value as typeof category)}>
            <option value="ALL">All categories</option>
            <option value="DSA">Data structures and algorithms</option>
            <option value="ML">Machine learning</option>
          </Select>
          <Select aria-label="Difficulty" className="w-44" value={difficulty} onChange={(e) => setDifficulty(e.target.value as typeof difficulty)}>
            <option value="ALL">Any difficulty</option>
            <option value="EASY">Easy</option>
            <option value="MEDIUM">Medium</option>
            <option value="HARD">Hard</option>
          </Select>
        </div>

        {isLoading ? (
          <Spinner />
        ) : shown.length === 0 ? (
          <p className="py-10 text-center text-sm text-muted">No problems match those filters.</p>
        ) : (
          <ul className="divide-y divide-border">
            {shown.map((problem) => (
              <li key={problem.id}>
                <Link to={`/code/${problem.slug}`} className="flex items-center gap-3 px-5 py-3 hover:bg-surface-2">
                  {problem.status === 'SOLVED' ? (
                    <CheckCircle2 className="size-5 shrink-0 text-success" aria-label="Solved" />
                  ) : problem.status === 'ATTEMPTED' ? (
                    <CircleDashed className="size-5 shrink-0 text-warning" aria-label="Attempted" />
                  ) : (
                    <span className="size-5 shrink-0" />
                  )}
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-medium">{problem.title}</span>
                    <span className="block truncate text-xs text-muted">{problem.tags.join(' · ')}</span>
                  </span>
                  {problem.category === 'ML' && <Badge tone="primary">ML</Badge>}
                  <Badge tone={DIFFICULTY_TONE[problem.difficulty]}>{problem.difficulty.toLowerCase()}</Badge>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  )
}

function CodeforcesTab() {
  const queryClient = useQueryClient()
  const [tag, setTag] = useState('')
  const [minRating, setMinRating] = useState('')
  const [maxRating, setMaxRating] = useState('')
  const [page, setPage] = useState(0)
  const [handle, setHandle] = useState('')

  const { data, isLoading, error } = useQuery({
    queryKey: ['codeforces', tag, minRating, maxRating, page],
    queryFn: () => api<CodeforcesPage>('/api/code/codeforces/problems', { query: { tag, minRating, maxRating, page } }),
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  })

  const link = useMutation({
    mutationFn: (value: string) => api<{ message: string }>('/api/code/codeforces/handle', { method: 'PUT', body: { handle: value } }),
    onSuccess: (result) => {
      toast.success(result.message)
      setHandle('')
      return queryClient.invalidateQueries({ queryKey: ['codeforces'] })
    },
    onError: (failure: Error) => toast.error(failure.message),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (handle.trim()) link.mutate(handle.trim())
  }

  const filter = (setter: (value: string) => void) => (event: React.ChangeEvent<HTMLSelectElement>) => {
    setter(event.target.value)
    setPage(0)
  }
  const ratings = Array.from({ length: 28 }, (_, index) => 800 + index * 100)

  return (
    <div className="space-y-5">
      <Card>
        <p className="text-sm text-muted">
          Codeforces shares its problem list and your solve history, but not the problem text or a way to submit. So these open on codeforces.com, and the ticks below come from your Codeforces account.
        </p>
        {data?.handle ? (
          <p className="mt-3 flex flex-wrap items-center gap-3 text-sm">
            Linked to <strong>{data.handle}</strong> · {data.solvedByYou} solved there
            <Button variant="ghost" size="sm" loading={link.isPending} onClick={() => link.mutate('')}>
              Unlink
            </Button>
          </p>
        ) : (
          <form onSubmit={submit} className="mt-3 flex max-w-md gap-2">
            <Input aria-label="Your Codeforces handle" placeholder="Your Codeforces handle" maxLength={40} value={handle} onChange={(e) => setHandle(e.target.value)} />
            <Button type="submit" variant="secondary" loading={link.isPending} disabled={!handle.trim()}>
              Link
            </Button>
          </form>
        )}
        {data?.notice && (
          <div className="mt-3">
            <Alert tone="warning">{data.notice}</Alert>
          </div>
        )}
      </Card>

      <Card className="p-0">
        <div className="flex flex-wrap gap-3 border-b border-border p-4">
          <Select aria-label="Topic" className="w-56" value={tag} onChange={filter(setTag)}>
            <option value="">All topics</option>
            {CODEFORCES_TAGS.map((name) => (
              <option key={name} value={name}>
                {name}
              </option>
            ))}
          </Select>
          <Select aria-label="Minimum rating" className="w-40" value={minRating} onChange={filter(setMinRating)}>
            <option value="">Min rating</option>
            {ratings.map((rating) => (
              <option key={rating} value={rating}>
                {rating}
              </option>
            ))}
          </Select>
          <Select aria-label="Maximum rating" className="w-40" value={maxRating} onChange={filter(setMaxRating)}>
            <option value="">Max rating</option>
            {ratings.map((rating) => (
              <option key={rating} value={rating}>
                {rating}
              </option>
            ))}
          </Select>
        </div>

        {error ? (
          <div className="p-4">
            <Alert>{error.message}</Alert>
          </div>
        ) : isLoading || !data ? (
          <Spinner label="Loading the Codeforces problem list" />
        ) : data.content.length === 0 ? (
          <p className="py-10 text-center text-sm text-muted">No Codeforces problems match those filters.</p>
        ) : (
          <ul className="divide-y divide-border">
            {data.content.map((problem) => (
              <li key={problem.id}>
                <a href={problem.url} target="_blank" rel="noreferrer" className="flex items-center gap-3 px-5 py-3 hover:bg-surface-2">
                  {problem.solved ? <CheckCircle2 className="size-5 shrink-0 text-success" aria-label="Solved" /> : <span className="size-5 shrink-0" />}
                  <span className="w-16 shrink-0 text-xs tabular-nums text-muted">{problem.id}</span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-medium">{problem.name}</span>
                    <span className="block truncate text-xs text-muted">{problem.tags.join(' · ')}</span>
                  </span>
                  {problem.rating && <Badge>{problem.rating}</Badge>}
                  <ExternalLink className="size-4 shrink-0 text-muted" aria-hidden />
                </a>
              </li>
            ))}
          </ul>
        )}

        {data && data.totalPages > 1 && (
          <div className="flex items-center justify-between border-t border-border px-5 py-3 text-sm text-muted">
            <span>
              Page {data.page + 1} of {data.totalPages} · {data.totalElements} problems
            </span>
            <div className="flex gap-2">
              <Button variant="secondary" size="sm" disabled={data.page === 0} onClick={() => setPage(data.page - 1)}>
                <ChevronLeft className="size-4" /> Previous
              </Button>
              <Button variant="secondary" size="sm" disabled={data.page + 1 >= data.totalPages} onClick={() => setPage(data.page + 1)}>
                Next <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  )
}

function OtherSitesTab() {
  return (
    <div className="space-y-4">
      <Alert tone="neutral">These sites have no public API, so their problems cannot be listed or solved inside this app. The links open them in a new tab.</Alert>
      <div className="grid gap-4 md:grid-cols-3">
        {OTHER_SITES.map((site) => (
          <Card key={site.name}>
            <h2 className="font-semibold">{site.name}</h2>
            <p className="mt-1 text-sm text-muted">{site.text}</p>
            <a href={site.url} target="_blank" rel="noreferrer" className="mt-4 inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline">
              Open {site.name} <ExternalLink className="size-4" />
            </a>
          </Card>
        ))}
      </div>
    </div>
  )
}

export function CodeLab() {
  const [tab, setTab] = useState<'problems' | 'codeforces' | 'other'>('problems')
  const tabs = [
    ['problems', 'Problems'],
    ['codeforces', 'Codeforces'],
    ['other', 'More sites'],
  ] as const

  return (
    <>
      <PageHeader title="Code Lab" subtitle="Solve problems in the built-in editor. Your code runs in a sandbox and is judged against hidden tests." />

      <div className="mb-4 inline-flex rounded-xl border border-border bg-surface p-1" role="tablist">
        {tabs.map(([id, label]) => (
          <button key={id} type="button" role="tab" aria-selected={tab === id} onClick={() => setTab(id)} className={cx('rounded-lg px-4 py-1.5 text-sm font-medium transition-colors', tab === id ? 'bg-primary-soft text-primary' : 'text-muted hover:text-text')}>
            {label}
          </button>
        ))}
      </div>

      {tab === 'problems' ? <ProblemsTab /> : tab === 'codeforces' ? <CodeforcesTab /> : <OtherSitesTab />}
    </>
  )
}
