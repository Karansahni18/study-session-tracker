import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Coffee, Flag, Pause, Play, RotateCcw, SkipForward } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Alert, Button, Card, CardTitle, Field, Input, Select } from '../components/ui'
import { api } from '../lib/api'
import { clock, useFocus } from '../lib/focus'
import { cx, minutesLabel } from '../lib/format'
import type { Stats, Subject } from '../lib/types'

const FOCUS_LENGTHS = [15, 25, 45, 60]
const BREAK_LENGTHS = [5, 10, 15]

/** The countdown as a ring that fills as the block passes. */
function Ring({ progress, children, onBreak }: { progress: number; children: React.ReactNode; onBreak: boolean }) {
  const radius = 120
  const circumference = 2 * Math.PI * radius
  return (
    <div className="relative mx-auto size-72">
      <svg viewBox="0 0 280 280" className="size-full -rotate-90" aria-hidden>
        <circle cx="140" cy="140" r={radius} fill="none" strokeWidth="14" className="stroke-surface-2" />
        <circle
          cx="140"
          cy="140"
          r={radius}
          fill="none"
          strokeWidth="14"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - progress)}
          className={cx('transition-[stroke-dashoffset] duration-500 ease-linear', onBreak ? 'stroke-success' : 'stroke-primary')}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">{children}</div>
    </div>
  )
}

function Choices({ label, values, selected, onSelect, disabled }: { label: string; values: number[]; selected: number; onSelect: (value: number) => void; disabled: boolean }) {
  return (
    <div>
      <p className="mb-1.5 text-sm font-medium">{label}</p>
      <div className="flex flex-wrap gap-1.5">
        {values.map((value) => (
          <button
            key={value}
            type="button"
            aria-pressed={selected === value}
            disabled={disabled}
            onClick={() => onSelect(value)}
            className={cx('h-9 rounded-lg border px-3 text-sm font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50', selected === value ? 'border-primary bg-primary-soft text-primary' : 'border-border text-muted hover:bg-surface-2')}
          >
            {value} min
          </button>
        ))}
      </div>
    </div>
  )
}

function GoalBar({ label, done, goal }: { label: string; done: number; goal: number | null }) {
  if (!goal) return null
  const reached = done >= goal
  return (
    <div>
      <div className="mb-1 flex justify-between text-sm">
        <span>{label}</span>
        <span className="tabular-nums text-muted">
          {minutesLabel(done)} of {minutesLabel(goal)}
          {reached ? ' · reached' : ''}
        </span>
      </div>
      <div className="h-2 rounded-full bg-surface-2" role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={goal} aria-valuenow={Math.min(done, goal)}>
        <div className={cx('h-2 rounded-full', reached ? 'bg-success' : 'bg-primary')} style={{ width: `${Math.min(100, (done / goal) * 100)}%` }} />
      </div>
    </div>
  )
}

export function Focus() {
  const focus = useFocus()
  const { data: subjects = [] } = useQuery({ queryKey: ['subjects'], queryFn: () => api<Subject[]>('/api/subjects') })
  const { data: stats } = useQuery({ queryKey: ['stats'], queryFn: () => api<Stats>('/api/stats/summary') })

  const idle = focus.phase === 'idle'
  const onBreak = focus.phase === 'break'
  const subjectMissing = focus.subjectId !== null && subjects.length > 0 && !subjects.some((subject) => subject.id === focus.subjectId)

  return (
    <>
      <PageHeader title="Focus timer" subtitle="Work in focused blocks with short breaks. Each finished block is logged as a study session." />

      <div className="grid gap-5 lg:grid-cols-[1.2fr_1fr]">
        <Card className="flex flex-col items-center gap-6 py-8">
          <Ring progress={focus.progress} onBreak={onBreak}>
            <p className="text-sm font-medium text-muted">{idle ? 'Ready' : onBreak ? 'Break' : focus.running ? 'Focus' : 'Paused'}</p>
            <p className="text-6xl font-semibold tabular-nums" role="timer" aria-live="off">
              {clock(focus.remaining)}
            </p>
            <p className="mt-1 text-sm text-muted">
              {focus.completed} {focus.completed === 1 ? 'block' : 'blocks'} done today
            </p>
          </Ring>

          <div className="flex flex-wrap justify-center gap-2">
            {idle && (
              <Button onClick={focus.start} className="h-11 px-6">
                <Play className="size-4" /> Start focus
              </Button>
            )}
            {!idle && focus.running && (
              <Button variant="secondary" onClick={focus.pause}>
                <Pause className="size-4" /> Pause
              </Button>
            )}
            {!idle && !focus.running && (
              <Button onClick={focus.resume}>
                <Play className="size-4" /> Resume
              </Button>
            )}
            {focus.phase === 'focus' && (
              <Button variant="secondary" onClick={focus.finishEarly}>
                <Flag className="size-4" /> Finish and log
              </Button>
            )}
            {onBreak && (
              <Button variant="secondary" onClick={focus.skipBreak}>
                <SkipForward className="size-4" /> Skip break
              </Button>
            )}
            {!idle && (
              <Button variant="ghost" onClick={() => window.confirm('Stop the timer without logging this block?') && focus.reset()}>
                <RotateCcw className="size-4" /> Stop
              </Button>
            )}
          </div>

          {onBreak && (
            <p className="flex items-center gap-2 text-sm text-muted">
              <Coffee className="size-4" /> Step away from the screen. The next block starts when you press Start.
            </p>
          )}
        </Card>

        <div className="space-y-5">
          <Card>
            <CardTitle>This block</CardTitle>
            <div className="space-y-4">
              {subjects.length === 0 ? (
                <Alert tone="warning">
                  Add a subject on the <Link to="/subjects" className="font-medium underline">Subjects</Link> page so finished blocks can be logged.
                </Alert>
              ) : (
                <Field label="Subject" htmlFor="focus-subject" hint={focus.subjectId === null ? 'Without a subject the block is timed but not logged.' : undefined}>
                  <Select id="focus-subject" value={subjectMissing ? '' : (focus.subjectId ?? '')} onChange={(e) => focus.configure({ subjectId: e.target.value ? Number(e.target.value) : null })}>
                    <option value="">No subject</option>
                    {subjects.map((subject) => (
                      <option key={subject.id} value={subject.id}>
                        {subject.name}
                      </option>
                    ))}
                  </Select>
                </Field>
              )}
              <Field label="What are you working on?" htmlFor="focus-topic">
                <Input id="focus-topic" maxLength={100} value={focus.topic} onChange={(e) => focus.configure({ topic: e.target.value })} placeholder="Graph traversal problems" />
              </Field>
              <Choices label="Focus for" values={FOCUS_LENGTHS} selected={focus.focusMinutes} disabled={!idle} onSelect={(value) => focus.configure({ focusMinutes: value })} />
              <Choices label="Then break for" values={BREAK_LENGTHS} selected={focus.breakMinutes} disabled={onBreak} onSelect={(value) => focus.configure({ breakMinutes: value })} />
            </div>
          </Card>

          <Card>
            <CardTitle action={<Link to="/settings" className="text-sm font-medium text-primary hover:underline">{stats?.dailyGoalMinutes || stats?.weeklyGoalMinutes ? 'Change' : 'Set goals'}</Link>}>Goals</CardTitle>
            {!stats ? null : stats.dailyGoalMinutes || stats.weeklyGoalMinutes ? (
              <div className="space-y-4">
                <GoalBar label="Today" done={stats.minutesToday} goal={stats.dailyGoalMinutes} />
                <GoalBar label="This week" done={stats.minutesThisWeek} goal={stats.weeklyGoalMinutes} />
              </div>
            ) : (
              <p className="text-sm text-muted">Set a daily or weekly study target in Settings to see your progress here and on the dashboard.</p>
            )}
          </Card>
        </div>
      </div>
    </>
  )
}
