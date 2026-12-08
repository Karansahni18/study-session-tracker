import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from '../components/ui'
import { api } from './api'
import { todayIso } from './format'

/**
 * The focus timer. Its state lives here, above the pages, and is saved to localStorage, so the
 * timer keeps counting while you move around the app and survives a reload or a closed tab.
 * It stores the moment the current block ends rather than counting down, so it cannot drift.
 */

export type FocusPhase = 'idle' | 'focus' | 'break'

interface FocusState {
  phase: FocusPhase
  running: boolean
  /** While running: the time (epoch ms) the current block ends. */
  endsAt: number | null
  /** While paused or idle: how much of the block is left. */
  remainingMs: number
  focusMinutes: number
  breakMinutes: number
  subjectId: number | null
  topic: string
  /** Focus blocks finished on `countedOn`. */
  completed: number
  countedOn: string
}

interface FocusContextValue extends FocusState {
  /** Milliseconds left in the current block, updated twice a second while running. */
  remaining: number
  /** 0 to 1: how much of the current block has passed. */
  progress: number
  start: () => void
  pause: () => void
  resume: () => void
  reset: () => void
  /** Ends a focus block now and logs the minutes actually spent. */
  finishEarly: () => void
  skipBreak: () => void
  configure: (change: Partial<Pick<FocusState, 'focusMinutes' | 'breakMinutes' | 'subjectId' | 'topic'>>) => void
}

const STORAGE_KEY = 'focus-timer'
const MINUTE = 60_000

function initialState(): FocusState {
  const fallback: FocusState = { phase: 'idle', running: false, endsAt: null, remainingMs: 25 * MINUTE, focusMinutes: 25, breakMinutes: 5, subjectId: null, topic: '', completed: 0, countedOn: todayIso() }
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as Partial<FocusState> | null
    const state = saved ? { ...fallback, ...saved } : fallback
    return state.countedOn === todayIso() ? state : { ...state, completed: 0, countedOn: todayIso() }
  } catch {
    return fallback
  }
}

const FocusContext = createContext<FocusContextValue | null>(null)

/** A short, soft two-note chime. Browsers allow it because the timer was started with a click. */
function chime(audio: AudioContext | null) {
  if (!audio) return
  try {
    ;[660, 880].forEach((frequency, index) => {
      const oscillator = audio.createOscillator()
      const gain = audio.createGain()
      oscillator.frequency.value = frequency
      oscillator.connect(gain)
      gain.connect(audio.destination)
      const startAt = audio.currentTime + index * 0.22
      gain.gain.setValueAtTime(0.0001, startAt)
      gain.gain.exponentialRampToValueAtTime(0.2, startAt + 0.03)
      gain.gain.exponentialRampToValueAtTime(0.0001, startAt + 0.5)
      oscillator.start(startAt)
      oscillator.stop(startAt + 0.55)
    })
  } catch {
    /* sound is a nicety, never a reason to fail */
  }
}

function notify(title: string, body: string) {
  if ('Notification' in window && Notification.permission === 'granted' && document.hidden) {
    new Notification(title, { body })
  }
}

export function FocusProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [state, setState] = useState<FocusState>(initialState)
  const [now, setNow] = useState(() => Date.now())
  const audio = useRef<AudioContext | null>(null)
  /** The block end that has already been handled, so finishing is never processed twice. */
  const handledEnd = useRef<number | null>(null)

  useEffect(() => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
  }, [state])

  useEffect(() => {
    if (!state.running) return
    const timer = setInterval(() => setNow(Date.now()), 500)
    return () => clearInterval(timer)
  }, [state.running])

  const logSession = useCallback(
    async (minutes: number, subjectId: number | null, topic: string) => {
      if (minutes < 1) return
      if (subjectId === null) {
        toast.error('That focus block was not logged because no subject was chosen.')
        return
      }
      try {
        await api('/api/sessions', { method: 'POST', body: { topic: topic.trim() || 'Focus session', durationMinutes: minutes, sessionDate: todayIso(), subjectId } })
        toast.success(`Logged ${minutes} minutes of study.`)
        queryClient.invalidateQueries({ queryKey: ['sessions'] })
        queryClient.invalidateQueries({ queryKey: ['stats'] })
      } catch (failure) {
        toast.error(failure instanceof Error ? `Could not log the session: ${failure.message}` : 'Could not log the session.')
      }
    },
    [queryClient],
  )

  // A block has run out: log the focus time and move on to the break (or back to idle).
  useEffect(() => {
    if (!state.running || state.endsAt === null || now < state.endsAt || handledEnd.current === state.endsAt) return
    handledEnd.current = state.endsAt
    chime(audio.current)

    if (state.phase === 'focus') {
      void logSession(state.focusMinutes, state.subjectId, state.topic)
      notify('Focus block finished', `Time for a ${state.breakMinutes}-minute break.`)
      const today = todayIso()
      setState((current) => ({
        ...current,
        phase: 'break',
        running: true,
        endsAt: Date.now() + current.breakMinutes * MINUTE,
        remainingMs: current.breakMinutes * MINUTE,
        completed: (current.countedOn === today ? current.completed : 0) + 1,
        countedOn: today,
      }))
    } else {
      notify('Break over', 'Ready for the next focus block?')
      setState((current) => ({ ...current, phase: 'idle', running: false, endsAt: null, remainingMs: current.focusMinutes * MINUTE }))
    }
  }, [now, state, logSession])

  // Show the countdown in the browser tab while a block is running.
  const remaining = state.running && state.endsAt !== null ? Math.max(0, state.endsAt - now) : state.remainingMs
  useEffect(() => {
    if (state.phase === 'idle') return
    const original = 'Study Session Tracker'
    document.title = `${clock(remaining)} · ${state.phase === 'focus' ? 'Focus' : 'Break'}`
    return () => {
      document.title = original
    }
  }, [remaining, state.phase])

  const value = useMemo<FocusContextValue>(() => {
    const total = (state.phase === 'break' ? state.breakMinutes : state.focusMinutes) * MINUTE

    return {
      ...state,
      remaining,
      progress: state.phase === 'idle' ? 0 : Math.min(1, 1 - remaining / total),
      start: () => {
        // Created on the click, which is what lets the browser play the chime later.
        audio.current ??= typeof AudioContext === 'undefined' ? null : new AudioContext()
        if ('Notification' in window && Notification.permission === 'default') void Notification.requestPermission()
        setNow(Date.now())
        setState((current) => ({ ...current, phase: 'focus', running: true, endsAt: Date.now() + current.focusMinutes * MINUTE, remainingMs: current.focusMinutes * MINUTE }))
      },
      pause: () => setState((current) => (current.running && current.endsAt !== null ? { ...current, running: false, remainingMs: Math.max(0, current.endsAt - Date.now()), endsAt: null } : current)),
      resume: () => {
        setNow(Date.now())
        setState((current) => (current.phase !== 'idle' && !current.running ? { ...current, running: true, endsAt: Date.now() + current.remainingMs } : current))
      },
      reset: () => setState((current) => ({ ...current, phase: 'idle', running: false, endsAt: null, remainingMs: current.focusMinutes * MINUTE })),
      finishEarly: () => {
        if (state.phase !== 'focus') return
        const spent = Math.floor((state.focusMinutes * MINUTE - remaining) / MINUTE)
        if (spent >= 1) void logSession(spent, state.subjectId, state.topic)
        else toast.error('Less than a minute had passed, so nothing was logged.')
        setState((current) => ({ ...current, phase: 'idle', running: false, endsAt: null, remainingMs: current.focusMinutes * MINUTE }))
      },
      skipBreak: () => setState((current) => (current.phase === 'break' ? { ...current, phase: 'idle', running: false, endsAt: null, remainingMs: current.focusMinutes * MINUTE } : current)),
      configure: (change) =>
        setState((current) => {
          const next = { ...current, ...change }
          // Changing the length only resets the clock while nothing is in progress.
          return current.phase === 'idle' ? { ...next, remainingMs: next.focusMinutes * MINUTE } : next
        }),
    }
  }, [state, remaining, logSession])

  return <FocusContext.Provider value={value}>{children}</FocusContext.Provider>
}

export function useFocus(): FocusContextValue {
  const context = useContext(FocusContext)
  if (!context) throw new Error('useFocus must be used inside <FocusProvider>')
  return context
}

/** 90061000 ms -> "25:01", or "1:05:01" from an hour up. */
export function clock(ms: number): string {
  const seconds = Math.ceil(ms / 1000)
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  const rest = String(seconds % 60).padStart(2, '0')
  return hours > 0 ? `${hours}:${String(minutes).padStart(2, '0')}:${rest}` : `${minutes}:${rest}`
}
