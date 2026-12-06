import { ApiError } from '../api/client'

interface ErrorAlertProps {
  error: unknown
}

export function ErrorAlert({ error }: ErrorAlertProps) {
  if (!error) return null

  const title = error instanceof ApiError ? error.title : 'Unexpected error'
  const message = error instanceof Error ? error.message : 'Something went wrong. Please try again.'

  return (
    <div className="alert alert-error" role="alert">
      <strong>{title}</strong>
      <span>{message}</span>
    </div>
  )
}
