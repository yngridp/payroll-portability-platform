import { useCallback, useEffect, useRef, useState } from 'react'
import type { Authorization } from './api/authorizations'
import { listOperations, type Operation } from './api/operations'
import type { Installment } from './api/schedule'
import { AuthorizationForm } from './components/AuthorizationForm'
import { OperationSummary } from './components/OperationSummary'
import { PortabilityForm } from './components/PortabilityForm'
import { ScheduleTable } from './components/ScheduleTable'
import { Stepper } from './components/Stepper'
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

  const showAside = authorization !== null && (operation !== null || selectedInstallmentIds.length > 0)

  // On narrow screens the side panel is stacked below the table: bring a new operation into view.
  const asideRef = useRef<HTMLElement>(null)
  const operationId = operation?.id
  useEffect(() => {
    if (operationId && window.matchMedia('(max-width: 859px)').matches) {
      asideRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  }, [operationId])

  return (
    <main className="app">
      <header className="app-header">
        <span className="brand-mark" aria-hidden="true">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M3 10l9-6 9 6M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18" />
          </svg>
        </span>
        <div>
          <h1>Plataforma de Portabilidade de Convênios de Desconto em Folha</h1>
          <p>Solicite a portabilidade de parcelas de consignado em folha para um novo credor.</p>
        </div>
      </header>

      <Stepper
        authorized={authorization !== null}
        hasSelection={selectedInstallmentIds.length > 0}
        hasOperation={operation !== null}
      />

      <div className={showAside ? 'layout layout-with-aside' : 'layout'}>
        <div className="layout-main">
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
        </div>

        {showAside && (
          <aside className="layout-aside" ref={asideRef}>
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
          </aside>
        )}
      </div>
    </main>
  )
}

export default App
