import { useState, type FormEvent } from 'react'
import { createAuthorization, getAuthorization, type Authorization } from '../api/authorizations'
import { ErrorAlert } from './ErrorAlert'

interface AuthorizationFormProps {
  authorization: Authorization | null
  onAuthorized: (authorization: Authorization) => void
}

export function AuthorizationForm({ authorization, onAuthorized }: AuthorizationFormProps) {
  const [beneficiaryId, setBeneficiaryId] = useState('')
  const [consent, setConsent] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<unknown>(null)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    try {
      onAuthorized(await createAuthorization(beneficiaryId.trim()))
    } catch (err) {
      setError(err)
    } finally {
      setSubmitting(false)
    }
  }

  /** Returning beneficiary: continues with the stored authorization. No consent and no call to the Central. */
  async function handleContinue() {
    setSubmitting(true)
    setError(null)
    try {
      onAuthorized(await getAuthorization(beneficiaryId.trim()))
    } catch (err) {
      setError(err)
    } finally {
      setSubmitting(false)
    }
  }

  if (authorization) {
    return (
      <section className="card">
        <h2>1. Beneficiary authorization</h2>
        <div className="alert alert-success">
          <strong>Beneficiary {authorization.beneficiaryId} authorized</strong>
          <span>Central authorization id: {authorization.centralAuthorizationId}</span>
        </div>
      </section>
    )
  }

  return (
    <section className="card">
      <h2>1. Beneficiary authorization</h2>
      <form className="form" onSubmit={handleSubmit}>
        <label className="field">
          <span>Beneficiary ID</span>
          <input
            value={beneficiaryId}
            onChange={(event) => setBeneficiaryId(event.target.value)}
            placeholder="e.g. BEN001"
            maxLength={50}
            required
          />
          <small>Test IDs: BEN001 (confirmed), BEN002 (rejected), BEN_ERRO (Central error)</small>
        </label>
        <p className="muted">
          Already authorized? Enter the ID and continue: your existing authorization and operations are loaded, and
          nothing is registered again.
        </p>
        <button
          type="button"
          className="button-secondary"
          onClick={() => void handleContinue()}
          disabled={submitting || !beneficiaryId.trim()}
        >
          Continue with existing authorization
        </button>
        <label className="checkbox">
          <input type="checkbox" checked={consent} onChange={(event) => setConsent(event.target.checked)} />
          <span>The beneficiary authorizes querying their discount schedule and requesting portability.</span>
        </label>
        <ErrorAlert error={error} />
        <button type="submit" disabled={submitting || !consent || !beneficiaryId.trim()}>
          {submitting ? 'Working…' : 'Register new authorization'}
        </button>
      </form>
    </section>
  )
}
