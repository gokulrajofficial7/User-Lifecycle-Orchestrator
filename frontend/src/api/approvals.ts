import { apiFetch } from './client';
import type { AccessGrantStatus, RevocationOperationStatus } from './grants';
import type { PolicyApp, PolicySimulationResponseDto, PolicyTrigger } from './policies';

export type ApprovalStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'WITHDRAWN'
  | 'DECLINED';

export type ApprovalAvailableAction =
  | 'APPROVE'
  | 'REJECT'
  | 'CANCEL_APPROVAL'
  | 'CANCEL_INVITATION'
  | 'REVOKE_ACCESS'
  | 'RETRY_REVOCATION'
  | 'PROVISIONING_RUNNING';

export interface LinkedGrantSummaryDto {
  id: number;
  targetSystem: PolicyApp;
  entitlementKey: string;
  status: AccessGrantStatus;
  revocationStatus: RevocationOperationStatus;
  revocationTaskId: number | null;
  revocationReason: string | null;
}

export interface ApprovalDto {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeEmail: string;
  lifecycleAction: PolicyTrigger;
  status: ApprovalStatus;
  planVersion: number;
  plan: PolicySimulationResponseDto | null;
  requestedByName: string | null;
  approverName: string | null;
  decisionReason: string | null;
  expiresAt: string | null;
  decidedAt: string | null;
  createdAt: string;
  targetGrantId?: number | null;
  provisioningStatus?: string;
  linkedGrants?: LinkedGrantSummaryDto[];
  availableActions?: ApprovalAvailableAction[];
}

export interface LifecycleTriggerResponseDto {
  employeeId: number;
  status: string;
  planVersion: number;
  approvalRequestId: number | null;
  tasksCreated: number;
  requiresApproval: boolean;
}

export function triggerEmployeeLifecycle(
  employeeId: number,
  trigger: PolicyTrigger,
): Promise<LifecycleTriggerResponseDto> {
  return apiFetch<LifecycleTriggerResponseDto>(`/api/v1/employees/${employeeId}/trigger`, {
    method: 'POST',
    body: JSON.stringify({ trigger }),
  });
}

export function listApprovals(status?: ApprovalStatus): Promise<ApprovalDto[]> {
  const qs = status ? `?status=${encodeURIComponent(status)}` : '';
  return apiFetch<ApprovalDto[]>(`/api/v1/approvals${qs}`);
}

export function getApproval(id: number): Promise<ApprovalDto> {
  return apiFetch<ApprovalDto>(`/api/v1/approvals/${id}`);
}

export function approveRequest(id: number, reason?: string): Promise<ApprovalDto> {
  return apiFetch<ApprovalDto>(`/api/v1/approvals/${id}/approve`, {
    method: 'POST',
    body: JSON.stringify({ reason: reason?.trim() || null }),
  });
}

export function rejectRequest(id: number, reason?: string): Promise<ApprovalDto> {
  return apiFetch<ApprovalDto>(`/api/v1/approvals/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason: reason?.trim() || null }),
  });
}

export function cancelApprovalRequest(id: number, reason?: string): Promise<ApprovalDto> {
  return apiFetch<ApprovalDto>(`/api/v1/approvals/${id}/cancel`, {
    method: 'POST',
    body: JSON.stringify({ reason: reason?.trim() || null }),
  });
}
