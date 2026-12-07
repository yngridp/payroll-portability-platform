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
      <section className="card authorized-bar" role="status">
        <span className="step-number">1</span>
        <strong>Beneficiário {authorization.beneficiaryId} autorizado</strong>
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M5 12.5l4.5 4.5L19 7.5" />
        </svg>
      </section>
    )
  }

  return (
    <section className="card">
      <div className="card-header">
        <h2 className="card-title">
          <span className="step-number">1</span>Autorização do beneficiário
        </h2>
      </div>
      <form className="form" onSubmit={handleSubmit}>
        <label className="field">
          <span>ID do beneficiário</span>
          <input
            value={beneficiaryId}
            onChange={(event) => setBeneficiaryId(event.target.value)}
            placeholder="ex.: BEN001"
            maxLength={50}
            required
          />
        </label>

        <label className="consent">
          <input type="checkbox" checked={consent} onChange={(event) => setConsent(event.target.checked)} />
          <span>O beneficiário autoriza a consulta da sua tabela de descontos e a solicitação de portabilidade.</span>
        </label>

        <ErrorAlert error={error} />

        <button type="submit" disabled={submitting || !consent || !beneficiaryId.trim()}>
          {submitting && <span className="spinner" aria-hidden="true" />}
          <span>{submitting ? 'Processando…' : 'Registrar autorização'}</span>
        </button>

        <div className="existing-access">
          <span>Já autorizou antes?</span>
          <button
            type="button"
            className="button-link"
            onClick={() => void handleContinue()}
            disabled={submitting || !beneficiaryId.trim()}
          >
            <span>Continuar com a autorização existente</span>
          </button>
          <small>Informe o ID acima. Nenhum novo registro é feito e não é necessário consentir novamente.</small>
        </div>
      </form>
    </section>
  )
}
