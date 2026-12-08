import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, CheckCircle2, Lightbulb, Play, RotateCcw, Send, Sparkles, XCircle } from 'lucide-react'
import { Markdown } from '../../components/Markdown'
import { Alert, Badge, Button, Card, Select, Spinner, Textarea, toast } from '../../components/ui'
import { ApiError, api, streamApi } from '../../lib/api'
import { cx, dateTimeLabel } from '../../lib/format'
import type { AiConversation, CodeLanguage, ProblemDetail, RunOutput, SampleResult, SubmissionResult, SubmissionSummary } from '../../lib/types'
import { CodeEditor } from './CodeEditor'

const DIFFICULTY_TONE = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' } as const

const STATUS_TEXT: Record<string, string> = {
  ACCEPTED: 'Accepted',
  WRONG_ANSWER: 'Wrong answer',
  COMPILE_ERROR: 'Does not compile',
  RUNTIME_ERROR: 'Crashed while running',
  TIME_LIMIT: 'Too slow (time limit)',
  JUDGE_ERROR: 'The judge had a problem',
  OK: 'Ran successfully',
}

const draftKey = (slug: string, language: CodeLanguage) => `code-draft:${slug}:${language}`

function Output({ label, text, tone }: { label: string; text: string | null; tone?: 'danger' }) {
  if (!text) return null
  return (
    <div>
      <p className="mb-1 text-xs font-medium uppercase tracking-wide text-muted">{label}</p>
      <pre className={cx('max-h-48 overflow-auto rounded-lg border border-border bg-surface-2 p-3 text-xs', tone === 'danger' && 'text-danger')}>{text.length > 4000 ? `${text.slice(0, 4000)}\n… (cut)` : text}</pre>
    </div>
  )
}

function RunDetails({ run }: { run: RunOutput }) {
  return (
    <div className="space-y-3">
      <Output label="Your output" text={run.stdout} />
      <Output label={run.status === 'COMPILE_ERROR' ? 'Compiler says' : 'Error output'} text={run.errorOutput} tone="danger" />
      {run.timeMs !== null && (
        <p className="text-xs text-muted">
          {run.timeMs} ms{run.memoryKb ? ` · ${Math.round(run.memoryKb / 1024)} MB` : ''}
        </p>
      )}
    </div>
  )
}

function SampleResults({ results }: { results: SampleResult[] }) {
  return (
    <div className="space-y-4">
      {results.map((result, index) => (
        <div key={index} className="rounded-xl border border-border p-3">
          <p className={cx('mb-3 flex items-center gap-2 text-sm font-medium', result.passed ? 'text-success' : 'text-danger')}>
            {result.passed ? <CheckCircle2 className="size-4" /> : <XCircle className="size-4" />}
            Sample {index + 1}: {result.passed ? 'passed' : result.run.status === 'OK' ? 'wrong answer' : STATUS_TEXT[result.run.status]}
          </p>
          <div className="space-y-3">
            <Output label="Input" text={result.input} />
            {!result.passed && <Output label="Expected" text={result.expected} />}
            <RunDetails run={result.run} />
          </div>
        </div>
      ))}
    </div>
  )
}

function Verdict({ result }: { result: SubmissionResult }) {
  const accepted = result.verdict === 'ACCEPTED'
  return (
    <div className="space-y-3">
      <Alert tone={accepted ? 'success' : 'danger'}>
        <strong>{STATUS_TEXT[result.verdict] ?? result.verdict}.</strong> {result.passed} of {result.total} tests passed
        {result.runtimeMs !== null ? `, slowest ${result.runtimeMs} ms.` : '.'}
      </Alert>
      {result.failure && (
        <div className="space-y-3">
          <p className="text-sm">
            Failed on test {result.failedCase}
            {result.failure.input === null ? ', which is hidden. Only what your program printed to the error stream is shown.' : ', one of the samples.'}
          </p>
          <Output label="Input" text={result.failure.input} />
          <Output label="Expected" text={result.failure.expected} />
          <RunDetails run={result.failure.run} />
        </div>
      )}
    </div>
  )
}

type Panel = 'tests' | 'custom' | 'submissions' | 'help'

export function ProblemPage() {
  const { slug = '' } = useParams()
  const queryClient = useQueryClient()

  const { data, isLoading, error } = useQuery({ queryKey: ['code-problem', slug], queryFn: () => api<ProblemDetail>(`/api/code/problems/${slug}`) })

  const [language, setLanguage] = useState<CodeLanguage | null>(null)
  const [code, setCode] = useState('')
  const [panel, setPanel] = useState<Panel>('tests')
  const [stdin, setStdin] = useState('')
  const [sampleResults, setSampleResults] = useState<SampleResult[] | null>(null)
  const [customResult, setCustomResult] = useState<RunOutput | null>(null)
  const [submission, setSubmission] = useState<SubmissionResult | null>(null)
  const [help, setHelp] = useState<{ text: string; busy: boolean; error: string }>({ text: '', busy: false, error: '' })
  const conversationId = useRef<number | null>(null)

  // Pick the language used last time (if this problem allows it) and load that draft.
  useEffect(() => {
    if (!data) return
    const remembered = localStorage.getItem('code-language') as CodeLanguage | null
    const chosen = data.languages.find((item) => item.id === remembered) ?? data.languages[0]
    setLanguage(chosen.id)
    setCode(localStorage.getItem(draftKey(slug, chosen.id)) ?? chosen.starterCode)
    setStdin(data.samples[0]?.input ?? '')
  }, [data, slug])

  function changeLanguage(next: CodeLanguage) {
    const info = data?.languages.find((item) => item.id === next)
    if (!info) return
    setLanguage(next)
    localStorage.setItem('code-language', next)
    setCode(localStorage.getItem(draftKey(slug, next)) ?? info.starterCode)
  }

  function changeCode(next: string) {
    setCode(next)
    if (language) localStorage.setItem(draftKey(slug, language), next)
  }

  const onError = (failure: Error) => toast.error(failure.message)
  const body = { language, code }

  const runSamples = useMutation({
    mutationFn: () => api<SampleResult[]>(`/api/code/problems/${slug}/run`, { method: 'POST', body }),
    onSuccess: (results) => {
      setSampleResults(results)
      setSubmission(null)
      setPanel('tests')
    },
    onError,
  })

  const runCustom = useMutation({
    mutationFn: () => api<RunOutput>('/api/code/run', { method: 'POST', body: { ...body, stdin } }),
    onSuccess: setCustomResult,
    onError,
  })

  const submit = useMutation({
    mutationFn: () => api<SubmissionResult>(`/api/code/problems/${slug}/submit`, { method: 'POST', body }),
    onSuccess: (result) => {
      setSubmission(result)
      setPanel('tests')
      queryClient.invalidateQueries({ queryKey: ['code-submissions', slug] })
      queryClient.invalidateQueries({ queryKey: ['code-problems'] })
      queryClient.invalidateQueries({ queryKey: ['code-progress'] })
      queryClient.invalidateQueries({ queryKey: ['code-problem', slug] })
    },
    onError,
  })

  const { data: submissions } = useQuery({
    queryKey: ['code-submissions', slug],
    queryFn: () => api<SubmissionSummary[]>(`/api/code/problems/${slug}/submissions`),
    enabled: panel === 'submissions',
  })

  /** Asks the AI tutor about this problem and the current code, streaming the answer into the panel. */
  async function askTutor(kind: 'hint' | 'error') {
    if (!data || !language || help.busy) return
    setPanel('help')
    setHelp({ text: '', busy: true, error: '' })

    const failing = submission?.failure?.run ?? sampleResults?.find((result) => !result.passed)?.run ?? customResult
    const trouble = failing ? [failing.errorOutput, failing.stdout && `Program output:\n${failing.stdout}`].filter(Boolean).join('\n').slice(0, 500) : ''
    const label = data.languages.find((item) => item.id === language)?.label ?? language
    const question =
      kind === 'hint'
        ? 'Give me one hint that moves me forward. Do not write the solution for me.'
        : 'Explain what is going wrong and how I should think about fixing it. Do not rewrite the whole program for me.'

    // The tutor accepts 4,000 characters, so the statement and the code are trimmed to fit.
    const content = [
      `I am solving "${data.problem.title}" in the Code Lab.`,
      `Problem:\n${data.statement.slice(0, 1300)}`,
      `My ${label} code:\n\`\`\`\n${code.slice(0, 1700)}\n\`\`\``,
      trouble && `What happened when it ran:\n${trouble}`,
      question,
    ]
      .filter(Boolean)
      .join('\n\n')

    try {
      if (conversationId.current === null) {
        const created = await api<AiConversation>('/api/ai/conversations', { method: 'POST', body: { topic: `Code Lab: ${data.problem.title}`.slice(0, 120) } })
        conversationId.current = created.id
      }
      await streamApi(`/api/ai/conversations/${conversationId.current}/messages`, { content }, { onText: (piece) => setHelp((current) => ({ ...current, text: current.text + piece })) })
      setHelp((current) => ({ ...current, busy: false }))
    } catch (caught) {
      setHelp((current) => ({ ...current, busy: false, error: caught instanceof ApiError ? caught.message : 'Could not reach the server.' }))
    }
  }

  if (isLoading) return <Spinner />
  if (error || !data || !language) {
    return (
      <Card>
        <Alert>{error?.message ?? 'This problem could not be loaded.'}</Alert>
        <Link to="/code" className="mt-4 inline-block text-sm font-medium text-primary hover:underline">
          Back to the Code Lab
        </Link>
      </Card>
    )
  }

  const busy = runSamples.isPending || runCustom.isPending || submit.isPending
  const starter = data.languages.find((item) => item.id === language)?.starterCode ?? ''
  const panels: [Panel, string][] = [
    ['tests', 'Results'],
    ['custom', 'Custom input'],
    ['submissions', 'Submissions'],
    ['help', 'AI help'],
  ]

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <Link to="/code" aria-label="Back to the Code Lab" className="rounded-lg p-1.5 text-muted hover:bg-surface-2 hover:text-text">
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="text-xl font-semibold">{data.problem.title}</h1>
        <Badge tone={DIFFICULTY_TONE[data.problem.difficulty]}>{data.problem.difficulty.toLowerCase()}</Badge>
        {data.problem.status === 'SOLVED' && (
          <Badge tone="success">
            <CheckCircle2 className="size-3" /> Solved
          </Badge>
        )}
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
        <Card className="max-h-[calc(100vh-11rem)] overflow-y-auto">
          <Markdown text={data.statement} />
          {data.samples.map((sample, index) => (
            <div key={index} className="mt-5 space-y-2">
              <p className="text-sm font-semibold">Sample {index + 1}</p>
              <Output label="Input" text={sample.input} />
              <Output label="Output" text={sample.output} />
            </div>
          ))}
          <p className="mt-5 text-xs text-muted">
            Your program reads from standard input and writes to standard output. Submitting also runs {data.hiddenTestCount} hidden tests.
          </p>
        </Card>

        <div className="flex min-w-0 flex-col gap-4">
          <Card className="p-0">
            <div className="flex flex-wrap items-center gap-2 border-b border-border p-3">
              <Select aria-label="Language" className="w-52" value={language} onChange={(e) => changeLanguage(e.target.value as CodeLanguage)}>
                {data.languages.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.label}
                  </option>
                ))}
              </Select>
              <Button variant="ghost" size="sm" onClick={() => window.confirm('Replace your code with the starting template?') && changeCode(starter)}>
                <RotateCcw className="size-4" /> Reset
              </Button>
              <div className="ml-auto flex gap-2">
                <Button variant="secondary" loading={runSamples.isPending} disabled={busy || !code.trim()} onClick={() => runSamples.mutate()}>
                  <Play className="size-4" /> Run samples
                </Button>
                <Button loading={submit.isPending} disabled={busy || !code.trim()} onClick={() => submit.mutate()}>
                  <Send className="size-4" /> Submit
                </Button>
              </div>
            </div>
            <div className="h-[26rem]">
              <CodeEditor language={language} value={code} onChange={changeCode} />
            </div>
          </Card>

          <Card className="p-0">
            <div className="flex flex-wrap items-center gap-1 border-b border-border p-2" role="tablist">
              {panels.map(([id, label]) => (
                <button key={id} type="button" role="tab" aria-selected={panel === id} onClick={() => setPanel(id)} className={cx('rounded-lg px-3 py-1.5 text-sm font-medium', panel === id ? 'bg-primary-soft text-primary' : 'text-muted hover:text-text')}>
                  {label}
                </button>
              ))}
            </div>

            <div className="p-4">
              {panel === 'tests' &&
                (submit.isPending ? (
                  <Spinner label="Judging against every test" />
                ) : runSamples.isPending ? (
                  <Spinner label="Running the samples" />
                ) : submission ? (
                  <Verdict result={submission} />
                ) : sampleResults ? (
                  <SampleResults results={sampleResults} />
                ) : (
                  <p className="text-sm text-muted">Run the samples to check your idea, then submit to be judged against the hidden tests.</p>
                ))}

              {panel === 'custom' && (
                <div className="space-y-3">
                  <Textarea aria-label="Input for your program" className="font-mono text-xs" rows={4} maxLength={20000} value={stdin} onChange={(e) => setStdin(e.target.value)} placeholder="Type the input your program should read" />
                  <Button variant="secondary" size="sm" loading={runCustom.isPending} disabled={busy || !code.trim()} onClick={() => runCustom.mutate()}>
                    <Play className="size-4" /> Run with this input
                  </Button>
                  {customResult && (
                    <div className="space-y-3">
                      <p className={cx('text-sm font-medium', customResult.status === 'OK' ? 'text-success' : 'text-danger')}>{STATUS_TEXT[customResult.status]}</p>
                      <RunDetails run={customResult} />
                    </div>
                  )}
                </div>
              )}

              {panel === 'submissions' &&
                (!submissions ? (
                  <Spinner />
                ) : submissions.length === 0 ? (
                  <p className="text-sm text-muted">You have not submitted this problem yet.</p>
                ) : (
                  <ul className="divide-y divide-border">
                    {submissions.map((item) => (
                      <li key={item.id} className="flex flex-wrap items-center gap-3 py-2 text-sm">
                        <Badge tone={item.verdict === 'ACCEPTED' ? 'success' : 'danger'}>{STATUS_TEXT[item.verdict] ?? item.verdict}</Badge>
                        <span className="text-muted">
                          {item.passed}/{item.total} · {data.languages.find((l) => l.id === item.language)?.label ?? item.language} · {dateTimeLabel(item.createdAt)}
                        </span>
                        <Button
                          variant="ghost"
                          size="sm"
                          className="ml-auto"
                          onClick={() => {
                            if (item.language !== language) changeLanguage(item.language)
                            changeCode(item.code)
                            localStorage.setItem(draftKey(slug, item.language), item.code)
                          }}
                        >
                          Load this code
                        </Button>
                      </li>
                    ))}
                  </ul>
                ))}

              {panel === 'help' && (
                <div className="space-y-3">
                  <div className="flex flex-wrap gap-2">
                    <Button variant="secondary" size="sm" disabled={help.busy} onClick={() => void askTutor('hint')}>
                      <Lightbulb className="size-4" /> Give me a hint
                    </Button>
                    <Button variant="secondary" size="sm" disabled={help.busy} onClick={() => void askTutor('error')}>
                      <Sparkles className="size-4" /> Explain what is going wrong
                    </Button>
                  </div>
                  {help.error && <Alert>{help.error}</Alert>}
                  {help.busy && !help.text && <Spinner label="Thinking" />}
                  {help.text && <Markdown text={help.text} />}
                  {!help.text && !help.busy && !help.error && (
                    <p className="text-sm text-muted">The tutor sees the problem, your code and the latest error. It gives hints rather than solutions, and each request counts towards your daily AI allowance.</p>
                  )}
                </div>
              )}
            </div>
          </Card>
        </div>
      </div>
    </div>
  )
}
