/**
 * Error returned by the backend as an RFC 7807 ProblemDetail.
 */
export class ApiError extends Error {
  readonly status: number
  readonly title: string

  constructor(status: number, title: string, detail: string) {
    super(detail)
    this.name = 'ApiError'
    this.status = status
    this.title = title
  }
}

interface ProblemDetail {
  title?: string
  detail?: string
}

/**
 * Small wrapper around fetch: sends/receives JSON and turns non-2xx responses
 * (or a backend that cannot be reached) into an ApiError with a readable message.
 */
export async function apiRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, {
      ...init,
      headers: { 'Content-Type': 'application/json', ...init.headers },
    })
  } catch {
    throw new ApiError(0, 'Connection error', 'Could not reach the server. Check that the backend is running.')
  }

  const body = parseJson(await response.text())

  if (!response.ok) {
    const problem = (body ?? {}) as ProblemDetail
    throw new ApiError(
      response.status,
      problem.title ?? 'Request failed',
      problem.detail ?? `The server answered with status ${response.status}.`,
    )
  }
  return body as T
}

function parseJson(text: string): unknown {
  if (!text) return undefined
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}
