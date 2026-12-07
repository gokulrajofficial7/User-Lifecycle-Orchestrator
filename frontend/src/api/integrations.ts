import { apiFetch } from './client';
import type { PolicyApp } from './policies';

export type IntegrationHealthStatus =
  'UNKNOWN' | 'HEALTHY' | 'UNCONFIGURED' | 'UNREACHABLE' | 'ERROR';

export interface IntegrationConfigDto {
  systemName: PolicyApp;
  enabled: boolean;
  baseUrl: string | null;
  configuredViaEnv: boolean;
  executionMode?: 'REAL' | 'SIMULATED' | 'UNCONFIGURED';
  healthStatus: IntegrationHealthStatus;
  lastHealthCheckAt: string | null;
  lastError: string | null;
  capabilities: string[];
}

export interface IntegrationConfigUpdatePayload {
  enabled: boolean;
  baseUrl?: string | null;
  nonSecretSettings?: Record<string, string>;
}

export function listIntegrations(): Promise<IntegrationConfigDto[]> {
  return apiFetch<IntegrationConfigDto[]>('/api/v1/integrations');
}

export function updateIntegration(
  system: PolicyApp,
  payload: IntegrationConfigUpdatePayload,
): Promise<IntegrationConfigDto> {
  return apiFetch<IntegrationConfigDto>(`/api/v1/integrations/${system}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function testIntegration(system: PolicyApp): Promise<IntegrationConfigDto> {
  return apiFetch<IntegrationConfigDto>(`/api/v1/integrations/${system}/test`, {
    method: 'POST',
  });
}
