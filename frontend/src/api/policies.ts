import { apiFetch } from './client';
import type { EmploymentType } from './employees';

export type PolicyTrigger = 'JOINER' | 'MOVER' | 'LEAVER';
export type PolicyField = 'department' | 'role' | 'employmentType' | 'location';
export type PolicyOperator = 'EQ' | 'NEQ' | 'IN' | 'CONTAINS';
export type PolicyApp = 'GITHUB' | 'DISCORD' | 'EMAIL' | 'SLACK';
export type PolicyActionType =
  | 'ADD_TO_TEAM'
  | 'REMOVE_FROM_TEAM'
  | 'ASSIGN_ROLE'
  | 'REMOVE_ROLE'
  | 'KICK'
  | 'SEND_EMAIL'
  | 'NOTIFY';

export interface PolicyConditionDto {
  field: PolicyField;
  op: PolicyOperator;
  value: string | string[];
}

export interface PolicyConditionsDto {
  all: PolicyConditionDto[];
  any: PolicyConditionDto[];
}

export interface PolicyActionDto {
  app: PolicyApp;
  type: PolicyActionType;
  params?: Record<string, string>;
}

export interface PolicyDto {
  id: number;
  name: string;
  trigger: PolicyTrigger;
  conditions: PolicyConditionsDto;
  actions: PolicyActionDto[];
  requiresApproval: boolean;
  approver: string | null;
  defaultExpiryDays: number | null;
  priority: number;
  enabled: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface PolicyRequestPayload {
  name: string;
  trigger: PolicyTrigger;
  conditions: PolicyConditionsDto;
  actions: PolicyActionDto[];
  requiresApproval: boolean;
  approver?: string | null;
  defaultExpiryDays?: number | null;
  priority: number;
  enabled: boolean;
  version?: number | null;
}

export interface PolicySimulationRequestPayload {
  trigger: PolicyTrigger;
  employee: {
    department: string;
    role: string;
    employmentType: EmploymentType;
    location: string;
  };
}

export interface PolicySimulationResponseDto {
  matchedPolicies: Array<{ id: number; name: string; priority: number }>;
  unmatchedPolicies: Array<{ id: number; name: string; reason: string }>;
  actions: Array<{
    app: PolicyApp;
    type: PolicyActionType;
    params: Record<string, string>;
    sourcePolicyIds: number[];
  }>;
  requiresApproval: boolean;
  defaultExpiryDays: number | null;
  warnings: string[];
}

export function listPolicies(): Promise<PolicyDto[]> {
  return apiFetch<PolicyDto[]>('/api/v1/policies');
}

export function getPolicy(id: number): Promise<PolicyDto> {
  return apiFetch<PolicyDto>(`/api/v1/policies/${id}`);
}

export function createPolicy(payload: PolicyRequestPayload): Promise<PolicyDto> {
  return apiFetch<PolicyDto>('/api/v1/policies', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updatePolicy(id: number, payload: PolicyRequestPayload): Promise<PolicyDto> {
  return apiFetch<PolicyDto>(`/api/v1/policies/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function togglePolicy(id: number): Promise<PolicyDto> {
  return apiFetch<PolicyDto>(`/api/v1/policies/${id}/toggle`, {
    method: 'POST',
  });
}

export function simulatePolicies(
  payload: PolicySimulationRequestPayload,
): Promise<PolicySimulationResponseDto> {
  return apiFetch<PolicySimulationResponseDto>('/api/v1/policies/simulate', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
