import { apiFetch } from './client';
import type { BackendEmployeeStatus } from '@/lib/employeeStatus';

export type EmploymentType = 'FULL_TIME' | 'INTERN' | 'CONTRACTOR';
export type AccountSecurityStatus = 'ACTIVE' | 'SUSPENDED';

export interface EmployeeDto {
  id: number;
  name: string;
  email: string;
  githubUsername: string | null;
  discordId: string | null;
  department: string;
  jobRole: string;
  employmentType: EmploymentType;
  location: string;
  managerId: number | null;
  managerName: string | null;
  status: BackendEmployeeStatus | string;
  startDate: string | null;
  expiryDate: string | null;
  employeeCode?: string;
  updatedAt?: string | null;
  accountSecurityStatus?: AccountSecurityStatus;
  suspendedAt?: string | null;
  suspendedByName?: string | null;
  suspensionReason?: string | null;
  reactivatedAt?: string | null;
  reactivatedByName?: string | null;
  reactivationReason?: string | null;
}

export interface EmployeeRequestPayload {
  name: string;
  email: string;
  githubUsername?: string | null;
  discordId?: string | null;
  department: string;
  jobRole: string;
  employmentType: EmploymentType;
  location: string;
  managerId?: number | null;
  startDate?: string | null;
  expiryDate?: string | null;
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ListEmployeesParams {
  page?: number;
  size?: number;
  search?: string;
  status?: string;
  department?: string;
  employmentType?: string;
  location?: string;
  managerId?: number;
}

export function listEmployees(
  params: ListEmployeesParams = {},
): Promise<PagedResponse<EmployeeDto>> {
  const qs = new URLSearchParams();
  qs.set('page', String(params.page ?? 0));
  qs.set('size', String(params.size ?? 20));
  if (params.search?.trim()) qs.set('search', params.search.trim());
  if (params.status) qs.set('status', params.status);
  if (params.department?.trim()) qs.set('department', params.department.trim());
  if (params.employmentType) qs.set('employmentType', params.employmentType);
  if (params.location?.trim()) qs.set('location', params.location.trim());
  if (params.managerId !== undefined) qs.set('managerId', String(params.managerId));
  return apiFetch<PagedResponse<EmployeeDto>>(`/api/v1/employees?${qs.toString()}`);
}

export function getEmployee(id: number): Promise<EmployeeDto> {
  return apiFetch<EmployeeDto>(`/api/v1/employees/${id}`);
}

export function createEmployee(payload: EmployeeRequestPayload): Promise<EmployeeDto> {
  return apiFetch<EmployeeDto>('/api/v1/employees', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateEmployee(id: number, payload: EmployeeRequestPayload): Promise<EmployeeDto> {
  return apiFetch<EmployeeDto>(`/api/v1/employees/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function deleteEmployee(id: number): Promise<void> {
  return apiFetch<void>(`/api/v1/employees/${id}`, {
    method: 'DELETE',
  });
}

export function suspendEmployee(id: number, reason: string): Promise<EmployeeDto> {
  return apiFetch<EmployeeDto>(`/api/v1/employees/${id}/suspend`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}

export function reactivateEmployee(id: number, reason: string): Promise<EmployeeDto> {
  return apiFetch<EmployeeDto>(`/api/v1/employees/${id}/reactivate`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}
