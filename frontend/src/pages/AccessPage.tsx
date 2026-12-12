import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Ban, Play, Plus, RefreshCw, RotateCcw, ShieldOff } from 'lucide-react';
import { ApiError } from '@/api/client';
import { listApprovals, type ApprovalDto } from '@/api/approvals';
import { listEmployees } from '@/api/employees';
import {
  getAccessCatalog,
  grantAccessDirectly,
  listAccessGrants,
  revokeAccessGrant,
  type AccessGrantDto,
  type AccessGrantStatus,
} from '@/api/grants';
import type { PolicyApp } from '@/api/policies';
import {
  cancelProvisioningTask,
  listProvisioningTasks,
  retryProvisioningTask,
  runDueProvisioningTasks,
  type ProvisioningTaskDto,
  type ProvisioningTaskStatus,
} from '@/api/provisioning';
import {
  Button,
  DataTable,
  Drawer,
  Pill,
  useToastStore,
  type DataTableColumn,
  type PillStatus,
} from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

function mapGrantPill(status: AccessGrantStatus): { pill: PillStatus; label: string } {
  switch (status) {
    case 'ACTIVE':
      return { pill: 'provisioned', label: 'Active' };
    case 'PENDING_USER':
      return { pill: 'pending_approval', label: 'Pending User' };
    case 'REVOKED':
      return { pill: 'revoked', label: 'Removed' };
  }
}

function mapRevocationLabel(status?: string | null): { label: string; detail?: string } {
  switch (status) {
    case 'REQUESTED':
      return { label: 'Waiting for approval' };
    case 'QUEUED':
      return {
        label: 'Waiting for removal',
        detail:
          'Immediate processing attempted; background worker checks every 10s. Access remains until verified.',
      };
    case 'EXECUTING':
      return { label: 'Removing access' };
    case 'COMPLETED':
      return { label: 'Access removed' };
    case 'FAILED':
      return { label: 'Removal failed' };
    default:
      return { label: 'NONE' };
  }
}

function mapTaskPill(status: ProvisioningTaskStatus): { pill: PillStatus; label: string } {
  switch (status) {
    case 'PENDING':
      return { pill: 'pending_approval', label: 'Waiting for removal' };
    case 'RUNNING':
      return { pill: 'syncing', label: 'Removing access' };
    case 'DONE':
      return { pill: 'provisioned', label: 'Done' };
    case 'FAILED_RETRYING':
      return { pill: 'auto_revoking', label: 'Removal delayed' };
    case 'DEAD':
      return { pill: 'failed', label: 'Removal failed' };
    case 'CANCELLED':
      return { pill: 'revoked', label: 'Removal cancelled' };
  }
}

/**
 * Access Grants & Provisioning Queue page consuming real Day 3 grants & provisioning APIs.
 */
export function AccessPage() {
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [tab, setTab] = useState<'grants' | 'tasks' | 'expired'>('grants');
  const [grantDrawerOpen, setGrantDrawerOpen] = useState(false);
  const [grantEmployeeId, setGrantEmployeeId] = useState<string>('');
  const [grantSystem, setGrantSystem] = useState<PolicyApp>('GITHUB');
  const [grantEntitlement, setGrantEntitlement] = useState('');
  const [grantReason, setGrantReason] = useState('');
  const [revokeTarget, setRevokeTarget] = useState<AccessGrantDto | null>(null);
  const [revokeReason, setRevokeReason] = useState('');

  const grantsQuery = useQuery({
    queryKey: ['grants'],
    queryFn: () => listAccessGrants(),
    refetchInterval: (query) => {
      const rows = query.state.data ?? [];
      const hasInFlight = rows.some((g) =>
        ['REQUESTED', 'QUEUED', 'EXECUTING'].includes(g.revocationStatus ?? ''),
      );
      return hasInFlight ? 3000 : false;
    },
  });

  const expiredQuery = useQuery({
    queryKey: ['approvals', 'EXPIRED'],
    queryFn: () => listApprovals('EXPIRED'),
  });

  const employeesQuery = useQuery({
    queryKey: ['employees', 'for-grant-select'],
    queryFn: () => listEmployees({ page: 0, size: 100 }),
    enabled: grantDrawerOpen,
  });

  const catalogQuery = useQuery({
    queryKey: ['grants', 'catalog'],
    queryFn: getAccessCatalog,
    enabled: grantDrawerOpen,
  });

  const directGrantMutation = useMutation({
    mutationFn: () =>
      grantAccessDirectly({
        employeeId: Number(grantEmployeeId),
        targetSystem: grantSystem,
        entitlementKey: grantEntitlement.trim(),
        reason: grantReason.trim(),
      }),
    onSuccess: async (res) => {
      pushToast({
        variant: 'success',
        title: res.approvalRequired ? 'Grant awaiting approval' : 'Access grant queued',
        description: `${res.targetSystem} (${res.entitlementKey}) -> ${res.status}`,
      });
      setGrantDrawerOpen(false);
      setGrantEntitlement('');
      setGrantReason('');
      await queryClient.invalidateQueries({ queryKey: ['grants'] });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
      await queryClient.invalidateQueries({ queryKey: ['approvals'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Direct grant failed',
        description: err instanceof ApiError ? err.message : 'Unable to grant access.',
      });
    },
  });

  const revokeMutation = useMutation({
    mutationFn: ({ grantId, reason }: { grantId: number; reason: string }) =>
      revokeAccessGrant(grantId, reason),
    onSuccess: async (updated) => {
      const statusText = mapRevocationLabel(updated.revocationStatus ?? 'QUEUED').label;
      pushToast({
        variant: 'success',
        title: 'Access removal request submitted',
        description:
          updated.revocationStatus === 'COMPLETED'
            ? `${updated.targetSystem} (${updated.entitlementKey}) — Access removed successfully.`
            : `${updated.targetSystem} (${updated.entitlementKey}) — ${statusText}. Access is not marked removed until verified.`,
      });
      setRevokeTarget(null);
      setRevokeReason('');
      await queryClient.invalidateQueries({ queryKey: ['grants'] });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Access removal failed',
        description: err instanceof ApiError ? err.message : 'Unable to submit access removal.',
      });
    },
  });

  const tasksQuery = useQuery({
    queryKey: ['provisioning', 'tasks'],
    queryFn: () => listProvisioningTasks(),
    refetchInterval: (query) => {
      const rows = query.state.data ?? [];
      const hasInFlight = rows.some((t) =>
        ['PENDING', 'RUNNING', 'FAILED_RETRYING'].includes(t.status),
      );
      return hasInFlight ? 3000 : false;
    },
  });

  const retryMutation = useMutation({
    mutationFn: (id: number) => retryProvisioningTask(id),
    onSuccess: async () => {
      pushToast({ variant: 'success', title: 'Task queued for retry' });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Retry failed',
        description: err instanceof ApiError ? err.message : 'Unable to retry task.',
      });
    },
  });

  const cancelMutation = useMutation({
    mutationFn: (id: number) => cancelProvisioningTask(id),
    onSuccess: async () => {
      pushToast({ variant: 'success', title: 'Task cancelled' });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Cancel failed',
        description: err instanceof ApiError ? err.message : 'Unable to cancel task.',
      });
    },
  });

  const runDueMutation = useMutation({
    mutationFn: () => runDueProvisioningTasks(20),
    onSuccess: async (res) => {
      pushToast({
        variant: 'success',
        title: 'Queue processed',
        description: `Processed ${res.processed} due provisioning task(s).`,
      });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
      await queryClient.invalidateQueries({ queryKey: ['grants'] });
      await queryClient.invalidateQueries({ queryKey: ['employees'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Execution failed',
        description: err instanceof ApiError ? err.message : 'Unable to run due tasks.',
      });
    },
  });

  const grantColumns: DataTableColumn<AccessGrantDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (g) => (
        <div>
          <p className="font-medium text-primary-text">{g.employeeName}</p>
          <p className="text-[0.8125rem] text-secondary-text">{g.employeeEmail}</p>
        </div>
      ),
    },
    {
      key: 'system',
      header: 'System',
      render: (g) => (
        <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem]">
          {g.targetSystem}
        </span>
      ),
    },
    {
      key: 'resource',
      header: 'Entitlement',
      mono: true,
      render: (g) => <span>{g.entitlementKey}</span>,
    },
    {
      key: 'status',
      header: 'Status',
      render: (g) => {
        const isSimulatedActive =
          g.status === 'ACTIVE' &&
          (g.simulatedRoleStatus === 'SIMULATED_ASSIGNED' ||
            g.executionMode === 'SIMULATED' ||
            g.externalAccountId?.startsWith('DEMO-SIMULATED:'));
        if (isSimulatedActive) {
          return (
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-1.5">
                <Pill status="pending_approval" label="SIMULATED_ASSIGNED" />
                <span className="rounded-sm border border-border-light bg-canvas px-1.5 py-0.5 font-mono text-[0.6875rem] text-secondary-text">
                  SIMULATED
                </span>
              </div>
              <p className="max-w-[230px] text-[0.6875rem] text-secondary-text">
                Simulated provisioning — no real {g.targetSystem} role was changed.
              </p>
            </div>
          );
        }
        const m = mapGrantPill(g.status);
        return <Pill status={m.pill} label={m.label} />;
      },
    },
    {
      key: 'grantedAt',
      header: 'Granted',
      render: (g) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {g.grantedAt.slice(0, 19).replace('T', ' ')}
        </span>
      ),
    },
    {
      key: 'revocationStatus',
      header: 'Removal Status',
      render: (g) => {
        const mapped = mapRevocationLabel(g.revocationStatus);
        return (
          <div className="space-y-0.5">
            <span className="inline-block rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.75rem] text-primary-text">
              {mapped.label}
            </span>
            {mapped.detail && (
              <p className="max-w-[240px] text-[0.6875rem] text-secondary-text">{mapped.detail}</p>
            )}
          </div>
        );
      },
    },
    {
      key: 'actions',
      header: 'Actions',
      align: 'right',
      render: (g) => {
        const revStatus = g.revocationStatus ?? 'NONE';
        const canRevoke =
          g.status !== 'REVOKED' &&
          revStatus !== 'REQUESTED' &&
          revStatus !== 'QUEUED' &&
          revStatus !== 'EXECUTING';
        return canRevoke ? (
          <Button
            variant="secondary"
            size="sm"
            aria-label={`Remove access ${g.targetSystem} ${g.entitlementKey}`}
            onClick={() => {
              setRevokeTarget(g);
              setRevokeReason('');
            }}
          >
            <ShieldOff className="h-3.5 w-3.5" aria-hidden="true" />
            Remove Access
          </Button>
        ) : (
          <span className="text-[0.75rem] text-secondary-text">
            {g.status === 'REVOKED' ? 'Removed' : mapRevocationLabel(revStatus).label}
          </span>
        );
      },
    },
  ];

  const taskColumns: DataTableColumn<ProvisioningTaskDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (t) => (
        <div>
          <p className="font-medium text-primary-text">{t.employeeName}</p>
          <p className="font-mono text-[0.8125rem] text-secondary-text">
            {t.targetSystem} · {t.operation}
          </p>
        </div>
      ),
    },
    {
      key: 'entitlement',
      header: 'Resource',
      mono: true,
      render: (t) => <span>{t.entitlementKey}</span>,
    },
    {
      key: 'status',
      header: 'Status',
      render: (t) => {
        const m = mapTaskPill(t.status);
        if (t.executionMode === 'SIMULATED') {
          return (
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-1.5">
                <Pill status={m.pill} label={t.status === 'DONE' ? 'COMPLETED' : m.label} />
                <span className="rounded-sm border border-border-light bg-canvas px-1.5 py-0.5 font-mono text-[0.6875rem] text-secondary-text">
                  SIMULATED
                </span>
              </div>
              <p className="max-w-[230px] text-[0.6875rem] text-secondary-text">
                Simulated execution — no live {t.targetSystem} API call made.
              </p>
            </div>
          );
        }
        return <Pill status={m.pill} label={m.label} />;
      },
    },
    {
      key: 'attempts',
      header: 'Attempts',
      mono: true,
      render: (t) => (
        <span className="tabular-nums text-secondary-text">
          {t.attemptCount}/{t.maxAttempts}
        </span>
      ),
    },
    {
      key: 'error',
      header: 'Details / Next Retry',
      render: (t) => (
        <div className="max-w-[240px] text-[0.8125rem] text-secondary-text">
          <p className="truncate">
            {t.errorMessage ?? (t.status === 'PENDING' ? 'Worker checks every 10s' : '—')}
          </p>
          {t.status === 'FAILED_RETRYING' && t.nextRetryAt && (
            <p className="font-mono text-[0.6875rem] text-primary-text">
              Next retry: {t.nextRetryAt.slice(0, 19).replace('T', ' ')} UTC
            </p>
          )}
        </div>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      align: 'right',
      render: (t) => (
        <div className="flex justify-end gap-1.5">
          {(t.status === 'FAILED_RETRYING' || t.status === 'DEAD') && (
            <Button
              variant="secondary"
              size="sm"
              aria-label={`Retry task ${t.id}`}
              disabled={retryMutation.isPending}
              onClick={() => retryMutation.mutate(t.id)}
            >
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Retry
            </Button>
          )}
          {(t.status === 'PENDING' || t.status === 'FAILED_RETRYING') && (
            <Button
              variant="ghost"
              size="sm"
              aria-label={`Cancel task ${t.id}`}
              disabled={cancelMutation.isPending}
              onClick={() => cancelMutation.mutate(t.id)}
            >
              <Ban className="h-3.5 w-3.5" aria-hidden="true" />
              Cancel
            </Button>
          )}
        </div>
      ),
    },
  ];

  const expiredColumns: DataTableColumn<ApprovalDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (r) => (
        <div>
          <p className="font-medium text-primary-text">{r.employeeName}</p>
          <p className="text-[0.8125rem] text-secondary-text">{r.employeeEmail}</p>
        </div>
      ),
    },
    {
      key: 'resource',
      header: 'Requested Application',
      render: (r) => {
        const actions = r.plan?.actions ?? [];
        const label =
          actions.length > 0 ? actions.map((a) => `${a.app}`).join(', ') : r.lifecycleAction;
        return (
          <div>
            <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem]">
              {label}
            </span>
            {r.decisionReason && (
              <p className="mt-0.5 text-[0.75rem] text-secondary-text">{r.decisionReason}</p>
            )}
          </div>
        );
      },
    },
    {
      key: 'requestedAt',
      header: 'Requested',
      render: (r) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {r.createdAt.slice(0, 19).replace('T', ' ')}
        </span>
      ),
    },
    {
      key: 'expiresAt',
      header: 'Expired At',
      render: (r) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {r.expiresAt ? r.expiresAt.slice(0, 19).replace('T', ' ') : '—'}
        </span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      render: () => <Pill status="revoked" label="Expired (Not Granted)" />,
    },
  ];

  const activeError =
    tab === 'grants' ? grantsQuery.error : tab === 'tasks' ? tasksQuery.error : expiredQuery.error;
  const hasError =
    tab === 'grants'
      ? grantsQuery.isError
      : tab === 'tasks'
        ? tasksQuery.isError
        : expiredQuery.isError;

  return (
    <div className="space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">
            Access &amp; Expiry
          </h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Verified system grants and persistent provisioning task execution queue.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button variant="primary" size="sm" onClick={() => setGrantDrawerOpen(true)}>
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            Grant Access
          </Button>
          {isHrAdmin && tab === 'tasks' && (
            <Button
              variant="secondary"
              size="sm"
              isLoading={runDueMutation.isPending}
              onClick={() => runDueMutation.mutate()}
            >
              <Play className="h-3.5 w-3.5" aria-hidden="true" />
              Run due tasks
            </Button>
          )}
        </div>
      </div>

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <div className="rounded-md border border-border-light bg-surface px-4 py-3">
          <p className="text-[0.75rem] font-medium text-secondary-text">Active Grants</p>
          <p className="mt-1 text-xl font-bold text-primary-text">
            {(grantsQuery.data ?? []).filter((g) => g.status === 'ACTIVE').length}
          </p>
        </div>
        <div className="rounded-md border border-border-light bg-surface px-4 py-3">
          <p className="text-[0.75rem] font-medium text-secondary-text">Pending Removals</p>
          <p className="mt-1 text-xl font-bold text-primary-text">
            {
              (grantsQuery.data ?? []).filter((g) =>
                ['REQUESTED', 'QUEUED', 'EXECUTING'].includes(g.revocationStatus ?? ''),
              ).length
            }
          </p>
        </div>
        <div className="rounded-md border border-border-light bg-surface px-4 py-3">
          <p className="text-[0.75rem] font-medium text-secondary-text">Removed Grants</p>
          <p className="mt-1 text-xl font-bold text-primary-text">
            {(grantsQuery.data ?? []).filter((g) => g.status === 'REVOKED').length}
          </p>
        </div>
        <div className="rounded-md border border-border-light bg-surface px-4 py-3">
          <p className="text-[0.75rem] font-medium text-secondary-text">Failed / Dead Tasks</p>
          <p className="mt-1 text-xl font-bold text-primary-text">
            {
              (tasksQuery.data ?? []).filter(
                (t) => t.status === 'DEAD' || t.status === 'FAILED_RETRYING',
              ).length
            }
          </p>
        </div>
      </div>

      <div
        role="tablist"
        aria-label="Access views"
        className="flex gap-4 border-b border-border-light"
      >
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'grants'}
          onClick={() => setTab('grants')}
          className={cn(
            'border-b-2 pb-2.5 text-[0.8125rem] font-medium transition-colors',
            tab === 'grants'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          Access grants ({grantsQuery.data?.length ?? 0})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'tasks'}
          onClick={() => setTab('tasks')}
          className={cn(
            'border-b-2 pb-2.5 text-[0.8125rem] font-medium transition-colors',
            tab === 'tasks'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          Provisioning queue ({tasksQuery.data?.length ?? 0})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'expired'}
          onClick={() => setTab('expired')}
          className={cn(
            'border-b-2 pb-2.5 text-[0.8125rem] font-medium transition-colors',
            tab === 'expired'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          Expired requests ({expiredQuery.data?.length ?? 0})
        </button>
      </div>

      {hasError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{(activeError as Error | null)?.message || 'Failed to load access data.'}</span>
          </div>
          <Button
            variant="secondary"
            size="sm"
            onClick={() =>
              void (tab === 'grants'
                ? grantsQuery.refetch()
                : tab === 'tasks'
                  ? tasksQuery.refetch()
                  : expiredQuery.refetch())
            }
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </Button>
        </div>
      )}

      {tab === 'grants' ? (
        <DataTable<AccessGrantDto>
          data={grantsQuery.data ?? []}
          columns={grantColumns}
          rowKey={(g) => g.id}
          isLoading={grantsQuery.isLoading}
          emptyTitle="No access grants recorded"
          emptyDescription="Grants appear here once provisioning tasks succeed and are verified."
        />
      ) : tab === 'tasks' ? (
        <DataTable<ProvisioningTaskDto>
          data={tasksQuery.data ?? []}
          columns={taskColumns}
          rowKey={(t) => t.id}
          isLoading={tasksQuery.isLoading}
          emptyTitle="No provisioning tasks"
          emptyDescription="Tasks are queued after lifecycle plans are approved."
        />
      ) : (
        <DataTable<ApprovalDto>
          data={expiredQuery.data ?? []}
          columns={expiredColumns}
          rowKey={(r) => r.id}
          isLoading={expiredQuery.isLoading}
          emptyTitle="No expired access requests"
          emptyDescription="Requests not approved within 48 hours appear here for audit visibility and are never active grants."
        />
      )}

      <Drawer
        open={grantDrawerOpen}
        onClose={() => setGrantDrawerOpen(false)}
        title="Grant Access Directly"
        subtitle="Creates an outbox provisioning task or approval request per active policy."
      >
        <div className="space-y-4">
          <div>
            <label
              htmlFor="direct-grant-emp"
              className="block text-sm font-semibold text-primary-text"
            >
              Employee
            </label>
            <select
              id="direct-grant-emp"
              value={grantEmployeeId}
              onChange={(e) => setGrantEmployeeId(e.target.value)}
              className="mt-1.5 h-10 w-full rounded-md border border-border-medium bg-surface px-3 text-sm text-primary-text"
            >
              <option value="">Select employee...</option>
              {(employeesQuery.data?.content ?? []).map((emp) => (
                <option key={emp.id} value={String(emp.id)}>
                  {emp.name} ({emp.department})
                </option>
              ))}
            </select>
          </div>

          {(catalogQuery.data?.length ?? 0) > 0 && (
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-secondary-text">
                Catalog Suggestions
              </p>
              <div className="mt-1.5 flex flex-wrap gap-1.5">
                {(catalogQuery.data ?? []).map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => {
                      setGrantSystem(item.targetSystem);
                      setGrantEntitlement(item.entitlementKey);
                    }}
                    className="rounded border border-border-light bg-canvas px-2.5 py-1 text-xs font-medium text-primary-text hover:border-accent-teal"
                  >
                    {item.displayName}
                  </button>
                ))}
              </div>
            </div>
          )}

          <div>
            <label
              htmlFor="direct-grant-sys"
              className="block text-sm font-semibold text-primary-text"
            >
              Target System
            </label>
            <select
              id="direct-grant-sys"
              value={grantSystem}
              onChange={(e) => setGrantSystem(e.target.value as PolicyApp)}
              className="mt-1.5 h-10 w-full rounded-md border border-border-medium bg-surface px-3 text-sm text-primary-text"
            >
              <option value="GITHUB">GITHUB</option>
              <option value="DISCORD">DISCORD</option>
              <option value="SLACK">SLACK</option>
              <option value="EMAIL">EMAIL</option>
            </select>
          </div>

          <div>
            <label
              htmlFor="direct-grant-entitlement"
              className="block text-sm font-semibold text-primary-text"
            >
              Entitlement / Team / Role
            </label>
            <input
              id="direct-grant-entitlement"
              type="text"
              value={grantEntitlement}
              onChange={(e) => setGrantEntitlement(e.target.value)}
              placeholder="e.g. eng-core"
              className="mt-1.5 h-10 w-full rounded-md border border-border-medium bg-surface px-3 text-sm text-primary-text"
            />
          </div>

          <div>
            <label
              htmlFor="direct-grant-reason"
              className="block text-sm font-semibold text-primary-text"
            >
              Business Justification
            </label>
            <textarea
              id="direct-grant-reason"
              rows={3}
              value={grantReason}
              onChange={(e) => setGrantReason(e.target.value)}
              placeholder="Explain why this access is needed."
              className="mt-1.5 w-full rounded-md border border-border-medium bg-surface p-2.5 text-sm text-primary-text"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" size="sm" onClick={() => setGrantDrawerOpen(false)}>
              Cancel
            </Button>
            <Button
              variant="primary"
              size="sm"
              isLoading={directGrantMutation.isPending}
              disabled={!grantEmployeeId || !grantEntitlement.trim() || !grantReason.trim()}
              onClick={() => directGrantMutation.mutate()}
            >
              Submit Grant
            </Button>
          </div>
        </div>
      </Drawer>

      <Drawer
        open={Boolean(revokeTarget)}
        onClose={() => {
          setRevokeTarget(null);
          setRevokeReason('');
        }}
        title="Remove Access?"
        subtitle={
          revokeTarget
            ? `${revokeTarget.employeeName} · ${revokeTarget.targetSystem} (${revokeTarget.entitlementKey})`
            : ''
        }
      >
        <div className="space-y-4">
          <p className="text-sm text-secondary-text">
            {revokeTarget
              ? `This will request removal of ${revokeTarget.employeeName}'s access to ${revokeTarget.targetSystem}. The access will only be marked as removed after the operation is completed and verified.`
              : ''}
          </p>
          <div>
            <label
              htmlFor="revoke-reason-input"
              className="block text-sm font-semibold text-primary-text"
            >
              Removal Reason
            </label>
            <textarea
              id="revoke-reason-input"
              rows={3}
              value={revokeReason}
              onChange={(e) => setRevokeReason(e.target.value)}
              placeholder="e.g. Project completed / role change"
              className="mt-1.5 w-full rounded-md border border-border-medium bg-surface p-2.5 text-sm text-primary-text"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setRevokeTarget(null);
                setRevokeReason('');
              }}
            >
              Cancel
            </Button>
            <Button
              variant="danger"
              size="sm"
              isLoading={revokeMutation.isPending}
              disabled={!revokeReason.trim()}
              onClick={() => {
                if (!revokeTarget) return;
                revokeMutation.mutate({ grantId: revokeTarget.id, reason: revokeReason.trim() });
              }}
            >
              Remove Access
            </Button>
          </div>
        </div>
      </Drawer>
    </div>
  );
}
