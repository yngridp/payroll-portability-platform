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
