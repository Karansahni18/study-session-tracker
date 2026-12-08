import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, MessageSquarePlus, Send, Sparkles, Square, Trash2, X } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Markdown as Rendered } from '../components/Markdown'
import { Alert, Badge, Button, Card, CardTitle, EmptyState, Field, Input, Select, Spinner, toast } from '../components/ui'
import { ApiError, api, streamApi } from '../lib/api'
import { cx, timeAgo } from '../lib/format'
import type { AiConversation, AiConversationDetail, AiMessage, AiStatus, PracticeSet, Subject } from '../lib/types'

const STARTERS = ['Explain this topic from the basics', 'Quiz me, one question at a time', 'Give me a worked example', 'What are the common mistakes here?']

function Bubble({ role, children }: { role: 'user' | 'assistant'; children: React.ReactNode }) {
  return (
    <div className={cx('flex', role === 'user' ? 'justify-end' : 'justify-start')}>
      <div className={cx('max-w-[min(100%,44rem)] rounded-2xl px-4 py-2.5', role === 'user' ? 'bg-primary-soft' : 'border border-border bg-surface')}>{children}</div>
    </div>
  )
}

/* ---------- Chat ---------- */

function NewChatForm({ subjects, onCreate, busy }: { subjects: Subject[]; onCreate: (input: { subjectId: number | null; topic: string }) => void; busy: boolean }) {
  const [subjectId, setSubjectId] = useState<number | null>(null)
  const [topic, setTopic] = useState('')

  return (
    <form
      className="space-y-3"
      onSubmit={(event) => {
        event.preventDefault()
        onCreate({ subjectId, topic: topic.trim() })
      }}
    >
      <Field label="Subject" htmlFor="chat-subject">
        <Select id="chat-subject" value={subjectId ?? ''} onChange={(e) => setSubjectId(e.target.value ? Number(e.target.value) : null)}>
          <option value="">Any subject</option>
          {subjects.map((subject) => (
            <option key={subject.id} value={subject.id}>
              {subject.name}
            </option>
          ))}
        </Select>
      </Field>
      <Field label="Topic" htmlFor="chat-topic" hint="Optional. Telling the tutor the topic keeps its answers on target.">
        <Input id="chat-topic" maxLength={120} value={topic} onChange={(e) => setTopic(e.target.value)} placeholder="Dynamic programming" />
      </Field>
      <Button type="submit" loading={busy} className="w-full">
        <MessageSquarePlus className="size-4" /> Start chat
      </Button>
    </form>
  )
}

function Conversation({ conversationId, disabled, onUsed }: { conversationId: number; disabled: boolean; onUsed: () => void }) {
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState('')
  const [pending, setPending] = useState<string | null>(null)
  const [streaming, setStreaming] = useState<string | null>(null)
  const [error, setError] = useState('')
  const abort = useRef<AbortController | null>(null)
  const bottom = useRef<HTMLDivElement>(null)

  const { data, isLoading } = useQuery({
    queryKey: ['ai-conversation', conversationId],
    queryFn: () => api<AiConversationDetail>(`/api/ai/conversations/${conversationId}`),
  })

  // Leaving the chat stops a reply that is still being written.
  useEffect(() => () => abort.current?.abort(), [conversationId])

  useEffect(() => {
    bottom.current?.scrollIntoView({ block: 'end' })
  }, [data, streaming, pending])

  async function send(text: string) {
    const content = text.trim()
    if (!content || streaming !== null) return

    setDraft('')
    setError('')
    setPending(content)
    setStreaming('')
    abort.current = new AbortController()

    try {
      await streamApi(`/api/ai/conversations/${conversationId}/messages`, { content }, { onText: (piece) => setStreaming((current) => (current ?? '') + piece) }, abort.current.signal)
    } catch (caught) {
      const stopped = caught instanceof DOMException && caught.name === 'AbortError'
      if (!stopped) setError(caught instanceof ApiError ? caught.message : 'Could not reach the server.')
    } finally {
      // Whatever was generated is stored on the server; reload so the list shows the saved messages.
      await queryClient.invalidateQueries({ queryKey: ['ai-conversation', conversationId] })
      queryClient.invalidateQueries({ queryKey: ['ai-conversations'] })
      setPending(null)
      setStreaming(null)
      onUsed()
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    void send(draft)
  }

  function onKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault()
      void send(draft)
    }
  }

  const messages: Pick<AiMessage, 'role' | 'content'>[] = data?.messages ?? []
  const busy = streaming !== null

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className="border-b border-border px-5 py-3">
        <p className="truncate font-semibold">{data?.conversation.title ?? 'Chat'}</p>
        <p className="text-xs text-muted">{[data?.conversation.subjectName, data?.conversation.topic].filter(Boolean).join(' · ') || 'General study help'}</p>
      </div>

      <div className="min-h-0 flex-1 space-y-4 overflow-y-auto px-5 py-5" aria-live="polite">
        {isLoading && <Spinner />}
        {!isLoading && messages.length === 0 && !pending && (
          <EmptyState icon={<Sparkles className="size-5" />} title="Ask anything about what you are studying">
            <div className="mt-3 flex flex-wrap justify-center gap-2">
              {STARTERS.map((starter) => (
                <button key={starter} type="button" disabled={disabled} onClick={() => void send(starter)} className="rounded-full border border-border px-3 py-1.5 text-sm text-text hover:bg-surface-2 disabled:opacity-50">
                  {starter}
                </button>
              ))}
            </div>
          </EmptyState>
        )}
        {messages.map((message, index) => (
          <Bubble key={index} role={message.role}>
            {message.role === 'user' ? <p className="whitespace-pre-wrap text-[0.9375rem]">{message.content}</p> : <Rendered text={message.content} />}
          </Bubble>
        ))}
        {pending && (
          <Bubble role="user">
            <p className="whitespace-pre-wrap text-[0.9375rem]">{pending}</p>
          </Bubble>
        )}
        {busy && <Bubble role="assistant">{streaming ? <Rendered text={streaming} /> : <span className="text-sm text-muted">Thinking…</span>}</Bubble>}
        {error && <Alert>{error}</Alert>}
        <div ref={bottom} />
      </div>

      <form onSubmit={submit} className="flex items-end gap-2 border-t border-border p-3">
        <textarea
          aria-label="Your question"
          rows={1}
          maxLength={4000}
          disabled={disabled}
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          onKeyDown={onKeyDown}
          placeholder={disabled ? 'The tutor is not available right now' : 'Ask a question. Enter sends, Shift+Enter adds a line.'}
          className="max-h-40 min-h-10 flex-1 resize-y rounded-lg border border-border bg-surface px-3 py-2 text-sm focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/25 disabled:opacity-60"
        />
        {busy ? (
          <Button type="button" variant="secondary" onClick={() => abort.current?.abort()}>
            <Square className="size-4" /> Stop
          </Button>
        ) : (
          <Button type="submit" disabled={disabled || !draft.trim()}>
            <Send className="size-4" /> Send
          </Button>
        )}
      </form>
    </div>
  )
}

function ChatTab({ subjects, disabled, onUsed }: { subjects: Subject[]; disabled: boolean; onUsed: () => void }) {
  const queryClient = useQueryClient()
  const [activeId, setActiveId] = useState<number | 'new' | null>(null)

  const { data: conversations } = useQuery({ queryKey: ['ai-conversations'], queryFn: () => api<AiConversation[]>('/api/ai/conversations') })

  const create = useMutation({
    mutationFn: (input: { subjectId: number | null; topic: string }) => api<AiConversation>('/api/ai/conversations', { method: 'POST', body: input }),
    onSuccess: (created) => {
      setActiveId(created.id)
      return queryClient.invalidateQueries({ queryKey: ['ai-conversations'] })
    },
    onError: (error: Error) => toast.error(error.message),
  })

  const remove = useMutation({
    mutationFn: (id: number) => api<void>(`/api/ai/conversations/${id}`, { method: 'DELETE' }),
    onSuccess: (_result, id) => {
      if (activeId === id) setActiveId(null)
      return queryClient.invalidateQueries({ queryKey: ['ai-conversations'] })
    },
    onError: (error: Error) => toast.error(error.message),
  })

  // Open the most recent chat by default, or the "new chat" form when there is none.
  const selected = activeId ?? (conversations ? (conversations[0]?.id ?? 'new') : null)

  return (
    <div className="grid gap-5 lg:grid-cols-[17rem_1fr]">
      <Card className="h-fit p-3">
        <Button variant="secondary" className="w-full" onClick={() => setActiveId('new')}>
          <MessageSquarePlus className="size-4" /> New chat
        </Button>
        <ul className="mt-3 max-h-[26rem] space-y-0.5 overflow-y-auto">
          {conversations?.map((conversation) => (
            <li key={conversation.id} className="group flex items-center">
              <button
                type="button"
                onClick={() => setActiveId(conversation.id)}
                aria-current={selected === conversation.id}
                className={cx('min-w-0 flex-1 rounded-lg px-3 py-2 text-left', selected === conversation.id ? 'bg-primary-soft text-primary' : 'hover:bg-surface-2')}
              >
                <span className="block truncate text-sm font-medium">{conversation.title}</span>
                <span className="block truncate text-xs text-muted">{[conversation.subjectName, timeAgo(conversation.updatedAt)].filter(Boolean).join(' · ')}</span>
              </button>
              <button
                type="button"
                aria-label={`Delete chat "${conversation.title}"`}
                onClick={() => window.confirm(`Delete the chat "${conversation.title}"?`) && remove.mutate(conversation.id)}
                className="rounded-md p-1.5 text-muted opacity-0 hover:text-danger focus:opacity-100 group-hover:opacity-100"
              >
                <Trash2 className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      </Card>

      <Card className="flex h-[calc(100vh-17rem)] min-h-[26rem] flex-col overflow-hidden p-0">
        {selected === null ? (
          <Spinner />
        ) : selected === 'new' ? (
          <div className="mx-auto w-full max-w-sm p-6">
            <h2 className="mb-4 text-lg font-semibold">What do you want to study?</h2>
            <NewChatForm subjects={subjects} busy={create.isPending} onCreate={(input) => create.mutate(input)} />
          </div>
        ) : (
          <Conversation key={selected} conversationId={selected} disabled={disabled} onUsed={onUsed} />
        )}
      </Card>
    </div>
  )
}

/* ---------- Practice ---------- */

function PracticeRunner({ set, onDone }: { set: PracticeSet; onDone: (marked: PracticeSet) => void }) {
  const questions = set.questions ?? []
  const [answers, setAnswers] = useState<(number | null)[]>(() => questions.map((question) => question.chosenIndex))
  const [texts, setTexts] = useState<string[]>(() => questions.map((question) => question.answerText ?? ''))

  const submit = useMutation({
    mutationFn: () => api<PracticeSet>(`/api/ai/practice/${set.id}/submit`, { method: 'POST', body: { answers, texts: texts.map((text) => text.trim() || null) } }),
    onSuccess: onDone,
    onError: (error: Error) => toast.error(error.message),
  })

  const answered = questions.filter((question, index) => (question.type === 'SHORT' ? texts[index].trim() !== '' : answers[index] !== null)).length
  const hasWritten = questions.some((question) => question.type === 'SHORT')

  return (
    <div className="space-y-4">
      {set.completed && (
        <Alert tone={set.correctCount! * 2 >= set.questionCount ? 'success' : 'warning'}>
          You got <strong>{set.correctCount}</strong> of {set.questionCount} right.
        </Alert>
      )}

      {questions.map((question, index) => (
        <Card key={question.id}>
          <div className="mb-3 flex gap-2">
            <span className="font-semibold text-muted">{index + 1}.</span>
            <Rendered text={question.prompt} />
          </div>

          {question.type === 'SHORT' ? (
            <div className="space-y-3">
              <textarea
                aria-label={`Your answer to question ${index + 1}`}
                rows={3}
                maxLength={2000}
                disabled={set.completed}
                value={texts[index]}
                onChange={(event) => setTexts((current) => current.map((value, i) => (i === index ? event.target.value : value)))}
                placeholder="Write your answer in a sentence or two"
                className="w-full rounded-lg border border-border bg-surface px-3 py-2 text-sm focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/25 disabled:opacity-80"
              />
              {set.completed && (
                <div className={cx('rounded-xl border px-3 py-2 text-sm', question.correct ? 'border-success bg-success-soft' : 'border-danger bg-danger-soft')}>
                  <p className="flex items-center gap-2 font-medium">
                    {question.correct ? <Check className="size-4 text-success" /> : <X className="size-4 text-danger" />}
                    {question.correct ? 'Correct' : question.answerText ? 'Not quite' : 'Not answered'}
                  </p>
                  {question.feedback && <p className="mt-1">{question.feedback}</p>}
                </div>
              )}
              {set.completed && question.expectedAnswer && (
                <div className="rounded-xl bg-surface-2 px-3 py-2 text-sm">
                  <p className="mb-1 font-medium">Model answer</p>
                  <Rendered text={question.expectedAnswer} />
                </div>
              )}
            </div>
          ) : (
            <div className="space-y-2" role="radiogroup" aria-label={`Question ${index + 1}`}>
              {question.options.map((option, optionIndex) => {
                const chosen = answers[index] === optionIndex
                const correct = set.completed && question.correctIndex === optionIndex
                const wrong = set.completed && chosen && !correct
                return (
                  <button
                    key={optionIndex}
                    type="button"
                    role="radio"
                    aria-checked={chosen}
                    disabled={set.completed}
                    onClick={() => setAnswers((current) => current.map((value, i) => (i === index ? optionIndex : value)))}
                    className={cx(
                      'flex w-full items-start gap-3 rounded-xl border px-3 py-2.5 text-left text-sm transition-colors',
                      correct ? 'border-success bg-success-soft' : wrong ? 'border-danger bg-danger-soft' : chosen ? 'border-primary bg-primary-soft' : 'border-border hover:bg-surface-2',
                      set.completed && 'cursor-default',
                    )}
                  >
                    <span className={cx('mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full border text-xs', chosen || correct ? 'border-transparent' : 'border-border')}>
                      {correct ? <Check className="size-4 text-success" /> : wrong ? <X className="size-4 text-danger" /> : chosen ? <span className="size-2.5 rounded-full bg-primary" /> : null}
                    </span>
                    <span className="min-w-0 flex-1">
                      <Rendered text={option} />
                    </span>
                    {correct && <Badge tone="success">Correct answer</Badge>}
                    {wrong && <Badge tone="danger">Your answer</Badge>}
                  </button>
                )
              })}
            </div>
          )}

          {set.completed && question.explanation && (
            <div className="mt-3 rounded-xl bg-surface-2 px-3 py-2 text-sm">
              <p className="mb-1 font-medium">Why</p>
              <Rendered text={question.explanation} />
            </div>
          )}
        </Card>
      ))}

      {!set.completed && (
        <div className="flex flex-wrap items-center justify-between gap-3">
          <span className="text-sm text-muted">
            {answered} of {questions.length} answered{hasWritten ? '. Written answers are marked by the AI tutor.' : ''}
          </span>
          <Button loading={submit.isPending} disabled={answered === 0} onClick={() => submit.mutate()}>
            {submit.isPending && hasWritten ? 'Marking' : 'Check my answers'}
          </Button>
        </div>
      )}
    </div>
  )
}

function PracticeTab({ subjects, disabled, onUsed }: { subjects: Subject[]; disabled: boolean; onUsed: () => void }) {
  const queryClient = useQueryClient()
  const [form, setForm] = useState({ subjectId: null as number | null, topic: '', difficulty: 'MEDIUM', count: 5, format: 'MCQ' })
  const [openId, setOpenId] = useState<number | null>(null)

  const { data: history } = useQuery({ queryKey: ['practice-history'], queryFn: () => api<PracticeSet[]>('/api/ai/practice') })
  const { data: openSet, isLoading: loadingSet } = useQuery({
    queryKey: ['practice-set', openId],
    queryFn: () => api<PracticeSet>(`/api/ai/practice/${openId}`),
    enabled: openId !== null,
  })

  const generate = useMutation({
    mutationFn: () => api<PracticeSet>('/api/ai/practice', { method: 'POST', body: { ...form, topic: form.topic.trim() } }),
    onSuccess: (created) => {
      queryClient.setQueryData(['practice-set', created.id], created)
      setOpenId(created.id)
      onUsed()
      return queryClient.invalidateQueries({ queryKey: ['practice-history'] })
    },
  })

  return (
    <div className="grid gap-5 lg:grid-cols-[19rem_1fr]">
      <div className="space-y-5">
        <Card>
          <CardTitle>New practice set</CardTitle>
          <form
            className="space-y-3"
            onSubmit={(event) => {
              event.preventDefault()
              generate.mutate()
            }}
          >
            {generate.error && <Alert>{generate.error.message}</Alert>}
            <Field label="Subject" htmlFor="practice-subject">
              <Select id="practice-subject" value={form.subjectId ?? ''} onChange={(e) => setForm({ ...form, subjectId: e.target.value ? Number(e.target.value) : null })}>
                <option value="">Any subject</option>
                {subjects.map((subject) => (
                  <option key={subject.id} value={subject.id}>
                    {subject.name}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Topic" htmlFor="practice-topic">
              <Input id="practice-topic" required maxLength={120} value={form.topic} onChange={(e) => setForm({ ...form, topic: e.target.value })} placeholder="Binary search trees" />
            </Field>
            <div className="grid grid-cols-2 gap-3">
              <Field label="Difficulty" htmlFor="practice-difficulty">
                <Select id="practice-difficulty" value={form.difficulty} onChange={(e) => setForm({ ...form, difficulty: e.target.value })}>
                  <option value="EASY">Easy</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HARD">Hard</option>
                </Select>
              </Field>
              <Field label="Questions" htmlFor="practice-count">
                <Select id="practice-count" value={form.count} onChange={(e) => setForm({ ...form, count: Number(e.target.value) })}>
                  {[3, 5, 8, 10].map((count) => (
                    <option key={count} value={count}>
                      {count}
                    </option>
                  ))}
                </Select>
              </Field>
            </div>
            <Field label="Question type" htmlFor="practice-format">
              <Select id="practice-format" value={form.format} onChange={(e) => setForm({ ...form, format: e.target.value })}>
                <option value="MCQ">Multiple choice</option>
                <option value="SHORT">Written answers</option>
                <option value="MIXED">A mix of both</option>
              </Select>
            </Field>
            <Button type="submit" className="w-full" loading={generate.isPending} disabled={disabled || !form.topic.trim()}>
              <Sparkles className="size-4" /> {generate.isPending ? 'Writing questions' : 'Generate questions'}
            </Button>
          </form>
        </Card>

        {!!history?.length && (
          <Card className="p-3">
            <p className="px-2 pb-2 text-sm font-semibold">Earlier sets</p>
            <ul className="max-h-72 space-y-0.5 overflow-y-auto">
              {history.map((set) => (
                <li key={set.id}>
                  <button type="button" onClick={() => setOpenId(set.id)} aria-current={openId === set.id} className={cx('flex w-full items-center gap-2 rounded-lg px-2 py-2 text-left', openId === set.id ? 'bg-primary-soft' : 'hover:bg-surface-2')}>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-medium">{set.topic}</span>
                      <span className="block text-xs text-muted">
                        {set.difficulty.toLowerCase()} · {timeAgo(set.createdAt)}
                      </span>
                    </span>
                    {set.completed ? (
                      <Badge tone={set.correctCount! * 2 >= set.questionCount ? 'success' : 'warning'}>
                        {set.correctCount}/{set.questionCount}
                      </Badge>
                    ) : (
                      <Badge>Not submitted</Badge>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          </Card>
        )}
      </div>

      <div>
        {openId === null ? (
          <Card>
            <EmptyState icon={<Sparkles className="size-5" />} title="Test yourself on any topic">
              Pick a topic and a difficulty. You get multiple-choice questions, then your score with an explanation for every answer.
            </EmptyState>
          </Card>
        ) : loadingSet || !openSet ? (
          <Spinner />
        ) : (
          <PracticeRunner
            key={`${openSet.id}-${openSet.completed}`}
            set={openSet}
            onDone={(marked) => {
              queryClient.setQueryData(['practice-set', marked.id], marked)
              queryClient.invalidateQueries({ queryKey: ['practice-history'] })
              queryClient.invalidateQueries({ queryKey: ['practice-topics'] })
            }}
          />
        )}
      </div>
    </div>
  )
}

/* ---------- Page ---------- */

export function Tutor() {
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<'chat' | 'practice'>('chat')

  const { data: status } = useQuery({ queryKey: ['ai-status'], queryFn: () => api<AiStatus>('/api/ai/status') })
  const { data: subjects = [] } = useQuery({ queryKey: ['subjects'], queryFn: () => api<Subject[]>('/api/subjects') })

  const refreshStatus = () => queryClient.invalidateQueries({ queryKey: ['ai-status'] })
  const limitReached = !!status && status.usedToday >= status.dailyLimit
  const disabled = !status?.configured || limitReached

  return (
    <>
      <PageHeader
        title="AI tutor"
        subtitle="Ask doubts, get explanations, and practise with generated questions."
        action={status?.configured ? <Badge tone={limitReached ? 'warning' : 'neutral'}>{status.usedToday} of {status.dailyLimit} requests used today</Badge> : undefined}
      />

      {status && !status.configured && (
        <div className="mb-5">
          <Alert tone="warning">
            The tutor is not switched on for this server yet. The owner needs to set <code>AI_API_KEY</code> in the server's <code>.env</code> file and restart it.
          </Alert>
        </div>
      )}
      {limitReached && (
        <div className="mb-5">
          <Alert tone="warning">You have used today's AI requests. The allowance resets at midnight.</Alert>
        </div>
      )}

      <div className="mb-4 inline-flex rounded-xl border border-border bg-surface p-1" role="tablist">
        {(['chat', 'practice'] as const).map((id) => (
          <button key={id} type="button" role="tab" aria-selected={tab === id} onClick={() => setTab(id)} className={cx('rounded-lg px-4 py-1.5 text-sm font-medium transition-colors', tab === id ? 'bg-primary-soft text-primary' : 'text-muted hover:text-text')}>
            {id === 'chat' ? 'Chat' : 'Practice'}
          </button>
        ))}
      </div>

      {tab === 'chat' ? <ChatTab subjects={subjects} disabled={disabled} onUsed={refreshStatus} /> : <PracticeTab subjects={subjects} disabled={disabled} onUsed={refreshStatus} />}
    </>
  )
}
