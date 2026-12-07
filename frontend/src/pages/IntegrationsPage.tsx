import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Plug, RefreshCw, ShieldAlert } from 'lucide-react';
import { ApiError } from '@/api/client';
import {
  listIntegrations,
  testIntegration,
  updateIntegration,
  type IntegrationConfigDto,
  type IntegrationHealthStatus,
} from '@/api/integrations';
import type { PolicyApp } from '@/api/policies';
import {
  Button,
  Drawer,
  EmptyState,
  Pill,
  TiltSurface,
  useToastStore,
  type PillStatus,
} from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

function mapHealthPill(status: IntegrationHealthStatus): { pill: PillStatus; label: string } {
  switch (status) {
    case 'HEALTHY':
      return { pill: 'provisioned', label: 'Healthy' };
    case 'UNCONFIGURED':
      return { pill: 'revoked', label: 'Unconfigured' };
    case 'UNREACHABLE':
      return { pill: 'failed', label: 'Unreachable' };
    case 'ERROR':
      return { pill: 'failed', label: 'Error' };
    default:
      return { pill: 'pending_approval', label: 'Unknown' };
  }
}

/**
 * Integrations management page (HR_ADMIN only) for configuring non-secret connector settings and testing health.
 */
export function IntegrationsPage() {
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [editing, setEditing] = useState<IntegrationConfigDto | null>(null);
  const [enabled, setEnabled] = useState(false);
  const [baseUrl, setBaseUrl] = useState('');

  const integrationsQuery = useQuery({
    queryKey: ['integrations'],
    queryFn: listIntegrations,
    enabled: isHrAdmin,
  });

  const testMutation = useMutation({
    mutationFn: (system: PolicyApp) => testIntegration(system),
    onSuccess: async (res) => {
      pushToast({
        variant: res.healthStatus === 'HEALTHY' ? 'success' : 'warning',
        title: `${res.systemName} health check`,
        description:
          res.healthStatus === 'HEALTHY'
            ? 'Connection verified.'
            : (res.lastError ?? `Status: ${res.healthStatus}`),
      });
      await queryClient.invalidateQueries({ queryKey: ['integrations'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Test failed',
        description: err instanceof ApiError ? err.message : 'Unable to test integration.',
      });
    },
  });

  const updateMutation = useMutation({
    mutationFn: ({
      system,
      nextEnabled,
      nextUrl,
    }: {
      system: PolicyApp;
      nextEnabled: boolean;
      nextUrl: string;
    }) =>
      updateIntegration(system, {
        enabled: nextEnabled,
        baseUrl: nextUrl.trim() || null,
      }),
    onSuccess: async (res) => {
      pushToast({
        variant: 'success',
        title: `${res.systemName} updated`,
        description: res.enabled ? 'Connector enabled.' : 'Connector disabled.',
      });
      setEditing(null);
      await queryClient.invalidateQueries({ queryKey: ['integrations'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Update failed',
        description: err instanceof ApiError ? err.message : 'Unable to update integration.',
      });
    },
  });

  if (!isHrAdmin) {
    return (
      <div className="space-y-4">
        <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Integrations</h1>
        <EmptyState
          icon={<ShieldAlert className="h-5 w-5" />}
          title="HR_ADMIN access required"
          description="Only HR administrators can view or configure external system connectors."
        />
      </div>
    );
  }

  const items = integrationsQuery.data ?? [];

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Integrations</h1>
        <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
          Configure non-secret connector endpoints and verify provider health. Credentials are read
          from server environment variables only.
        </p>
      </div>

      {integrationsQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {(integrationsQuery.error as Error | null)?.message || 'Failed to load integrations.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void integrationsQuery.refetch()}>
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </Button>
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        {items.map((item) => {
          const health = mapHealthPill(item.healthStatus);
          return (
            <TiltSurface key={item.systemName} maxTiltDeg={1.8} className="h-full">
              <section className="flex h-full flex-col justify-between rounded-md border border-border-light bg-surface p-5 shadow-xs transition-[border-color,box-shadow] duration-fast ease-standard hover:border-border-medium hover:shadow-sm">
                <div className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <span className="inline-flex h-[2.5rem] w-8 items-center justify-center rounded-sm border border-border-light bg-canvas text-ink">
                        <Plug className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <div>
                        <h2 className="text-[0.875rem] font-semibold text-primary-text">
                          {item.systemName}
                        </h2>
                        <p className="font-mono text-[0.8125rem] text-secondary-text">
                          {item.executionMode === 'REAL'
                            ? 'Real provider (env configured)'
                            : item.executionMode === 'SIMULATED'
                              ? 'Simulated (local demo mode)'
                              : item.configuredViaEnv
                                ? 'Env credentials present'
                                : 'Unconfigured (env missing)'}
                        </p>
                      </div>
                    </div>
                    <Pill status={health.pill} label={health.label} />
                  </div>

                  <div className="flex flex-wrap gap-1.5">
                    {item.capabilities.map((cap) => (
                      <span
                        key={cap}
                        className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] text-secondary-text"
                      >
                        {cap}
                      </span>
                    ))}
                  </div>

                  {item.lastError && (
                    <p className="rounded-sm bg-status-failed-bg px-2.5 py-1.5 text-[0.8125rem] text-status-failed-text">
                      {item.lastError}
                    </p>
                  )}

                  <p className="font-mono text-[0.8125rem] text-secondary-text">
                    Last tested:{' '}
                    {item.lastHealthCheckAt
                      ? item.lastHealthCheckAt.slice(0, 19).replace('T', ' ')
                      : 'Never'}
                  </p>
                </div>

                <div className="mt-4 flex items-center justify-between border-t border-border-light pt-3">
                  <span className="text-[0.8125rem] text-secondary-text">
                    {item.enabled ? 'Enabled' : 'Disabled'}
                  </span>
                  <div className="flex items-center gap-2">
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => {
                        setEditing(item);
                        setEnabled(item.enabled);
                        setBaseUrl(item.baseUrl ?? '');
                      }}
                    >
                      Configure
                    </Button>
                    <Button
                      variant="primary"
                      size="sm"
                      disabled={testMutation.isPending}
                      onClick={() => testMutation.mutate(item.systemName)}
                    >
                      Test connection
                    </Button>
                  </div>
                </div>
              </section>
            </TiltSurface>
          );
        })}
      </div>

      <Drawer
        open={Boolean(editing)}
        onClose={() => setEditing(null)}
        title={editing ? `Configure ${editing.systemName}` : ''}
        subtitle="Non-secret configuration only. Tokens must be provided via server environment variables."
        footer={
          editing && (
            <div className="flex w-full justify-end gap-2">
              <Button variant="secondary" size="sm" onClick={() => setEditing(null)}>
                Cancel
              </Button>
              <Button
                variant="primary"
                size="sm"
                isLoading={updateMutation.isPending}
                onClick={() =>
                  updateMutation.mutate({
                    system: editing.systemName,
                    nextEnabled: enabled,
                    nextUrl: baseUrl,
                  })
                }
              >
                Save configuration
              </Button>
            </div>
          )
        }
      >
        <div className="space-y-4">
          <label className="flex cursor-pointer items-center gap-2 text-[0.8125rem] text-primary-text">
            <input
              type="checkbox"
              checked={enabled}
              onChange={(e) => setEnabled(e.target.checked)}
              className="h-4 w-4 rounded border-border-medium accent-status-syncing-text"
            />
            <span>Enable connector for provisioning execution</span>
          </label>

          <div className="space-y-1">
            <label
              htmlFor="int-base-url"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Custom API base URL (optional)
            </label>
            <input
              id="int-base-url"
              type="url"
              value={baseUrl}
              onChange={(e) => setBaseUrl(e.target.value)}
              placeholder="Leave blank for provider default"
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            />
          </div>
        </div>
      </Drawer>
    </div>
  );
}
