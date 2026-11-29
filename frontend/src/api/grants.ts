import { apiFetch } from './client';
import type { PolicyApp } from './policies';

export type AccessGrantStatus = 'ACTIVE' | 'PENDING_USER' | 'REVOKED';

export interface AccessGrantDto {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeEmail: string;
  targetSystem: PolicyApp;
  entitlementKey: string;
  externalAccountId: string | null;
  status: AccessGrantStatus;
  grantedAt: string;
  expiresAt: string | null;
  revokedAt: string | null;
}

export function listAccessGrants(params?: {
  employeeId?: number;
  status?: AccessGrantStatus;
}): Promise<AccessGrantDto[]> {
  const qs = new URLSearchParams();
  if (params?.employeeId !== undefined) qs.set('employeeId', String(params.employeeId));
  if (params?.status) qs.set('status', params.status);
  const suffix = qs.toString() ? `?${qs.toString()}` : '';
  return apiFetch<AccessGrantDto[]>(`/api/v1/grants${suffix}`);
}
