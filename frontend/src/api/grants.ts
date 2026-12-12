import { apiFetch } from './client';
import type { PolicyApp } from './policies';

export type AccessGrantStatus = 'ACTIVE' | 'PENDING_USER' | 'REVOKED';

export type RevocationOperationStatus =
  'NONE' | 'REQUESTED' | 'QUEUED' | 'EXECUTING' | 'FAILED' | 'COMPLETED';

export type RevocationInitiatorType =
  | 'EMPLOYEE_REQUESTED_REMOVAL'
  | 'MANAGER_INITIATED_REVOCATION'
  | 'HR_ADMIN_INITIATED_REVOCATION'
  | 'SYSTEM_INITIATED_REVOCATION';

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
  revocationStatus?: RevocationOperationStatus;
  revocationInitiatorType?: RevocationInitiatorType | null;
  revocationRequestedByUserId?: number | null;
  revocationReason?: string | null;
  revocationTaskId?: number | null;
  revocationRequestedAt?: string | null;
  revocationAttempt?: number;
  executionMode?: 'REAL' | 'SIMULATED' | null;
  simulatedRoleStatus?: string | null;
}

export interface CatalogResourceDto {
  id: string;
  targetSystem: PolicyApp;
  entitlementKey: string;
  displayName: string;
  policyName: string;
  requiresApproval: boolean;
  simulatedMode: boolean;
}

export interface DirectGrantPayload {
  employeeId: number;
  targetSystem: PolicyApp;
  entitlementKey: string;
  reason: string;
}

export interface DirectGrantResponseDto {
  employeeId: number;
  targetSystem: PolicyApp;
  entitlementKey: string;
  approvalRequired: boolean;
  status: string;
  approvalRequestId: number | null;
  provisioningTaskId: number | null;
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

export function getAccessCatalog(): Promise<CatalogResourceDto[]> {
  return apiFetch<CatalogResourceDto[]>('/api/v1/grants/catalog');
}

export function grantAccessDirectly(payload: DirectGrantPayload): Promise<DirectGrantResponseDto> {
  return apiFetch<DirectGrantResponseDto>('/api/v1/grants', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function revokeAccessGrant(grantId: number, reason: string): Promise<AccessGrantDto> {
  return apiFetch<AccessGrantDto>(`/api/v1/grants/${grantId}/revoke`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}
