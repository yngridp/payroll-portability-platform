import { useState } from 'react'
import type { Operation } from '../api/operations'
import { translateMessage } from '../errorMessages'
import { formatCurrency, formatDate } from '../format'
import { useOperationPolling } from '../hooks/useOperationPolling'
import { ErrorAlert } from './ErrorAlert'
import { StatusBadge } from './StatusBadge'

interface OperationSummaryProps {
  operation: Operation
  onOperationUpdated: (operation: Operation) => void
  onNewRequest: () => void
}

const REASON_TITLES: Partial<Record<Operation['status'], string>> = {
  REJECTED: 'Portabilidade rejeitada',
  FAILED: 'Operação falhou',
  UNCERTAIN: 'Resultado pendente de confirmação',
}

export function OperationSummary({ operation, onOperationUpdated, onNewRequest }: OperationSummaryProps) {
  const { destinationAccount: account } = operation
  const { polling, refreshing, error, refresh } = useOperationPolling(operation, onOperationUpdated)
  const [copied, setCopied] = useState(false)

  async function copyProtocol(protocol: string) {
    try {
      await navigator.clipboard.writeText(protocol)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // clipboard unavailable (e.g. insecure context): the protocol stays selectable on screen
    }
  }

  return (
    <section className="card card-emphasis" data-status={operation.status.toLowerCase()}>
      <div className="card-header">
        <h2 className="card-title">
          <span className="step-number">3</span>Operação de portabilidade
        </h2>
        <StatusBadge status={operation.status} />
      </div>

      <div className="operation-hero">
        <span className="label">Valor total da portabilidade</span>
        <span className="total">{formatCurrency(operation.totalAmount)}</span>
      </div>

      <div className="protocol-row">
        <span className="protocol-label">Protocolo</span>
        <span className="protocol-value">{operation.protocol ?? '—'}</span>
        {operation.protocol && (
          <button type="button" className="button-copy" onClick={() => void copyProtocol(operation.protocol!)}>
            <span>{copied ? 'Copiado' : 'Copiar'}</span>
          </button>
        )}
      </div>

      <dl className="details">
        <div>
          <dt>Conta de destino</dt>
          <dd>
            Banco {account.bankCode} · Agência {account.branch} · Conta {account.accountNumber}
          </dd>
        </div>
        <div>
          <dt>Parcelas ({operation.installments.length})</dt>
          <dd>
            <ul className="installment-list">
              {operation.installments.map((i) => (
                <li key={i.installmentId}>
                  <span>
                    {i.installmentId} · {formatDate(i.discountDate)}
                  </span>
                  <span className="amount">{formatCurrency(i.amount)}</span>
                </li>
              ))}
            </ul>
          </dd>
        </div>
      </dl>

      <div className="operation-notices">
        {polling && (
          <div className="alert alert-warning" role="status">
            <span className="spinner alert-icon" aria-hidden="true" />
            <div className="alert-body">
              <strong>Aguardando confirmação</strong>
              <span>Aguardando a Central de Convênios confirmar… esta página consulta novamente a cada 2 segundos.</span>
            </div>
          </div>
        )}
        {operation.status === 'CONFIRMED' && (
          <div className="alert alert-success" role="status">
            <svg className="alert-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M5 12.5l4.5 4.5L19 7.5" />
            </svg>
            <div className="alert-body">
              <strong>Portabilidade confirmada</strong>
              <span>A Central de Convênios confirmou a portabilidade das parcelas selecionadas.</span>
            </div>
          </div>
        )}
        {operation.failureReason && (
          <div
            className={`alert ${operation.status === 'UNCERTAIN' ? 'alert-uncertain' : 'alert-error'}`}
            role={operation.status === 'UNCERTAIN' ? 'status' : 'alert'}
          >
            <div className="alert-body">
              <strong>{REASON_TITLES[operation.status] ?? 'Operação falhou'}</strong>
              <span>{translateMessage(operation.failureReason)}</span>
            </div>
          </div>
        )}
        <ErrorAlert error={error} />
      </div>

      <div className="actions">
        {polling && (
          <button type="button" className="button-secondary" onClick={() => void refresh()} disabled={refreshing}>
            {refreshing ? 'Verificando…' : 'Atualizar status'}
          </button>
        )}
        <button type="button" className="button-secondary" onClick={onNewRequest}>
          Nova solicitação
        </button>
      </div>
    </section>
  )
}
