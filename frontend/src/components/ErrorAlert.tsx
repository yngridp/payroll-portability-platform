import { ApiError } from '../api/client'
import { translateMessage, translateTitle } from '../errorMessages'

interface ErrorAlertProps {
  error: unknown
}

export function ErrorAlert({ error }: ErrorAlertProps) {
  if (!error) return null

  const title = error instanceof ApiError ? translateTitle(error.title) : 'Erro inesperado'
  const message = error instanceof Error ? translateMessage(error.message) : 'Algo deu errado. Tente novamente.'

  return (
    <div className="alert alert-error" role="alert">
      <svg className="alert-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
        <circle cx="12" cy="12" r="9" />
        <path d="M12 7.5v5M12 16v.01" />
      </svg>
      <div className="alert-body">
        <strong>{title}</strong>
        <span>{message}</span>
      </div>
    </div>
  )
}
