import { apiFetch } from './client';
import type { PolicyActionType, PolicyApp } from './policies';

export type ProvisioningTaskStatus =
  'PENDING' | 'RUNNING' | 'DONE' | 'FAILED_RETRYING' | 'DEAD' | 'CANCELLED';

export interface ProvisioningTaskDto {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeEmail: string;
  approvalRequestId: number | null;
  targetSystem: PolicyApp;
  operation: PolicyActionType;
  entitlementKey: string;
  status: ProvisioningTaskStatus;
  attemptCount: number;
  maxAttempts: number;
  errorCode: string | null;
  errorMessage: string | null;
  planVersion: number;
  executionMode?: 'REAL' | 'SIMULATED' | null;
  nextRetryAt: string | null;
  executedAt: string | null;
  createdAt: string;
}

export function listProvisioningTasks(params?: {
  employeeId?: number;
  status?: ProvisioningTaskStatus;
}): Promise<ProvisioningTaskDto[]> {
  const qs = new URLSearchParams();
  if (params?.employeeId !== undefined) qs.set('employeeId', String(params.employeeId));
  if (params?.status) qs.set('status', params.status);
  const suffix = qs.toString() ? `?${qs.toString()}` : '';
  return apiFetch<ProvisioningTaskDto[]>(`/api/v1/provisioning/tasks${suffix}`);
}

export function retryProvisioningTask(id: number): Promise<ProvisioningTaskDto> {
  return apiFetch<ProvisioningTaskDto>(`/api/v1/provisioning/tasks/${id}/retry`, {
    method: 'POST',
  });
}

export function cancelProvisioningTask(id: number): Promise<ProvisioningTaskDto> {
  return apiFetch<ProvisioningTaskDto>(`/api/v1/provisioning/tasks/${id}/cancel`, {
    method: 'POST',
  });
}

export function runDueProvisioningTasks(batchSize = 20): Promise<{ processed: number }> {
  return apiFetch<{ processed: number }>(`/api/v1/provisioning/run-due?batchSize=${batchSize}`, {
    method: 'POST',
  });
}
