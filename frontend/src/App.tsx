import { useCallback, useState } from 'react'
import type { Authorization } from './api/authorizations'
import { listOperations, type Operation } from './api/operations'
import type { Installment } from './api/schedule'
import { AuthorizationForm } from './components/AuthorizationForm'
import { OperationSummary } from './components/OperationSummary'
import { PortabilityForm } from './components/PortabilityForm'
import { ScheduleTable } from './components/ScheduleTable'
import { pickOperationToRestore } from './restoreOperation'

function App() {
  const [authorization, setAuthorization] = useState<Authorization | null>(null)
  const [selectedInstallmentIds, setSelectedInstallmentIds] = useState<string[]>([])
  const [operation, setOperation] = useState<Operation | null>(null)
  // Changing this value remounts the schedule, forcing a fresh load (e.g. after a portability request).
  const [scheduleVersion, setScheduleVersion] = useState(0)

  function handleAuthorized(newAuthorization: Authorization) {
    // A different beneficiary never inherits the previous selection or operation.
    setSelectedInstallmentIds([])
    setOperation(null)
    setAuthorization(newAuthorization)
    void restoreOperation(newAuthorization.beneficiaryId)
  }

  // After a reload the card is gone, but the operations are still stored: load them again (read-only).
  // A failure here is not shown: the schedule still marks reserved installments as "In portability".
  async function restoreOperation(beneficiaryId: string) {
    try {
      const restored = pickOperationToRestore(await listOperations(beneficiaryId))
      // Do not replace an operation the user has already created in the meantime.
      if (restored) setOperation((current) => current ?? restored)
    } catch {
      // intentionally ignored, see above
    }
  }

  // Keeps only selections that still exist and are still eligible after a (re)load of the schedule.
  const handleInstallmentsLoaded = useCallback((installments: Installment[]) => {
    const eligibleIds = new Set(
      installments.filter((installment) => installment.availableForPortability).map((i) => i.installmentId),
    )
    setSelectedInstallmentIds((selected) => selected.filter((id) => eligibleIds.has(id)))
  }, [])

  function handleOperationCreated(created: Operation) {
    setOperation(created)
    setSelectedInstallmentIds([])
    setScheduleVersion((version) => version + 1) // ported installments are no longer available
  }

  function handleOperationUpdated(updated: Operation) {
    if (operation?.id !== updated.id) return // the user already moved on to another request
    setOperation(updated)
    // A rejected or failed operation releases its installments: reload the schedule to show them again.
    if (updated.status !== operation.status && (updated.status === 'REJECTED' || updated.status === 'FAILED')) {
      setScheduleVersion((version) => version + 1)
    }
  }

  function handleNewRequest() {
    setOperation(null)
    setScheduleVersion((version) => version + 1)
  }

  return (
    <main className="app">
      <header className="app-header">
        <h1>Payroll Portability Platform</h1>
        <p>Request the portability of payroll deduction installments to a new creditor.</p>
      </header>

      <AuthorizationForm authorization={authorization} onAuthorized={handleAuthorized} />

      {authorization && (
        <ScheduleTable
          key={`${authorization.beneficiaryId}-${scheduleVersion}`}
          beneficiaryId={authorization.beneficiaryId}
          selectedIds={selectedInstallmentIds}
          onSelectionChange={setSelectedInstallmentIds}
          onInstallmentsLoaded={handleInstallmentsLoaded}
          selectionDisabled={operation !== null}
        />
      )}

      {authorization && operation && (
        <OperationSummary
          operation={operation}
          onOperationUpdated={handleOperationUpdated}
          onNewRequest={handleNewRequest}
        />
      )}

      {authorization && !operation && selectedInstallmentIds.length > 0 && (
        <PortabilityForm
          beneficiaryId={authorization.beneficiaryId}
          selectedIds={selectedInstallmentIds}
          onOperationCreated={handleOperationCreated}
        />
      )}
    </main>
  )
}

export default App
