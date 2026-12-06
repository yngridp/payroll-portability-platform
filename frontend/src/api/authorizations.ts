import { apiRequest } from './client'

export interface Authorization {
  id: string
  beneficiaryId: string
  centralAuthorizationId: string
  createdAt: string
}

export function createAuthorization(beneficiaryId: string): Promise<Authorization> {
  return apiRequest<Authorization>('/api/authorizations', {
    method: 'POST',
    body: JSON.stringify({ beneficiaryId }),
  })
}

/**
 * Looks up the existing authorization of a beneficiary (read-only). Lets a returning beneficiary continue
 * without registering a new opt-in; fails with "Beneficiary not authorized" when there is none.
 */
export function getAuthorization(beneficiaryId: string): Promise<Authorization> {
  return apiRequest<Authorization>(`/api/authorizations/${encodeURIComponent(beneficiaryId)}`)
}
