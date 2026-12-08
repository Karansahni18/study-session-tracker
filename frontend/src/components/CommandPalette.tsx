import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Clock, Code2, LayoutDashboard, ListChecks, LogOut, Moon, Play, Search, Settings, Shield, Sparkles, Tags, Timer, type LucideIcon } from 'lucide-react'
import { isAdmin, useAuth } from '../lib/auth'
import { useFocus } from '../lib/focus'
import { cx } from '../lib/format'

interface Command {
  label: string
  hint?: string
  icon: LucideIcon
  run: () => void
}

/**
 * A quick switcher opened with Ctrl+K (Cmd+K on a Mac): type a few letters, press Enter.
 * Arrow keys move through the list and Escape closes it.
 */
export function CommandPalette() {
  const navigate = useNavigate()
  const { user, logout } = useAuth()
  const focus = useFocus()
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [active, setActive] = useState(0)
  const dialog = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setOpen((current) => !current)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  useEffect(() => {
    const element = dialog.current
    if (!element) return
    if (open && !element.open) {
      setQuery('')
      setActive(0)
      element.showModal()
    }
    if (!open && element.open) element.close()
  }, [open])

  const commands = useMemo<Command[]>(() => {
    const go = (to: string) => () => navigate(to)
    const list: Command[] = [
      { label: 'Dashboard', hint: 'Go to', icon: LayoutDashboard, run: go('/') },
      { label: 'Tasks', hint: 'Go to', icon: ListChecks, run: go('/tasks') },
      { label: 'Focus timer', hint: 'Go to', icon: Timer, run: go('/focus') },
      { label: 'AI tutor', hint: 'Go to', icon: Sparkles, run: go('/tutor') },
      { label: 'Study sessions', hint: 'Go to', icon: Clock, run: go('/sessions') },
      { label: 'Subjects', hint: 'Go to', icon: Tags, run: go('/subjects') },
      { label: 'Settings', hint: 'Go to', icon: Settings, run: go('/settings') },
    ]
    if (user?.userType === 'DEVELOPER') list.splice(4, 0, { label: 'Code Lab', hint: 'Go to', icon: Code2, run: go('/code') })
    if (isAdmin(user)) list.push({ label: 'Admin', hint: 'Go to', icon: Shield, run: go('/admin') })

    if (focus.phase === 'idle') {
      list.push({
        label: `Start a ${focus.focusMinutes}-minute focus block`,
        hint: 'Action',
        icon: Play,
        run: () => {
          focus.start()
          navigate('/focus')
        },
      })
    }
    list.push({
      label: 'Switch between light and dark',
      hint: 'Action',
      icon: Moon,
      run: () => {
        const dark = !document.documentElement.classList.contains('dark')
        document.documentElement.classList.toggle('dark', dark)
        localStorage.setItem('theme', dark ? 'dark' : 'light')
      },
    })
    list.push({ label: 'Sign out', hint: 'Action', icon: LogOut, run: () => void logout().then(() => navigate('/login', { replace: true })) })
    return list
  }, [navigate, user, focus, logout])

  const words = query.toLowerCase().split(/\s+/).filter(Boolean)
  const matches = commands.filter((command) => words.every((word) => command.label.toLowerCase().includes(word)))
  const selected = Math.min(active, Math.max(0, matches.length - 1))

  function choose(command: Command | undefined) {
    if (!command) return
    setOpen(false)
    command.run()
  }

  return (
    <dialog
      ref={dialog}
      onClose={() => setOpen(false)}
      onClick={(event) => event.target === dialog.current && setOpen(false)}
      className="m-auto mt-[12vh] w-[min(92vw,32rem)] rounded-2xl border border-border bg-surface p-0 text-text shadow-xl backdrop:bg-black/50 open:animate-slide-up"
    >
      {open && (
        <div>
          <div className="flex items-center gap-2 border-b border-border px-4">
            <Search className="size-4 text-muted" aria-hidden />
            <input
              autoFocus
              role="combobox"
              aria-expanded
              aria-controls="command-list"
              aria-label="Search pages and actions"
              placeholder="Where to? Type a page or an action"
              value={query}
              onChange={(event) => {
                setQuery(event.target.value)
                setActive(0)
              }}
              onKeyDown={(event) => {
                if (event.key === 'ArrowDown') {
                  event.preventDefault()
                  setActive((selected + 1) % Math.max(1, matches.length))
                } else if (event.key === 'ArrowUp') {
                  event.preventDefault()
                  setActive((selected - 1 + matches.length) % Math.max(1, matches.length))
                } else if (event.key === 'Enter') {
                  event.preventDefault()
                  choose(matches[selected])
                }
              }}
              className="h-12 flex-1 bg-transparent text-sm outline-none placeholder:text-muted"
            />
            <kbd className="rounded border border-border px-1.5 py-0.5 text-[10px] text-muted">Esc</kbd>
          </div>
          <ul id="command-list" role="listbox" className="max-h-80 overflow-y-auto p-2">
            {matches.length === 0 && <li className="px-3 py-6 text-center text-sm text-muted">Nothing matches "{query}".</li>}
            {matches.map((command, index) => (
              <li key={command.label} role="option" aria-selected={index === selected}>
                <button
                  type="button"
                  onClick={() => choose(command)}
                  onMouseEnter={() => setActive(index)}
                  className={cx('flex w-full items-center gap-3 rounded-lg px-3 py-2 text-left text-sm', index === selected ? 'bg-primary-soft text-primary' : 'text-text')}
                >
                  <command.icon className="size-4 shrink-0" />
                  <span className="flex-1">{command.label}</span>
                  <span className="text-xs text-muted">{command.hint}</span>
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </dialog>
  )
}
