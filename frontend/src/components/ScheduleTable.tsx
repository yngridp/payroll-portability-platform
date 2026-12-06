import { useEffect, useState } from 'react'
import { getSchedule, type Installment } from '../api/schedule'
import { formatCurrency, formatDate } from '../format'
import { ErrorAlert } from './ErrorAlert'

interface ScheduleTableProps {
  beneficiaryId: string
  selectedIds: string[]
  onSelectionChange: (selectedIds: string[]) => void
  /** Called after every (re)load, so the parent can drop selections that are no longer valid. */
  onInstallmentsLoaded: (installments: Installment[]) => void
  /** Locks the checkboxes while an operation is being shown. */
  selectionDisabled?: boolean
}

const STATUS_LABELS: Record<Installment['status'], string> = {
  OPEN: 'Open',
  UNKNOWN: 'Unavailable',
}

export function ScheduleTable({
  beneficiaryId,
  selectedIds,
  onSelectionChange,
  onInstallmentsLoaded,
  selectionDisabled = false,
}: ScheduleTableProps) {
  const [installments, setInstallments] = useState<Installment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  // Incrementing this value asks the effect below to fetch the schedule again.
  const [reloadCount, setReloadCount] = useState(0)

  useEffect(() => {
    let ignore = false // avoids applying a stale response if the beneficiary changes mid-request
    getSchedule(beneficiaryId)
      .then((schedule) => {
        if (!ignore) {
          setInstallments(schedule.installments)
          setError(null)
          onInstallmentsLoaded(schedule.installments)
        }
      })
      .catch((err: unknown) => {
        if (!ignore) {
          setInstallments([])
          setError(err)
          onInstallmentsLoaded([])
        }
      })
      .finally(() => {
        if (!ignore) setLoading(false)
      })
    return () => {
      ignore = true
    }
  }, [beneficiaryId, reloadCount, onInstallmentsLoaded])

  function refresh() {
    setLoading(true)
    setReloadCount((count) => count + 1)
  }

  function toggle(installmentId: string) {
    onSelectionChange(
      selectedIds.includes(installmentId)
        ? selectedIds.filter((id) => id !== installmentId)
        : [...selectedIds, installmentId],
    )
  }

  const selectedTotal = installments
    .filter((installment) => selectedIds.includes(installment.installmentId))
    .reduce((total, installment) => total + installment.amount, 0)

  return (
    <section className="card">
      <div className="card-header">
        <h2>2. Discount schedule</h2>
        <button type="button" className="button-secondary" onClick={refresh} disabled={loading}>
          Refresh
        </button>
      </div>

      {loading && <p className="muted">Loading schedule…</p>}
      {!loading && <ErrorAlert error={error} />}
      {!loading && !error && installments.length === 0 && (
        <p className="muted">No future installments found for beneficiary {beneficiaryId}.</p>
      )}

      {!loading && !error && installments.length > 0 && (
        <>
          <table className="table">
            <thead>
              <tr>
                <th aria-label="Select" />
                <th>Installment</th>
                <th>Agreement</th>
                <th>Discount date</th>
                <th className="numeric">Amount</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {installments.map((installment) => (
                <tr key={installment.installmentId}>
                  <td>
                    <input
                      type="checkbox"
                      aria-label={`Select installment ${installment.installmentId}`}
                      checked={selectedIds.includes(installment.installmentId)}
                      disabled={selectionDisabled || !installment.availableForPortability}
                      onChange={() => toggle(installment.installmentId)}
                    />
                  </td>
                  <td>{installment.installmentId}</td>
                  <td>{installment.agreementId}</td>
                  <td>{formatDate(installment.discountDate)}</td>
                  <td className="numeric">{formatCurrency(installment.amount)}</td>
                  <td>
                    <span className={`badge badge-${installment.status.toLowerCase()}`}>
                      {STATUS_LABELS[installment.status]}
                    </span>
                    {installment.status === 'OPEN' && !installment.availableForPortability && (
                      <span className="badge badge-unknown">In portability</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="selection-summary">
            {selectedIds.length} selected · Total {formatCurrency(selectedTotal)}
          </p>
        </>
      )}
    </section>
  )
}
