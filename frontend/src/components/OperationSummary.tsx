import type { Operation } from '../api/operations'
import { formatCurrency, formatDate } from '../format'

interface OperationSummaryProps {
  operation: Operation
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

export function OperationSummary({ operation, onNewRequest }: OperationSummaryProps) {
  const { destinationAccount: account } = operation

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

      {operation.failureReason && (
        <div className="alert alert-error" role="alert">
          <strong>{operation.status === 'UNCERTAIN' ? 'Outcome pending confirmation' : 'Operation failed'}</strong>
          <span>{operation.failureReason}</span>
        </div>
      )}

      <button type="button" className="button-secondary" onClick={onNewRequest}>
        New request
      </button>
    </section>
  )
}
