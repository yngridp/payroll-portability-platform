import { apiRequest } from './client'

export type OperationStatus = 'REQUESTED' | 'PENDING' | 'CONFIRMED' | 'REJECTED' | 'FAILED' | 'UNCERTAIN'

export interface DestinationAccount {
  bankCode: string
  branch: string
  accountNumber: string
}

export interface OperationInstallment {
  installmentId: string
  agreementId: string
  amount: number
  discountDate: string
}

export interface Operation {
  id: string
  beneficiaryId: string
  status: OperationStatus
  protocol: string | null
  failureReason: string | null
  destinationAccount: DestinationAccount
  installments: OperationInstallment[]
  totalAmount: number
  createdAt: string
  updatedAt: string
}

export interface CreateOperationRequest {
  beneficiaryId: string
  installmentIds: string[]
  destinationAccount: DestinationAccount
}

/**
 * Requests a portability. The idempotency key identifies the user's intent: sending the same key again
 * (double click, network retry) returns the operation already created instead of creating another one.
 */
export function createOperation(idempotencyKey: string, request: CreateOperationRequest): Promise<Operation> {
  return apiRequest<Operation>('/api/portability-operations', {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify(request),
  })
}

/** Returns the operation; while it is PENDING the backend refreshes its status from the Central first. */
export function getOperation(id: string): Promise<Operation> {
  return apiRequest<Operation>(`/api/portability-operations/${id}`)
}

/** Operations of a beneficiary, newest first (read-only; used to restore the card after a reload). */
export function listOperations(beneficiaryId: string): Promise<Operation[]> {
  return apiRequest<Operation[]>(`/api/portability-operations?beneficiaryId=${encodeURIComponent(beneficiaryId)}`)
}
