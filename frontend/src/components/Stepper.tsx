interface StepperProps {
  authorized: boolean
  hasSelection: boolean
  hasOperation: boolean
}

type StepState = 'done' | 'active' | 'pending'

const STATE_LABELS: Record<StepState, string> = { done: 'concluída', active: 'atual', pending: 'pendente' }

/** Presentation only: derives the progress from state the app already has. */
export function Stepper({ authorized, hasSelection, hasOperation }: StepperProps) {
  const steps: { title: string; hint: string; state: StepState }[] = [
    { title: 'Autorização', hint: 'Identifique o beneficiário', state: authorized ? 'done' : 'active' },
    {
      title: 'Parcelas',
      hint: 'Escolha o que portar',
      state: !authorized ? 'pending' : hasOperation || hasSelection ? 'done' : 'active',
    },
    {
      title: 'Operação',
      hint: 'Solicite e acompanhe',
      state: hasOperation ? 'active' : hasSelection ? 'active' : 'pending',
    },
  ]

  return (
    <ol className="stepper" aria-label="Progresso">
      {steps.map((step, index) => (
        <li
          key={step.title}
          className="stepper-item"
          data-state={step.state}
          aria-current={step.state === 'active' ? 'step' : undefined}
        >
          <span className="stepper-marker" aria-hidden="true">
            {step.state === 'done' ? '✓' : index + 1}
          </span>
          <span className="stepper-label">
            <strong>{step.title}</strong>
            <small>
              {step.hint}
              <span className="sr-only"> ({STATE_LABELS[step.state]})</span>
            </small>
          </span>
        </li>
      ))}
    </ol>
  )
}
