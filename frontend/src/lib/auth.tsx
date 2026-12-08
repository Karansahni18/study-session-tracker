import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { acceptSession, api, clearSession, onSessionChange, refreshSession } from './api'
import type { AuthResponse, User } from './types'

interface AuthContextValue {
  /** 'loading' while the first silent sign-in is in progress. */
  status: 'loading' | 'signedIn' | 'signedOut'
  user: User | null
  /** Resolves to the user, or to a challenge when the account also needs a two-factor code. */
  login: (identifier: string, password: string) => Promise<SignInStep>
  completeTwoFactor: (challenge: string, code: string) => Promise<User>
  loginWithPhone: (phone: string, code: string) => Promise<SignInStep>
  register: (input: { username: string; email: string; password: string; displayName?: string }) => Promise<User>
  logout: () => Promise<void>
  /** Replace the cached profile after it was changed. */
  setUser: (user: User) => void
  reload: () => Promise<User | null>
}

export type SignInStep = { user: User; challenge?: undefined } | { challenge: string; user?: undefined }

function toStep(response: AuthResponse): SignInStep {
  return response.twoFactorRequired && response.challenge ? { challenge: response.challenge } : { user: acceptSession(response) }
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [user, setUserState] = useState<User | null>(null)
  const [status, setStatus] = useState<AuthContextValue['status']>('loading')

  useEffect(() => {
    const unsubscribe = onSessionChange((next) => {
      setUserState(next)
      setStatus(next ? 'signedIn' : 'signedOut')
    })
    // On page load there is no access token yet; the refresh cookie (if any) gets us one.
    refreshSession().then((restored) => {
      if (!restored) setStatus('signedOut')
    })
    return unsubscribe
  }, [])

  const login = useCallback(async (identifier: string, password: string) => {
    return toStep(await api<AuthResponse>('/api/auth/login', { method: 'POST', body: { identifier, password } }))
  }, [])

  const completeTwoFactor = useCallback(async (challenge: string, code: string) => {
    return acceptSession(await api<AuthResponse>('/api/auth/2fa', { method: 'POST', body: { challenge, code } }))
  }, [])

  const loginWithPhone = useCallback(async (phone: string, code: string) => {
    return toStep(await api<AuthResponse>('/api/auth/phone/verify', { method: 'POST', body: { phone, code } }))
  }, [])

  const register = useCallback<AuthContextValue['register']>(async (input) => {
    const response = await api<AuthResponse>('/api/auth/register', { method: 'POST', body: input })
    return acceptSession(response)
  }, [])

  const logout = useCallback(async () => {
    try {
      await api<void>('/api/auth/logout', { method: 'POST' })
    } finally {
      clearSession()
      queryClient.clear()
    }
  }, [queryClient])

  const reload = useCallback(async () => {
    const fresh = await api<User>('/api/account/me')
    setUserState(fresh)
    return fresh
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({ status, user, login, completeTwoFactor, loginWithPhone, register, logout, setUser: setUserState, reload }),
    [status, user, login, completeTwoFactor, loginWithPhone, register, logout, reload],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside <AuthProvider>')
  return context
}

export function isAdmin(user: User | null): boolean {
  return user?.role === 'ADMIN' || user?.role === 'SUPER_ADMIN'
}
