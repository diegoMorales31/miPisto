/**
 * Small fetch wrapper for the myXpends API.
 * - Sends the session cookie (same origin) and echoes Spring Security's XSRF-TOKEN cookie in X-XSRF-TOKEN.
 * - A 401 means the session ended: go to the sign-in page.
 * - Errors carry the server's problem-detail message, which is written for people.
 */

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

function csrfToken(): string | undefined {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : undefined
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    const token = csrfToken()
    if (token) headers['X-XSRF-TOKEN'] = token
  }

  const response = await fetch(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : JSON.stringify(body),
  })

  if (response.status === 401) {
    window.location.assign('/login')
    throw new ApiError(401, 'Your session ended. Please sign in again.')
  }
  if (!response.ok) {
    let message = `Request failed (${response.status})`
    try {
      const problem = await response.json()
      if (problem?.detail) message = problem.detail
    } catch {
      // not JSON; keep the generic message
    }
    throw new ApiError(response.status, message)
  }
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body ?? {}),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body ?? {}),
  delete: (path: string) => request<void>('DELETE', path),
}

/** Signs out through Spring Security, then shows the sign-in page. */
export async function signOut(): Promise<void> {
  const token = csrfToken()
  await fetch('/logout', {
    method: 'POST',
    credentials: 'same-origin',
    redirect: 'manual',
    headers: token ? { 'X-XSRF-TOKEN': token } : {},
  })
  window.location.assign('/login?logout')
}
