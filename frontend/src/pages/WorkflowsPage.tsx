import { useQuery } from '@tanstack/react-query';
import { AlertCircle, RefreshCw } from 'lucide-react';
import { listWorkflows, type WorkflowSummaryDto } from '@/api/governance';
import { Button, DataTable, Pill, type DataTableColumn, type PillStatus } from '@/components/ui';
import { mapEmployeeStatus } from '@/lib/employeeStatus';

function mapApprovalPill(status: string): { pill: PillStatus; label: string } {
  switch (status) {
    case 'APPROVED':
      return { pill: 'provisioned', label: 'Approved' };
    case 'PENDING':
      return { pill: 'pending_approval', label: 'Pending' };
    case 'REJECTED':
      return { pill: 'failed', label: 'Rejected' };
    case 'CANCELLED':
    case 'EXPIRED':
      return { pill: 'revoked', label: status };
    default:
      return { pill: 'syncing', label: status };
  }
}

/**
 * Persisted lifecycle workflow execution history from approvals and provisioning tasks.
 */
export function WorkflowsPage() {
  const workflowsQuery = useQuery({
    queryKey: ['workflows'],
    queryFn: listWorkflows,
  });

  const rows = workflowsQuery.data ?? [];

  const columns: DataTableColumn<WorkflowSummaryDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (row) => (
        <div className="min-w-0">
          <p className="truncate font-medium text-primary-text">{row.employeeName}</p>
          <p className="truncate font-mono text-[0.8125rem] text-secondary-text">
            {row.employeeCode} · {row.department}
          </p>
        </div>
      ),
    },
    {
      key: 'lifecycleAction',
      header: 'Lifecycle',
      render: (row) => (
        <span className="inline-flex items-center rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-primary-text">
          {row.lifecycleAction} · v{row.planVersion}
        </span>
      ),
    },
    {
      key: 'approvalStatus',
      header: 'Approval',
      render: (row) => {
        const mapped = mapApprovalPill(row.approvalStatus);
        return <Pill status={mapped.pill} label={mapped.label} />;
      },
    },
    {
      key: 'employeeStatus',
      header: 'Employee State',
      render: (row) => {
        const mapped = mapEmployeeStatus(row.employeeStatus);
        return <Pill status={mapped.pillStatus} label={mapped.label} />;
      },
    },
    {
      key: 'tasks',
      header: 'Tasks',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-primary-text">
          {row.doneTasks}/{row.totalTasks} done
          {row.failedTasks > 0 ? ` (${row.failedTasks} failed)` : ''}
        </span>
      ),
    },
    {
      key: 'createdAt',
      header: 'Started (UTC)',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {row.createdAt.replace('T', ' ').slice(0, 19)}
        </span>
      ),
    },
  ];

  return (
    <div className="w-full space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">
            Lifecycle Workflows
          </h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Persisted Joiner, Mover, and Leaver executions backed by MySQL approval and task
            records.
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          isLoading={workflowsQuery.isFetching}
          onClick={() => void workflowsQuery.refetch()}
        >
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          Refresh
        </Button>
      </div>

      {workflowsQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {(workflowsQuery.error as Error | null)?.message || 'Failed to load workflows.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void workflowsQuery.refetch()}>
            Retry
          </Button>
        </div>
      )}

      <DataTable
        columns={columns}
        data={rows}
        rowKey={(row) => String(row.id)}
        isLoading={workflowsQuery.isLoading}
        emptyTitle="No lifecycle workflows recorded yet"
        emptyDescription="Trigger Joiner, Mover, or Leaver on an employee to record workflow executions."
      />
    </div>
  );
}
