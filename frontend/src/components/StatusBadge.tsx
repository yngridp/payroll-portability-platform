import type { Operation } from '../api/operations'

const STATUS_LABELS: Record<Operation['status'], string> = {
  REQUESTED: 'Solicitada',
  PENDING: 'Aguardando confirmação',
  CONFIRMED: 'Confirmada',
  REJECTED: 'Rejeitada',
  FAILED: 'Falhou',
  UNCERTAIN: 'Resultado incerto',
}

/** Each status has an icon besides its colour, so the meaning never depends on colour alone. */
function StatusIcon({ status }: { status: Operation['status'] }) {
  const common = { width: 16, height: 16, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2.5, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const, 'aria-hidden': true }
  switch (status) {
    case 'CONFIRMED':
      return (
        <svg {...common}>
          <path d="M5 12.5l4.5 4.5L19 7.5" />
        </svg>
      )
    case 'REJECTED':
      return (
        <svg {...common}>
          <path d="M6 6l12 12M18 6L6 18" />
        </svg>
      )
    case 'FAILED':
      return (
        <svg {...common}>
          <path d="M12 3l10 18H2L12 3z" />
          <path d="M12 10v4M12 17.5v.01" />
        </svg>
      )
    case 'UNCERTAIN':
      return (
        <svg {...common}>
          <circle cx="12" cy="12" r="9" />
          <path d="M9.5 9.5a2.5 2.5 0 114 2c-.9.6-1.5 1-1.5 2M12 17v.01" />
        </svg>
      )
    default:
      return <span className="spinner" aria-hidden="true" />
  }
}

export function StatusBadge({ status }: { status: Operation['status'] }) {
  return (
    <span className={`status-badge status-${status.toLowerCase()}`}>
      <StatusIcon status={status} />
      {STATUS_LABELS[status]}
    </span>
  )
}
