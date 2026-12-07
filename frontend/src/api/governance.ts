import { apiFetch } from './client';
import type { PolicyApp, PolicyTrigger } from './policies';

export interface WorkflowSummaryDto {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  department: string;
  lifecycleAction: PolicyTrigger;
  employeeStatus: string;
  approvalStatus: string;
  planVersion: number;
  totalTasks: number;
  doneTasks: number;
  pendingTasks: number;
  failedTasks: number;
  createdAt: string;
  decidedAt: string | null;
}

export interface ResidueFindingDto {
  id: number;
  employeeId: number | null;
  employeeName: string | null;
  employeeStatus: string | null;
  targetSystem: PolicyApp;
  externalAccountId: string;
  entitlementKey: string | null;
  severity: string;
  status: string;
  detectedAt: string;
  resolvedAt: string | null;
}

export interface ReportSummaryDto {
  totalEmployees: number;
  employeesByStatus: Record<string, number>;
  employeesByDepartment: Record<string, number>;
  totalApprovals: number;
  approvalsByStatus: Record<string, number>;
  totalGrants: number;
  grantsByStatus: Record<string, number>;
  totalTasks: number;
  tasksByStatus: Record<string, number>;
  openResidueFindings: number;
  connectorsConfigured: number;
  connectorsSimulated: number;
  generatedAt: string;
}

export async function listWorkflows(): Promise<WorkflowSummaryDto[]> {
  return apiFetch<WorkflowSummaryDto[]>('/api/v1/workflows');
}

export async function listResidueFindings(): Promise<ResidueFindingDto[]> {
  return apiFetch<ResidueFindingDto[]>('/api/v1/residue');
}

export async function scanResidue(): Promise<ResidueFindingDto[]> {
  return apiFetch<ResidueFindingDto[]>('/api/v1/residue/scan', { method: 'POST' });
}

export async function resolveResidueFinding(id: number): Promise<ResidueFindingDto> {
  return apiFetch<ResidueFindingDto>(`/api/v1/residue/${id}/resolve`, { method: 'POST' });
}

export async function getReportSummary(): Promise<ReportSummaryDto> {
  return apiFetch<ReportSummaryDto>('/api/v1/reports/summary');
}
