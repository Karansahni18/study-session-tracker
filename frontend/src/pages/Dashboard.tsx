import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarCheck, Check, Clock, Flame, ListChecks, Megaphone, Sigma, X } from 'lucide-react'
import { PageHeader } from '../components/AppShell'
import { Badge, Card, CardTitle, EmptyState, Spinner } from '../components/ui'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { cx, dateLabel, minutesLabel, timeLabel } from '../lib/format'
import type { Announcement, Stats, Task, TopicResult } from '../lib/types'

/** @param goal when set, a meter under the figure shows how much of the target (in minutes) is done */
function StatTile({ icon: Icon, label, value, note, done, goal }: { icon: typeof Clock; label: string; value: string; note?: string; done?: number; goal?: number | null }) {
  const reached = !!goal && done !== undefined && done >= goal
  return (
    <Card className="p-4">
      <div className="flex items-center gap-2 text-sm text-muted">
        <Icon className="size-4" /> {label}
      </div>
      <p className="mt-2 text-2xl font-semibold tabular-nums">{value}</p>
      {goal && done !== undefined ? (
        <>
          <div className="mt-2 h-1.5 rounded-full bg-surface-2" role="progressbar" aria-label={`${label} goal`} aria-valuemin={0} aria-valuemax={goal} aria-valuenow={Math.min(done, goal)}>
            <div className={cx('h-1.5 rounded-full', reached ? 'bg-success' : 'bg-primary')} style={{ width: `${Math.min(100, (done / goal) * 100)}%` }} />
          </div>
          <p className="mt-1 text-xs text-muted">{reached ? `Goal of ${minutesLabel(goal)} reached` : `${minutesLabel(goal - done)} to your goal of ${minutesLabel(goal)}`}</p>
        </>
      ) : (
        note && <p className="mt-0.5 text-xs text-muted">{note}</p>
      )}
    </Card>
  )
}

/** Minutes per day for the last two weeks. One series, so one colour and no legend: the title names it. */
function DailyBars({ days }: { days: Stats['daily'] }) {
  const [active, setActive] = useState<number | null>(null)
  const [asTable, setAsTable] = useState(false)
  const max = Math.max(60, ...days.map((day) => day.minutes))
  const top = Math.ceil(max / 60) * 60
  const shown = active === null ? null : days[active]

  return (
    <div>
      <div className="mb-3 flex h-5 items-center justify-between text-sm">
        <span className="text-muted" aria-live="polite">
          {shown ? (
            <>
              <strong className="text-text">{minutesLabel(shown.minutes)}</strong> on {dateLabel(shown.date)}
            </>
          ) : (
            'Hover or focus a bar for the exact figure'
          )}
        </span>
        <button type="button" onClick={() => setAsTable((current) => !current)} className="text-xs font-medium text-primary hover:underline">
          {asTable ? 'Show chart' : 'Show as table'}
        </button>
      </div>

      {asTable ? (
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-muted">
              <th className="py-1 font-medium">Day</th>
              <th className="py-1 text-right font-medium">Studied</th>
            </tr>
          </thead>
          <tbody>
            {days.map((day) => (
              <tr key={day.date} className="border-t border-border">
                <td className="py-1">{dateLabel(day.date)}</td>
                <td className="py-1 text-right tabular-nums">{minutesLabel(day.minutes)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <div className="flex gap-2">
          <div className="flex h-44 flex-col justify-between pb-6 text-right text-xs tabular-nums text-muted" aria-hidden>
            <span>{top / 60} h</span>
            <span>{top / 120} h</span>
            <span>0</span>
          </div>
          <div className="relative flex-1">
            <div className="pointer-events-none absolute inset-x-0 top-0 h-[calc(100%-1.5rem)]" aria-hidden>
              <div className="absolute inset-x-0 top-0 border-t border-border/70" />
              <div className="absolute inset-x-0 top-1/2 border-t border-border/70" />
              <div className="absolute inset-x-0 bottom-0 border-t border-border" />
            </div>
            <ul className="relative flex h-44 items-stretch gap-0.5" onMouseLeave={() => setActive(null)}>
              {days.map((day, index) => {
                const weekday = new Date(`${day.date}T00:00:00`).toLocaleDateString(undefined, { weekday: 'narrow' })
                return (
                  <li key={day.date} className="flex min-w-0 flex-1 flex-col">
                    {/* The whole column is the hit target, not just the bar. */}
                    <button
                      type="button"
                      onMouseEnter={() => setActive(index)}
                      onFocus={() => setActive(index)}
                      onBlur={() => setActive(null)}
                      aria-label={`${dateLabel(day.date)}: ${minutesLabel(day.minutes)}`}
                      className="flex flex-1 items-end justify-center rounded-sm focus-visible:outline-offset-0"
                    >
                      <span
                        className={cx('w-full max-w-7 rounded-t transition-colors', active === index ? 'bg-primary-hover' : 'bg-primary')}
                        style={{ height: day.minutes === 0 ? 0 : `max(3px, ${(day.minutes / top) * 100}%)` }}
                      />
                    </button>
                    <span className="h-6 pt-1 text-center text-xs text-muted" aria-hidden>
                      {weekday}
                    </span>
                  </li>
                )
              })}
            </ul>
          </div>
        </div>
      )}
    </div>
  )
}

const HEAT = ['bg-heat-0', 'bg-heat-1', 'bg-heat-2', 'bg-heat-3', 'bg-heat-4']

function heatStep(minutes: number): number {
  if (minutes === 0) return 0
  if (minutes < 30) return 1
  if (minutes < 60) return 2
  if (minutes < 120) return 3
  return 4
}

/** Twelve weeks at a glance: one square per day, darker for more minutes. */
function Heatmap({ days }: { days: Stats['daily'] }) {
  // Pad the front so every column is a full Monday-to-Sunday week.
  const first = new Date(`${days[0].date}T00:00:00`)
  const lead = (first.getDay() + 6) % 7
  const cells: (Stats['daily'][number] | null)[] = [...Array<null>(lead).fill(null), ...days]

  return (
    <div>
      <div className="grid grid-flow-col grid-rows-7 justify-start gap-1" role="img" aria-label="Study activity over the last twelve weeks">
        {cells.map((day, index) =>
          day ? (
            <span key={day.date} title={`${dateLabel(day.date)}: ${minutesLabel(day.minutes)}`} className={cx('size-3.5 rounded-[3px]', HEAT[heatStep(day.minutes)])} />
          ) : (
            <span key={`pad-${index}`} className="size-3.5" />
          ),
        )}
      </div>
      <div className="mt-3 flex items-center gap-1.5 text-xs text-muted">
        None
        {HEAT.map((step) => (
          <span key={step} className={cx('size-3 rounded-[3px]', step)} />
        ))}
        2 h or more
      </div>
    </div>
  )
}

function SubjectBars({ items }: { items: Stats['bySubject'] }) {
  const max = Math.max(...items.map((item) => item.minutes))
  return (
    <ul className="space-y-3">
      {items.slice(0, 6).map((item) => (
        <li key={item.subject}>
          <div className="mb-1 flex justify-between gap-3 text-sm">
            <span className="truncate">{item.subject}</span>
            <span className="shrink-0 tabular-nums text-muted">{minutesLabel(item.minutes)}</span>
          </div>
          <div className="h-2 rounded-full bg-surface-2">
            <div className="h-2 rounded-full bg-primary" style={{ width: `${Math.max(2, (item.minutes / max) * 100)}%` }} />
          </div>
        </li>
      ))}
    </ul>
  )
}

function TodayTasks() {
  const queryClient = useQueryClient()
  const { data: tasks } = useQuery({ queryKey: ['tasks'], queryFn: () => api<Task[]>('/api/tasks') })

  const toggle = useMutation({
    mutationFn: (task: Task) => api<Task>(`/api/tasks/${task.id}/done`, { method: task.done ? 'DELETE' : 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['tasks'] }),
  })

  const today = (tasks ?? []).filter((task) => (task.autoReset ? task.scheduledToday : !task.done || task.overdue))
  const done = today.filter((task) => task.done).length

  return (
    <Card>
      <CardTitle action={<Link to="/tasks" className="text-sm font-medium text-primary hover:underline">All tasks</Link>}>
        Today's checklist {today.length > 0 && <span className="ml-1 text-sm font-normal text-muted">{done} of {today.length} done</span>}
      </CardTitle>
      {!tasks ? (
        <Spinner />
      ) : today.length === 0 ? (
        <EmptyState icon={<ListChecks className="size-5" />} title="Nothing planned for today">
          Add a daily habit or a one-off task on the <Link to="/tasks" className="text-primary hover:underline">Tasks</Link> page.
        </EmptyState>
      ) : (
        <ul className="space-y-1">
          {today.slice(0, 7).map((task) => (
            <li key={task.id}>
              <button type="button" onClick={() => toggle.mutate(task)} aria-pressed={task.done} className="flex w-full items-center gap-3 rounded-lg px-2 py-2 text-left hover:bg-surface-2">
                <span className={cx('flex size-5 shrink-0 items-center justify-center rounded-md border transition-colors', task.done ? 'animate-pop border-success bg-success text-white dark:text-[#0d1017]' : 'border-border')}>
                  {task.done && <Check className="size-3.5" />}
                </span>
                <span className={cx('min-w-0 flex-1 truncate text-sm', task.done && 'text-muted line-through')}>{task.title}</span>
                {task.overdue ? <Badge tone="warning">Overdue</Badge> : task.dueTime && !task.done ? <span className="text-xs text-muted">{timeLabel(task.dueTime)}</span> : null}
              </button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

/** Notices from the admins. Dismissing one hides it on this device only. */
function Announcements() {
  const { data } = useQuery({ queryKey: ['announcements'], queryFn: () => api<Announcement[]>('/api/announcements'), staleTime: 5 * 60_000 })
  const [dismissed, setDismissed] = useState<number[]>(() => {
    try {
      return JSON.parse(localStorage.getItem('dismissed-announcements') ?? '[]') as number[]
    } catch {
      return []
    }
  })

  const shown = (data ?? []).filter((item) => !dismissed.includes(item.id))
  if (shown.length === 0) return null

  function dismiss(id: number) {
    const next = [...dismissed, id].slice(-50)
    setDismissed(next)
    localStorage.setItem('dismissed-announcements', JSON.stringify(next))
  }

  return (
    <div className="space-y-3">
      {shown.map((item) => (
        <div key={item.id} className="flex gap-3 rounded-2xl border border-primary/30 bg-primary-soft p-4">
          <Megaphone className="mt-0.5 size-5 shrink-0 text-primary" aria-hidden />
          <div className="min-w-0 flex-1">
            <p className="font-medium">{item.title}</p>
            <p className="mt-1 whitespace-pre-wrap text-sm">{item.body}</p>
            <p className="mt-1 text-xs text-muted">{item.authorName ? `${item.authorName} · ` : ''}{dateLabel(item.createdAt)}</p>
          </div>
          <button type="button" aria-label={`Dismiss "${item.title}"`} onClick={() => dismiss(item.id)} className="h-fit rounded-md p-1 text-muted hover:text-text">
            <X className="size-4" />
          </button>
        </div>
      ))}
    </div>
  )
}

/** Practice topics with the lowest scores, from sets the user has submitted. */
function TopicsToRevisit() {
  const { data } = useQuery({ queryKey: ['practice-topics'], queryFn: () => api<TopicResult[]>('/api/ai/practice/topics') })
  if (!data || data.length === 0) return null

  return (
    <Card>
      <CardTitle action={<Link to="/tutor" className="text-sm font-medium text-primary hover:underline">Practise</Link>}>Topics to revisit</CardTitle>
      <ul className="space-y-3">
        {data.slice(0, 5).map((topic) => (
          <li key={topic.topic}>
            <div className="mb-1 flex justify-between gap-3 text-sm">
              <span className="truncate">{topic.topic}</span>
              <span className="shrink-0 tabular-nums text-muted">
                {topic.correct} of {topic.questions} right · {topic.accuracyPercent}%
              </span>
            </div>
            <div className="h-2 rounded-full bg-surface-2" role="progressbar" aria-label={`${topic.topic} accuracy`} aria-valuemin={0} aria-valuemax={100} aria-valuenow={topic.accuracyPercent}>
              <div className="h-2 rounded-full bg-primary" style={{ width: `${Math.max(2, topic.accuracyPercent)}%` }} />
            </div>
          </li>
        ))}
      </ul>
      <p className="mt-3 text-xs text-muted">Lowest practice scores first, from the sets you have submitted.</p>
    </Card>
  )
}

export function Dashboard() {
  const { user } = useAuth()
  const { data: stats, isLoading } = useQuery({ queryKey: ['stats'], queryFn: () => api<Stats>('/api/stats/summary') })
  const hour = new Date().getHours()
  const greeting = hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'

  return (
    <>
      <PageHeader title={`${greeting}, ${user?.displayName || user?.username}`} subtitle="Here is how your studying is going." />

      {isLoading || !stats ? (
        <Spinner />
      ) : (
        <div className="space-y-5">
          <Announcements />
          <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
            <StatTile icon={Clock} label="Today" value={minutesLabel(stats.minutesToday)} done={stats.minutesToday} goal={stats.dailyGoalMinutes} />
            <StatTile icon={CalendarCheck} label="This week" value={minutesLabel(stats.minutesThisWeek)} note="Since Monday" done={stats.minutesThisWeek} goal={stats.weeklyGoalMinutes} />
            <StatTile icon={Flame} label="Study streak" value={`${stats.studyStreakDays} ${stats.studyStreakDays === 1 ? 'day' : 'days'}`} note={stats.minutesToday === 0 && stats.studyStreakDays > 0 ? 'Log a session today to keep it' : undefined} />
            <StatTile icon={Sigma} label="All time" value={minutesLabel(stats.totalMinutes)} note={`${stats.totalSessions} sessions`} />
          </div>

          <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
            <Card>
              <CardTitle>Minutes studied, last 14 days</CardTitle>
              <DailyBars days={stats.daily.slice(-14)} />
            </Card>
            <TodayTasks />
          </div>

          <div className="grid gap-5 lg:grid-cols-2">
            <Card>
              <CardTitle>Activity, last 12 weeks</CardTitle>
              <Heatmap days={stats.daily} />
            </Card>
            <TopicsToRevisit />
            <Card>
              <CardTitle>Time by subject, last 30 days</CardTitle>
              {stats.bySubject.length ? (
                <SubjectBars items={stats.bySubject} />
              ) : (
                <EmptyState icon={<Clock className="size-5" />} title="No sessions in the last 30 days">
                  Log one on the <Link to="/sessions" className="text-primary hover:underline">Sessions</Link> page.
                </EmptyState>
              )}
            </Card>
          </div>
        </div>
      )}
    </>
  )
}
