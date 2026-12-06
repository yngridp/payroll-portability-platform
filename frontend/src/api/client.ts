/**
 * Error returned by the backend as an RFC 7807 ProblemDetail.
 */
export class ApiError extends Error {
  readonly status: number
  readonly title: string
  /** Extra ProblemDetail properties (e.g. operationId, installmentIds). */
  readonly properties: Record<string, unknown>

  constructor(status: number, title: string, detail: string, properties: Record<string, unknown> = {}) {
    super(detail)
    this.name = 'ApiError'
    this.status = status
    this.title = title
    this.properties = properties
  }
}

interface ProblemDetail {
  title?: string
  detail?: string
  [property: string]: unknown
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
    const { title, detail, ...properties } = (body ?? {}) as ProblemDetail
    throw new ApiError(
      response.status,
      title ?? 'Request failed',
      detail ?? `The server answered with status ${response.status}.`,
      properties,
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
