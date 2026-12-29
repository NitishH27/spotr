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

/**
 * Two kinds of sign-in live in one app (PRD-004 Q11): owners/staff and members. Each has its own in-memory token,
 * its own refresh cookie and endpoint, and its own "session lost" handler. The path decides which one a call uses,
 * so a member page can never send a staff token or the other way round.
 */
export type Realm = 'staff' | 'member'

const tokens: Record<Realm, string | null> = { staff: null, member: null }
const refreshing: Record<Realm, Promise<Session | null> | null> = { staff: null, member: null }
const lostHandlers: Record<Realm, (() => void) | null> = { staff: null, member: null }

/** '/me…' and '/auth/member…' belong to members; everything else ('/app…', '/auth/staff…') to staff. */
export function realmOf(path: string): Realm {
  return path.startsWith('/me') || path.startsWith('/auth/member') ? 'member' : 'staff'
}

export function setAccessToken(token: string | null, realm: Realm = 'staff') {
  tokens[realm] = token
}

/** Called when a refresh fails mid-use, so the app can send the user to sign in. */
export function setOnSessionLost(listener: (() => void) | null, realm: Realm = 'staff') {
  lostHandlers[realm] = listener
}

/**
 * Swaps the refresh cookie for a new access token. Calls made while one is in flight share it,
 * because each refresh token works once: two parallel refreshes would sign the user out.
 */
export function refreshSession(realm: Realm = 'staff'): Promise<Session | null> {
  refreshing[realm] ??= fetch(`/api/auth/${realm}/refresh`, { method: 'POST', credentials: 'same-origin' })
    .then(async (res) => (res.ok ? ((await res.json()) as Session) : null))
    .catch(() => null)
    .then((session) => {
      tokens[realm] = session?.accessToken ?? null
      return session
    })
    .finally(() => {
      refreshing[realm] = null
    })
  return refreshing[realm]
}

export async function api<T>(path: string, init?: RequestInit, retry = true): Promise<T> {
  const realm = realmOf(path)
  const token = tokens[realm]
  const res = await fetch(`/api${path}`, {
    ...init,
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init?.headers,
    },
  })

  if (res.status === 401 && retry && !path.startsWith('/auth/')) {
    if (await refreshSession(realm)) return api<T>(path, init, false)
    lostHandlers[realm]?.()
  }
  if (!res.ok) throw await toApiError(res)
  return readBody<T>(res)
}

/** JSON body, or undefined when there is none (204, or e.g. a 201 with an empty body). */
export async function readBody<T>(res: Response): Promise<T> {
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

async function toApiError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as { detail?: string; errors?: Record<string, string> }
    return new ApiError(res.status, body.detail ?? "that didn't go through. try again?", body.errors)
  } catch {
    return new ApiError(res.status, "that didn't go through. try again?")
  }
}
