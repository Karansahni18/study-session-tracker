import type { ReactNode } from 'react'
import { BellRing, BookOpenCheck, ListChecks, ShieldCheck } from 'lucide-react'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { AuthProviders } from '../../lib/types'

const HIGHLIGHTS = [
  { icon: BookOpenCheck, title: 'Track every session', text: 'Log what you studied and watch your streak grow.' },
  { icon: ListChecks, title: 'Daily checklist', text: 'Habits untick themselves every morning. One-off tasks stay done.' },
  { icon: BellRing, title: 'Reminders that respect you', text: 'A nudge when something slips, never during your quiet hours.' },
  { icon: ShieldCheck, title: 'Private by default', text: 'Your study data is yours. Admins see accounts, not content.' },
]

/** Two panels: what the product is on the left, the form on the right. On small screens only the form shows. */
export function AuthLayout({ title, subtitle, children, footer }: { title: string; subtitle?: string; children: ReactNode; footer?: ReactNode }) {
  return (
    <div className="grid min-h-full lg:grid-cols-[1.05fr_1fr]">
      <aside className="relative hidden overflow-hidden bg-[#1e1b4b] p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div aria-hidden className="absolute -left-24 -top-24 size-96 rounded-full bg-[#6366f1]/40 blur-3xl" />
        <div aria-hidden className="absolute -bottom-32 right-0 size-[28rem] rounded-full bg-[#a855f7]/25 blur-3xl" />

        <div className="relative flex items-center gap-3 text-lg font-semibold">
          <span className="flex size-9 items-center justify-center rounded-xl bg-white/15">
            <BookOpenCheck className="size-5" />
          </span>
          Study Session Tracker
        </div>

        <div className="relative space-y-8">
          <h1 className="max-w-md text-4xl font-semibold leading-tight">Study with a plan, not just good intentions.</h1>
          <ul className="space-y-5">
            {HIGHLIGHTS.map(({ icon: Icon, title: heading, text }) => (
              <li key={heading} className="flex gap-4">
                <span className="mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-lg bg-white/10">
                  <Icon className="size-4" />
                </span>
                <div>
                  <p className="font-medium">{heading}</p>
                  <p className="text-sm text-white/70">{text}</p>
                </div>
              </li>
            ))}
          </ul>
        </div>

        <p className="relative text-sm text-white/50">Built with Spring Boot and React.</p>
      </aside>

      <main className="flex items-center justify-center px-5 py-10">
        <div className="w-full max-w-sm animate-slide-up">
          <div className="mb-6 flex items-center gap-2 font-semibold lg:hidden">
            <span className="flex size-8 items-center justify-center rounded-lg bg-primary text-white">
              <BookOpenCheck className="size-4" />
            </span>
            Study Session Tracker
          </div>
          <h2 className="text-2xl font-semibold">{title}</h2>
          {subtitle && <p className="mt-1 text-sm text-muted">{subtitle}</p>}
          <div className="mt-6">{children}</div>
          {footer && <div className="mt-6 text-center text-sm text-muted">{footer}</div>}
        </div>
      </main>
    </div>
  )
}

function GoogleMark() {
  return (
    <svg viewBox="0 0 24 24" className="size-4" aria-hidden>
      <path fill="#4285F4" d="M23.5 12.3c0-.8-.1-1.6-.2-2.3H12v4.4h6.5a5.5 5.5 0 0 1-2.4 3.6v3h3.9c2.300-2.1 3.500-5.200 3.500-8.700z" />
      <path fill="#34A853" d="M12 24c3.200 0 6-1.100 8-2.900l-3.900-3c-1.100.7-2.500 1.200-4.100 1.200-3.100 0-5.800-2.100-6.700-5H1.300v3.100A12 12 0 0 0 12 24z" />
      <path fill="#FBBC05" d="M5.300 14.300a7.200 7.200 0 0 1 0-4.600V6.600H1.300a12 12 0 0 0 0 10.800l4-3.100z" />
      <path fill="#EA4335" d="M12 4.800c1.800 0 3.300.6 4.600 1.800l3.400-3.400A12 12 0 0 0 1.300 6.600l4 3.100c.9-2.900 3.600-4.900 6.700-4.900z" />
    </svg>
  )
}

function GitHubMark() {
  return (
    <svg viewBox="0 0 24 24" className="size-4" fill="currentColor" aria-hidden>
      <path d="M12 .5a11.500 11.500 0 0 0-3.600 22.400c.6.100.8-.2.8-.5v-2c-3.200.7-3.900-1.400-3.900-1.400-.5-1.300-1.300-1.700-1.300-1.700-1-.7.1-.7.1-.7 1.200.1 1.800 1.200 1.800 1.200 1 1.800 2.700 1.300 3.400 1 .1-.8.400-1.300.7-1.600-2.600-.3-5.300-1.300-5.300-5.700 0-1.300.5-2.300 1.200-3.100-.1-.3-.5-1.500.1-3.100 0 0 1-.3 3.200 1.200a11 11 0 0 1 5.800 0c2.200-1.500 3.200-1.200 3.200-1.200.6 1.600.2 2.800.1 3.100.8.800 1.200 1.900 1.200 3.100 0 4.400-2.700 5.400-5.300 5.700.4.4.8 1.100.8 2.200v3.300c0 .3.2.7.8.5A11.500 11.500 0 0 0 12 .5z" />
    </svg>
  )
}

/** Google and GitHub buttons, shown only for the providers the server has credentials for. */
export function SocialButtons() {
  const { data } = useQuery({
    queryKey: ['auth-providers'],
    queryFn: () => api<AuthProviders>('/api/auth/providers'),
    staleTime: Infinity,
  })

  if (!data || (!data.google && !data.github)) return null

  const base = 'flex h-10 w-full items-center justify-center gap-2 rounded-lg border border-border bg-surface text-sm font-medium transition-colors hover:bg-surface-2'

  return (
    <>
      <div className="space-y-2">
        {data.google && (
          <a className={base} href="/api/oauth2/authorization/google">
            <GoogleMark /> Continue with Google
          </a>
        )}
        {data.github && (
          <a className={base} href="/api/oauth2/authorization/github">
            <GitHubMark /> Continue with GitHub
          </a>
        )}
      </div>
      <div className="my-5 flex items-center gap-3 text-xs uppercase tracking-wide text-muted">
        <span className="h-px flex-1 bg-border" /> or <span className="h-px flex-1 bg-border" />
      </div>
    </>
  )
}
