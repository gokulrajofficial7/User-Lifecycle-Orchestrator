import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Ban, Play, RefreshCw, RotateCcw } from 'lucide-react';
import { ApiError } from '@/api/client';
import { listAccessGrants, type AccessGrantDto, type AccessGrantStatus } from '@/api/grants';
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
      return { pill: 'revoked', label: 'Revoked' };
  }
}

function mapTaskPill(status: ProvisioningTaskStatus): { pill: PillStatus; label: string } {
  switch (status) {
    case 'PENDING':
      return { pill: 'pending_approval', label: 'Pending' };
    case 'RUNNING':
      return { pill: 'syncing', label: 'Running' };
    case 'DONE':
      return { pill: 'provisioned', label: 'Done' };
    case 'FAILED_RETRYING':
      return { pill: 'auto_revoking', label: 'Retrying' };
    case 'DEAD':
      return { pill: 'failed', label: 'Dead' };
    case 'CANCELLED':
      return { pill: 'revoked', label: 'Cancelled' };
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

  const [tab, setTab] = useState<'grants' | 'tasks'>('grants');

  const grantsQuery = useQuery({
    queryKey: ['grants'],
    queryFn: () => listAccessGrants(),
  });

  const tasksQuery = useQuery({
    queryKey: ['provisioning', 'tasks'],
    queryFn: () => listProvisioningTasks(),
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
          <p className="text-[11px] text-secondary-text">{g.employeeEmail}</p>
        </div>
      ),
    },
    {
      key: 'system',
      header: 'System',
      render: (g) => (
        <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[11px]">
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
        const m = mapGrantPill(g.status);
        return <Pill status={m.pill} label={m.label} />;
      },
    },
    {
      key: 'grantedAt',
      header: 'Granted',
      render: (g) => (
        <span className="font-mono text-[11px] tabular-nums text-secondary-text">
          {g.grantedAt.slice(0, 19).replace('T', ' ')}
        </span>
      ),
    },
  ];

  const taskColumns: DataTableColumn<ProvisioningTaskDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (t) => (
        <div>
          <p className="font-medium text-primary-text">{t.employeeName}</p>
          <p className="font-mono text-[11px] text-secondary-text">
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
      header: 'Last error',
      render: (t) => (
        <span className="block max-w-[220px] truncate text-[11px] text-secondary-text">
          {t.errorMessage ?? '—'}
        </span>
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

  const activeError = tab === 'grants' ? grantsQuery.error : tasksQuery.error;
  const hasError = tab === 'grants' ? grantsQuery.isError : tasksQuery.isError;

  return (
    <div className="space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[20px] font-semibold tracking-[-0.02em] text-primary-text">
            Access &amp; Expiry
          </h1>
          <p className="mt-0.5 text-[12px] text-secondary-text">
            Verified system grants and persistent provisioning task execution queue.
          </p>
        </div>

        {isHrAdmin && tab === 'tasks' && (
          <Button
            variant="primary"
            size="sm"
            isLoading={runDueMutation.isPending}
            onClick={() => runDueMutation.mutate()}
          >
            <Play className="h-3.5 w-3.5" aria-hidden="true" />
            Run due tasks
          </Button>
        )}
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
            'border-b-2 pb-2.5 text-[13px] font-medium transition-colors',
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
            'border-b-2 pb-2.5 text-[13px] font-medium transition-colors',
            tab === 'tasks'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          Provisioning queue ({tasksQuery.data?.length ?? 0})
        </button>
      </div>

      {hasError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-sm border border-status-failed-dot/30 bg-status-failed-bg px-4 py-3 text-[12px] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{(activeError as Error | null)?.message || 'Failed to load access data.'}</span>
          </div>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => void (tab === 'grants' ? grantsQuery.refetch() : tasksQuery.refetch())}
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
      ) : (
        <DataTable<ProvisioningTaskDto>
          data={tasksQuery.data ?? []}
          columns={taskColumns}
          rowKey={(t) => t.id}
          isLoading={tasksQuery.isLoading}
          emptyTitle="No provisioning tasks"
          emptyDescription="Tasks are queued after lifecycle plans are approved."
        />
      )}
    </div>
  );
}
