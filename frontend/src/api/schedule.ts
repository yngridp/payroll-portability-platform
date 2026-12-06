import { apiRequest } from './client'

export type InstallmentStatus = 'OPEN' | 'UNKNOWN'

export interface Installment {
  installmentId: string
  agreementId: string
  amount: number
  discountDate: string
  status: InstallmentStatus
  availableForPortability: boolean
}

export interface Schedule {
  beneficiaryId: string
  installments: Installment[]
}

export function getSchedule(beneficiaryId: string): Promise<Schedule> {
  return apiRequest<Schedule>(`/api/beneficiaries/${encodeURIComponent(beneficiaryId)}/schedule`)
}
