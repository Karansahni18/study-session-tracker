import type { AuthResponse, User } from './types'

/** An error response from the API, with the message the server meant for the user. */
export class ApiError extends Error {
  status: number
  /** Per-field messages when the request failed validation. */
  fields: Record<string, string>

  constructor(status: number, message: string, fields: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.fields = fields
  }
}

// The access token lives only in this module's memory: it is gone on reload and unreachable
// from other scripts' storage reads. The long-lived refresh token is an httpOnly cookie that
// JavaScript cannot see at all.
let accessToken: string | null = null
let refreshInFlight: Promise<User | null> | null = null

type SessionListener = (user: User | null) => void
const listeners = new Set<SessionListener>()

/** The auth provider subscribes here to learn when the session starts, changes or ends. */
export function onSessionChange(listener: SessionListener): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function acceptSession(response: AuthResponse): User {
  if (!response.token || !response.user) throw new ApiError(401, 'Sign-in is not complete yet.')
  const user = response.user
  accessToken = response.token
  listeners.forEach((listener) => listener(user))
  return user
}

export function clearSession() {
  accessToken = null
  listeners.forEach((listener) => listener(null))
}

async function parseError(response: Response): Promise<ApiError> {
  let body: unknown = null
  try {
    body = await response.json()
  } catch {
    /* no JSON body */
  }
  if (body && typeof body === 'object') {
    const record = body as Record<string, unknown>
    if (typeof record.message === 'string') {
      return new ApiError(response.status, record.message)
    }
    // Validation failures come back as { field: message }.
    const fields: Record<string, string> = {}
    for (const [key, value] of Object.entries(record)) {
      if (typeof value === 'string') fields[key] = value
    }
    const first = Object.values(fields)[0]
    if (first) return new ApiError(response.status, first, fields)
  }
  return new ApiError(response.status, response.status === 429 ? 'Too many attempts. Please wait a moment.' : 'Something went wrong. Please try again.')
}

async function callRefresh(): Promise<Response> {
  return fetch('/api/auth/refresh', { method: 'POST', credentials: 'include' })
}

/**
 * Exchanges the refresh cookie for a new access token. Calls made at the same time share one
 * request. If another tab refreshed a moment earlier the first attempt is refused, so it is
 * retried once: by then the browser holds the cookie that tab received.
 */
export function refreshSession(): Promise<User | null> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        let response = await callRefresh()
        if (response.status === 401) {
          await new Promise((resolve) => setTimeout(resolve, 400))
          response = await callRefresh()
        }
        if (!response.ok) {
          clearSession()
          return null
        }
        return acceptSession((await response.json()) as AuthResponse)
      } catch {
        return null
      } finally {
        refreshInFlight = null
      }
    })()
  }
  return refreshInFlight
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  query?: Record<string, string | number | undefined | null>
}

function send(path: string, options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`

  let url = path
  if (options.query) {
    const params = new URLSearchParams()
    for (const [key, value] of Object.entries(options.query)) {
      if (value !== undefined && value !== null && value !== '') params.set(key, String(value))
    }
    const text = params.toString()
    if (text) url += `?${text}`
  }

  return fetch(url, {
    method: options.method ?? 'GET',
    headers,
    credentials: 'include',
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })
}

/** Calls the API. When the access token has expired it is renewed and the call repeated once. */
export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  let response = await send(path, options)

  if (response.status === 401 && !path.startsWith('/api/auth/')) {
    const user = await refreshSession()
    if (user) response = await send(path, options)
  }

  if (!response.ok) throw await parseError(response)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

interface StreamHandlers {
  /** The next piece of the reply. */
  onText: (text: string) => void
}

/**
 * POSTs to an endpoint that answers with server-sent events and feeds each piece of text to
 * the handler. EventSource cannot be used here: it cannot POST or send the Authorization header.
 * Resolves when the stream ends; rejects with ApiError if the server reports a problem.
 */
export async function streamApi(path: string, body: unknown, handlers: StreamHandlers, signal?: AbortSignal): Promise<void> {
  const open = () =>
    fetch(path, {
      method: 'POST',
      credentials: 'include',
      signal,
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream, application/json',
        ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      },
      body: JSON.stringify(body),
    })

  let response = await open()
  if (response.status === 401 && (await refreshSession())) response = await open()
  if (!response.ok || !response.body) throw await parseError(response)

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''

  for (;;) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    // Events are separated by a blank line; keep any unfinished tail for the next chunk.
    let boundary = buffer.indexOf('\n\n')
    while (boundary !== -1) {
      const block = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      boundary = buffer.indexOf('\n\n')

      const event = /^event: (.+)$/m.exec(block)?.[1]
      const data = /^data: (.+)$/m.exec(block)?.[1]
      if (!event || !data) continue

      const payload = JSON.parse(data) as { text?: string; message?: string }
      if (event === 'delta' && payload.text) handlers.onText(payload.text)
      if (event === 'error') throw new ApiError(503, payload.message ?? 'The AI tutor ran into a problem.')
    }
  }
}
