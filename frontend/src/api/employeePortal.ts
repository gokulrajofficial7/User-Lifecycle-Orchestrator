import { apiFetch } from './client';

export type EmployeePolicyApp = 'GITHUB' | 'DISCORD' | 'EMAIL' | 'SLACK';

export interface EmployeeProfileDto {
  id: number;
  name: string;
  email: string;
  githubUsername: string | null;
  discordId: string | null;
  department: string;
  jobRole: string;
  employmentType: string;
  location: string | null;
  managerId: number | null;
  managerName: string | null;
  status: string;
  startDate: string | null;
  expiryDate: string | null;
  employeeCode: string;
  updatedAt: string;
}

export interface EmployeeAccessGrantDto {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeEmail: string;
  targetSystem: EmployeePolicyApp;
  entitlementKey: string;
  externalAccountId: string | null;
  status: 'ACTIVE' | 'REVOKED' | 'EXPIRED' | 'PENDING_USER';
  grantedAt: string;
  expiresAt: string | null;
  revokedAt: string | null;
  revocationStatus?: 'NONE' | 'REQUESTED' | 'QUEUED' | 'EXECUTING' | 'FAILED' | 'COMPLETED';
  revocationInitiatorType?: string | null;
  revocationReason?: string | null;
  revocationTaskId?: number | null;
  revocationRequestedAt?: string | null;
  revocationAttempt?: number;
}

export interface EmployeeCatalogResourceDto {
  id: string;
  targetSystem: EmployeePolicyApp;
  entitlementKey: string;
  displayName: string;
  policyName: string;
  requiresApproval: boolean;
  simulatedMode: boolean;
}

export interface EmployeeApprovalRequestDto {
  id: number;
  employeeId: number;
  employeeName: string;
  employeeEmail: string;
  lifecycleAction: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'EXPIRED' | 'CANCELLED' | 'WITHDRAWN' | 'DECLINED';
  planVersion: number;
  plan?: {
    actions?: Array<{
      app: EmployeePolicyApp;
      type: string;
      params: Record<string, string>;
    }>;
  } | null;
  requestedByName: string | null;
  approverName: string | null;
  decisionReason: string | null;
  expiresAt: string | null;
  decidedAt: string | null;
  createdAt: string;
}

export interface EmployeeActivityItemDto {
  id: string;
  kind: 'ACCESS_REQUEST' | 'PROVISIONING' | string;
  title: string;
  detail: string;
  status: string;
  timestamp: string;
}

export interface EmployeePortalDashboardDto {
  profile: EmployeeProfileDto;
  activeGrantsCount: number;
  pendingRequestsCount: number;
  unreadNotificationsCount: number;
  recentGrants: EmployeeAccessGrantDto[];
  recentRequests: EmployeeApprovalRequestDto[];
  recentActivity: EmployeeActivityItemDto[];
}

export interface SubmitEmployeeAccessRequestPayload {
  targetSystem: EmployeePolicyApp;
  entitlementKey: string;
  reason: string;
}

export function getEmployeeDashboard(): Promise<EmployeePortalDashboardDto> {
  return apiFetch<EmployeePortalDashboardDto>('/api/v1/employee-portal/dashboard');
}

export function getEmployeeProfile(): Promise<EmployeeProfileDto> {
  return apiFetch<EmployeeProfileDto>('/api/v1/employee-portal/me');
}

export function getEmployeeAccessGrants(): Promise<EmployeeAccessGrantDto[]> {
  return apiFetch<EmployeeAccessGrantDto[]>('/api/v1/employee-portal/access');
}

export function getEmployeeAccessRequests(): Promise<EmployeeApprovalRequestDto[]> {
  return apiFetch<EmployeeApprovalRequestDto[]>('/api/v1/employee-portal/requests');
}

export function submitEmployeeAccessRequest(
  payload: SubmitEmployeeAccessRequestPayload,
): Promise<EmployeeApprovalRequestDto> {
  return apiFetch<EmployeeApprovalRequestDto>('/api/v1/employee-portal/requests', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function getEmployeeActivity(): Promise<EmployeeActivityItemDto[]> {
  return apiFetch<EmployeeActivityItemDto[]>('/api/v1/employee-portal/activity');
}

export function getEmployeeCatalog(): Promise<EmployeeCatalogResourceDto[]> {
  return apiFetch<EmployeeCatalogResourceDto[]>('/api/v1/employee-portal/catalog');
}

export function withdrawEmployeeRequest(requestId: number): Promise<EmployeeApprovalRequestDto> {
  return apiFetch<EmployeeApprovalRequestDto>(
    `/api/v1/employee-portal/requests/${requestId}/withdraw`,
    { method: 'POST' },
  );
}

export function declineEmployeeRequest(requestId: number): Promise<EmployeeApprovalRequestDto> {
  return apiFetch<EmployeeApprovalRequestDto>(
    `/api/v1/employee-portal/requests/${requestId}/decline`,
    { method: 'POST' },
  );
}

export function requestEmployeeAccessRemoval(
  grantId: number,
  reason: string,
): Promise<EmployeeAccessGrantDto> {
  return apiFetch<EmployeeAccessGrantDto>(`/api/v1/employee-portal/access/${grantId}/remove`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}
