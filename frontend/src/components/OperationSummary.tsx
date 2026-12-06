import type { Operation } from '../api/operations'
import { formatCurrency, formatDate } from '../format'
import { useOperationPolling } from '../hooks/useOperationPolling'
import { ErrorAlert } from './ErrorAlert'

interface OperationSummaryProps {
  operation: Operation
  onOperationUpdated: (operation: Operation) => void
  onNewRequest: () => void
}

const STATUS_LABELS: Record<Operation['status'], string> = {
  REQUESTED: 'Requested',
  PENDING: 'Pending confirmation',
  CONFIRMED: 'Confirmed',
  REJECTED: 'Rejected',
  FAILED: 'Failed',
  UNCERTAIN: 'Outcome uncertain',
}

const REASON_TITLES: Partial<Record<Operation['status'], string>> = {
  REJECTED: 'Portability rejected',
  FAILED: 'Operation failed',
  UNCERTAIN: 'Outcome pending confirmation',
}

export function OperationSummary({ operation, onOperationUpdated, onNewRequest }: OperationSummaryProps) {
  const { destinationAccount: account } = operation
  const { polling, refreshing, error, refresh } = useOperationPolling(operation, onOperationUpdated)

  return (
    <section className="card">
      <div className="card-header">
        <h2>3. Portability operation</h2>
        <span className={`badge badge-status-${operation.status.toLowerCase()}`}>{STATUS_LABELS[operation.status]}</span>
      </div>

      <dl className="details">
        <dt>Protocol</dt>
        <dd>{operation.protocol ?? '—'}</dd>
        <dt>Destination account</dt>
        <dd>
          Bank {account.bankCode} · Branch {account.branch} · Account {account.accountNumber}
        </dd>
        <dt>Installments</dt>
        <dd>
          {operation.installments
            .map((i) => `${i.installmentId} (${formatDate(i.discountDate)}, ${formatCurrency(i.amount)})`)
            .join('; ')}
        </dd>
        <dt>Total</dt>
        <dd>{formatCurrency(operation.totalAmount)}</dd>
      </dl>

      {polling && (
        <p className="muted" role="status">
          Waiting for the Central de Convênios to confirm… this page checks again every 2 seconds.
        </p>
      )}
      {operation.status === 'CONFIRMED' && (
        <div className="alert alert-success" role="status">
          <strong>Portability confirmed</strong>
          <span>The Central de Convênios confirmed the portability of the selected installments.</span>
        </div>
      )}
      {operation.failureReason && (
        <div className="alert alert-error" role="alert">
          <strong>{REASON_TITLES[operation.status] ?? 'Operation failed'}</strong>
          <span>{operation.failureReason}</span>
        </div>
      )}
      <ErrorAlert error={error} />

      <div className="actions">
        {polling && (
          <button type="button" className="button-secondary" onClick={() => void refresh()} disabled={refreshing}>
            {refreshing ? 'Checking…' : 'Refresh status'}
          </button>
        )}
        <button type="button" className="button-secondary" onClick={onNewRequest}>
          New request
        </button>
      </div>
    </section>
  )
}
