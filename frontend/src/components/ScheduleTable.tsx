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
  OPEN: 'Aberta',
  UNKNOWN: 'Indisponível',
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

  const noneAvailable = installments.length > 0 && installments.every((i) => !i.availableForPortability)

  return (
    <section className="card">
      <div className="card-header">
        <h2 className="card-title">
          <span className="step-number">2</span>Tabela de descontos
        </h2>
        <button type="button" className="button-secondary" onClick={refresh} disabled={loading}>
          {loading && <span className="spinner" aria-hidden="true" />}
          <span>Atualizar</span>
        </button>
      </div>

      {loading && (
        <div className="skeleton" role="status" aria-label="Carregando tabela de descontos">
          <div className="skeleton-row" />
          <div className="skeleton-row" />
          <div className="skeleton-row" />
        </div>
      )}
      {!loading && <ErrorAlert error={error} />}
      {!loading && !error && installments.length === 0 && (
        <p className="empty-state">Nenhuma parcela futura encontrada para o beneficiário {beneficiaryId}.</p>
      )}

      {!loading && !error && installments.length > 0 && (
        <>
          {noneAvailable && !selectionDisabled && (
            <div className="alert alert-warning" role="status" style={{ marginBottom: 'var(--s4)' }}>
              <div className="alert-body">
                <strong>Nenhuma parcela disponível</strong>
                <span>
                  Todas as parcelas deste beneficiário já estão em portabilidade. Não há parcelas disponíveis para uma
                  nova solicitação.
                </span>
              </div>
            </div>
          )}
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th className="select-col">
                    <span className="sr-only">Selecionar</span>
                  </th>
                  <th>Parcela</th>
                  <th>Acordo</th>
                  <th>Data de desconto</th>
                  <th className="numeric">Valor</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {installments.map((installment) => {
                  const selected = selectedIds.includes(installment.installmentId)
                  const reserved = installment.status === 'OPEN' && !installment.availableForPortability
                  const unavailable = !installment.availableForPortability
                  return (
                    <tr
                      key={installment.installmentId}
                      className={[selected ? 'row-selected' : '', unavailable ? 'row-unavailable' : '']
                        .join(' ')
                        .trim()}
                    >
                      <td className="select-col">
                        <input
                          type="checkbox"
                          aria-label={`Selecionar parcela ${installment.installmentId}`}
                          checked={selected}
                          disabled={selectionDisabled || !installment.availableForPortability}
                          onChange={() => toggle(installment.installmentId)}
                        />
                      </td>
                      <td>{installment.installmentId}</td>
                      <td>{installment.agreementId}</td>
                      <td>{formatDate(installment.discountDate)}</td>
                      <td className="numeric">{formatCurrency(installment.amount)}</td>
                      <td>
                        <div className="status-cell">
                          <span className={`badge badge-${installment.status.toLowerCase()}`}>
                            {STATUS_LABELS[installment.status]}
                          </span>
                          {reserved && <span className="badge badge-reserved">Em portabilidade</span>}
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          <div className="selection-bar" data-empty={selectedIds.length === 0} aria-live="polite">
            <span className="count">
              {selectedIds.length === 0
                ? 'Selecione as parcelas que deseja portar'
                : `${selectedIds.length} parcela(s) selecionada(s)`}
            </span>
            <span className="total">
              <small>Valor da portabilidade</small>
              <strong>{formatCurrency(selectedTotal)}</strong>
            </span>
          </div>
        </>
      )}
    </section>
  )
}
