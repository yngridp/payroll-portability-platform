import { useCallback, useState } from 'react'
import type { Authorization } from './api/authorizations'
import type { Operation } from './api/operations'
import type { Installment } from './api/schedule'
import { AuthorizationForm } from './components/AuthorizationForm'
import { OperationSummary } from './components/OperationSummary'
import { PortabilityForm } from './components/PortabilityForm'
import { ScheduleTable } from './components/ScheduleTable'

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
