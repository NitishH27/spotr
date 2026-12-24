/**
 * The one way the web app talks to the API.
 * - Adds the access token (kept only in memory, never in localStorage).
 * - On a 401, refreshes the session once (using the HttpOnly cookie) and retries.
 * - Turns error responses (ProblemDetail) into ApiError with per-field messages.
 */

export class ApiError extends Error {
  readonly status: number
  readonly errors: Record<string, string>

  constructor(status: number, detail: string, errors: Record<string, string> = {}) {
    super(detail)
    this.status = status
    this.errors = errors
  }
}

export type Session = { accessToken: string }

let accessToken: string | null = null
let refreshing: Promise<Session | null> | null = null
let onSessionLost: (() => void) | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

/** Called when a refresh fails mid-use, so the app can send the user to sign in. */
export function setOnSessionLost(listener: (() => void) | null) {
  onSessionLost = listener
}

/**
 * Swaps the refresh cookie for a new access token. Calls made while one is in flight share it,
 * because each refresh token works once: two parallel refreshes would sign the user out.
 */
export function refreshSession(): Promise<Session | null> {
  refreshing ??= fetch('/api/auth/staff/refresh', { method: 'POST', credentials: 'same-origin' })
    .then(async (res) => (res.ok ? ((await res.json()) as Session) : null))
    .catch(() => null)
    .then((session) => {
      accessToken = session?.accessToken ?? null
      return session
    })
    .finally(() => {
      refreshing = null
    })
  return refreshing
}

export async function api<T>(path: string, init?: RequestInit, retry = true): Promise<T> {
  const res = await fetch(`/api${path}`, {
    ...init,
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
      ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      ...init?.headers,
    },
  })

  if (res.status === 401 && retry && !path.startsWith('/auth/')) {
    if (await refreshSession()) return api<T>(path, init, false)
    onSessionLost?.()
  }
  if (!res.ok) throw await toApiError(res)
  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

async function toApiError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as { detail?: string; errors?: Record<string, string> }
    return new ApiError(res.status, body.detail ?? "that didn't go through. try again?", body.errors)
  } catch {
    return new ApiError(res.status, "that didn't go through. try again?")
  }
}
