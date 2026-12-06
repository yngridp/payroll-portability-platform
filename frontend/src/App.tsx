import { useCallback, useState } from 'react'
import type { Authorization } from './api/authorizations'
import type { Installment } from './api/schedule'
import { AuthorizationForm } from './components/AuthorizationForm'
import { ScheduleTable } from './components/ScheduleTable'

function App() {
  const [authorization, setAuthorization] = useState<Authorization | null>(null)
  const [selectedInstallmentIds, setSelectedInstallmentIds] = useState<string[]>([])

  function handleAuthorized(newAuthorization: Authorization) {
    // A different beneficiary never inherits the previous selection.
    setSelectedInstallmentIds([])
    setAuthorization(newAuthorization)
  }

  // Keeps only selections that still exist and are still eligible after a (re)load of the schedule.
  const handleInstallmentsLoaded = useCallback((installments: Installment[]) => {
    const eligibleIds = new Set(
      installments.filter((installment) => installment.availableForPortability).map((i) => i.installmentId),
    )
    setSelectedInstallmentIds((selected) => selected.filter((id) => eligibleIds.has(id)))
  }, [])

  return (
    <main className="app">
      <header className="app-header">
        <h1>Payroll Portability Platform</h1>
        <p>Request the portability of payroll deduction installments to a new creditor.</p>
      </header>

      <AuthorizationForm authorization={authorization} onAuthorized={handleAuthorized} />

      {authorization && (
        <ScheduleTable
          key={authorization.beneficiaryId}
          beneficiaryId={authorization.beneficiaryId}
          selectedIds={selectedInstallmentIds}
          onSelectionChange={setSelectedInstallmentIds}
          onInstallmentsLoaded={handleInstallmentsLoaded}
        />
      )}
    </main>
  )
}

export default App
