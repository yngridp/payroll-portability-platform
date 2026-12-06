import { useState } from 'react'
import type { Authorization } from './api/authorizations'
import { AuthorizationForm } from './components/AuthorizationForm'

function App() {
  const [authorization, setAuthorization] = useState<Authorization | null>(null)

  return (
    <main className="app">
      <header className="app-header">
        <h1>Payroll Portability Platform</h1>
        <p>Request the portability of payroll deduction installments to a new creditor.</p>
      </header>

      <AuthorizationForm authorization={authorization} onAuthorized={setAuthorization} />
    </main>
  )
}

export default App
