import { useRef, useState, type FormEvent } from 'react'
import { ApiError } from '../api/client'
import { createOperation, getOperation, type DestinationAccount, type Operation } from '../api/operations'
import { ErrorAlert } from './ErrorAlert'

interface PortabilityFormProps {
  beneficiaryId: string
  selectedIds: string[]
  onOperationCreated: (operation: Operation) => void
}

interface Intent {
  signature: string
  idempotencyKey: string
}

const EMPTY_ACCOUNT: DestinationAccount = { bankCode: '', branch: '', accountNumber: '' }

export function PortabilityForm({ beneficiaryId, selectedIds, onOperationCreated }: PortabilityFormProps) {
  const [account, setAccount] = useState<DestinationAccount>(EMPTY_ACCOUNT)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [failedAttempt, setFailedAttempt] = useState(false)
  const [uncertainAttempt, setUncertainAttempt] = useState(false)
  // The idempotency key of the current intent. Kept across retries of the same data.
  const intentRef = useRef<Intent | null>(null)

  function updateAccount(field: keyof DestinationAccount, value: string) {
    setAccount((current) => ({ ...current, [field]: value }))
  }

  /**
   * Same data → same key (a retry after a network error is answered with the existing operation).
   * Different data → new intent, new key.
   */
  function idempotencyKeyFor(signature: string): string {
    if (intentRef.current?.signature !== signature) {
      intentRef.current = { signature, idempotencyKey: crypto.randomUUID() }
    }
    return intentRef.current.idempotencyKey
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (submitting) return

    const request = {
      beneficiaryId,
      installmentIds: [...selectedIds].sort(),
      destinationAccount: {
        bankCode: account.bankCode.trim(),
        branch: account.branch.trim(),
        accountNumber: account.accountNumber.trim(),
      },
    }
    const idempotencyKey = idempotencyKeyFor(JSON.stringify(request))

    setSubmitting(true)
    setError(null)
    try {
      const operation = await createOperation(idempotencyKey, request)
      onOperationCreated(operation)
    } catch (err) {
      if (await showUncertainOperation(err)) return
      setError(err)
      // The Central failed and the operation is FAILED: this key is closed, only a new attempt can follow.
      setFailedAttempt(err instanceof ApiError && err.properties.operationStatus === 'FAILED')
      // UNCERTAIN: the Central may have registered it, so no new attempt is offered (it could duplicate it).
      setUncertainAttempt(err instanceof ApiError && err.properties.operationStatus === 'UNCERTAIN')
    } finally {
      setSubmitting(false)
    }
  }

  /**
   * The Central may have registered the request (e.g. timeout). The operation exists and keeps the
   * installments reserved, so it is shown like any other operation instead of as a form error.
   * Returns false when it cannot be loaded; the caller then shows the original error.
   */
  async function showUncertainOperation(err: unknown): Promise<boolean> {
    if (!(err instanceof ApiError) || err.properties.operationStatus !== 'UNCERTAIN') return false
    try {
      onOperationCreated(await getOperation(String(err.properties.operationId)))
      return true
    } catch {
      return false
    }
  }

  function startNewAttempt() {
    intentRef.current = null // explicit user decision: a new key, a new operation
    setFailedAttempt(false)
    setError(null)
  }

  return (
    <section className="card">
      <h2>3. Request portability</h2>
      <form className="form" onSubmit={handleSubmit}>
        <p className="muted">
          {selectedIds.length} installment(s) selected: {[...selectedIds].sort().join(', ')}
        </p>
        <fieldset className="account-fields" disabled={submitting || failedAttempt || uncertainAttempt}>
          <legend>Destination account</legend>
          <label className="field">
            <span>Bank code</span>
            <input
              value={account.bankCode}
              onChange={(event) => updateAccount('bankCode', event.target.value)}
              placeholder="001"
              inputMode="numeric"
              pattern="\d{3}"
              title="3 digits"
              maxLength={3}
              required
            />
          </label>
          <label className="field">
            <span>Branch</span>
            <input
              value={account.branch}
              onChange={(event) => updateAccount('branch', event.target.value)}
              placeholder="1234"
              inputMode="numeric"
              pattern="\d{4}"
              title="4 digits"
              maxLength={4}
              required
            />
          </label>
          <label className="field">
            <span>Account number</span>
            <input
              value={account.accountNumber}
              onChange={(event) => updateAccount('accountNumber', event.target.value)}
              placeholder="12345-6"
              pattern="\d{1,12}(-[0-9Xx])?"
              title="Up to 12 digits and an optional check digit, e.g. 12345-6"
              maxLength={14}
              required
            />
          </label>
        </fieldset>

        <ErrorAlert error={error} />

        {uncertainAttempt ? (
          <p className="muted">
            The installments stay reserved because the Central may have registered this request. Do not retry; confirm
            the outcome with the Central.
          </p>
        ) : failedAttempt ? (
          <button type="button" onClick={startNewAttempt}>
            Start a new attempt
          </button>
        ) : (
          <button type="submit" disabled={submitting || selectedIds.length === 0}>
            {submitting ? 'Sending request…' : 'Request portability'}
          </button>
        )}
      </form>
    </section>
  )
}
