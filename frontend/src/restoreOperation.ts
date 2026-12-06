import type { Operation, OperationStatus } from './api/operations'

/** Statuses whose outcome is still open: they keep installments reserved and need the user's attention. */
const UNRESOLVED: OperationStatus[] = ['REQUESTED', 'PENDING', 'UNCERTAIN']

/**
 * Chooses the operation to show again after a reload. `operations` must be newest first.
 * An unresolved operation wins over a finished one; otherwise the most recent one is shown.
 */
export function pickOperationToRestore(operations: Operation[]): Operation | null {
  return operations.find((operation) => UNRESOLVED.includes(operation.status)) ?? operations[0] ?? null
}
