import { apiFetch } from './client';
import type { PagedResponse } from './employees';

export interface AuditVerificationResponse {
  valid: boolean;
  totalEntries: number;
  firstBrokenSeq: number | null;
  message: string;
}

export interface AuditLogEntryDto {
  seq: number;
  actor: string;
  action: string;
  entityType: string;
  entityId: string;
  payloadJson: string;
  prevHash: string;
  hash: string;
  createdAt: string;
}

/**
 * Verifies the cryptographic hash chain of the audit ledger (HR_ADMIN only).
 */
export async function verifyAuditChain(): Promise<AuditVerificationResponse> {
  return apiFetch<AuditVerificationResponse>('/api/v1/audit/verify');
}

/**
 * Lists persisted audit log entries with optional filtering (HR_ADMIN only).
 */
export async function listAuditLogs(params: {
  page?: number;
  size?: number;
  action?: string;
  search?: string;
}): Promise<PagedResponse<AuditLogEntryDto>> {
  const qs = new URLSearchParams();
  qs.set('page', String(params.page ?? 0));
  qs.set('size', String(params.size ?? 20));
  if (params.action) qs.set('action', params.action);
  if (params.search?.trim()) qs.set('search', params.search.trim());
  return apiFetch<PagedResponse<AuditLogEntryDto>>(`/api/v1/audit/logs?${qs.toString()}`);
}
