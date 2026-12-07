import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, RefreshCw, ShieldAlert } from 'lucide-react';
import { ApiError } from '@/api/client';
import {
  listResidueFindings,
  resolveResidueFinding,
  scanResidue,
  type ResidueFindingDto,
} from '@/api/governance';
import {
  Button,
  DataTable,
  Pill,
  useToastStore,
  type DataTableColumn,
  type PillStatus,
} from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

function mapResiduePill(status: string): { pill: PillStatus; label: string } {
  if (status === 'RESOLVED') return { pill: 'provisioned', label: 'Resolved' };
  return { pill: 'failed', label: 'Open' };
}

/**
 * Post-offboarding orphaned access residue findings backed by MySQL residue_findings.
 */
export function ResiduePage() {
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const findingsQuery = useQuery({
    queryKey: ['residue'],
    queryFn: listResidueFindings,
  });

  const scanMutation = useMutation({
    mutationFn: scanResidue,
    onSuccess: async (created) => {
      pushToast({
        variant: 'success',
        title: 'Residue scan complete',
        description:
          created.length > 0
            ? `Detected ${created.length} unrevoked active grant(s) on offboarded/expired employees.`
            : 'No new orphaned active grants detected.',
      });
      await queryClient.invalidateQueries({ queryKey: ['residue'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Scan failed',
        description: err instanceof ApiError ? err.message : 'Unable to scan residue.',
      });
    },
  });

  const resolveMutation = useMutation({
    mutationFn: resolveResidueFinding,
    onSuccess: async () => {
      pushToast({
        variant: 'success',
        title: 'Finding resolved',
        description: 'Residue finding marked RESOLVED and audited.',
      });
      await queryClient.invalidateQueries({ queryKey: ['residue'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Resolve failed',
        description: err instanceof ApiError ? err.message : 'Unable to resolve finding.',
      });
    },
  });

  const rows = findingsQuery.data ?? [];

  const columns: DataTableColumn<ResidueFindingDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (row) => (
        <div>
          <p className="font-medium text-primary-text">{row.employeeName ?? 'Unlinked'}</p>
          <p className="font-mono text-[0.8125rem] text-secondary-text">
            {row.employeeStatus ?? '—'}
          </p>
        </div>
      ),
    },
    {
      key: 'system',
      header: 'Target System',
      render: (row) => (
        <span className="font-mono text-[0.8125rem] text-primary-text">
          {row.targetSystem} · {row.entitlementKey ?? '—'}
        </span>
      ),
    },
    {
      key: 'externalAccountId',
      header: 'Account Ref',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] text-secondary-text">
          {row.externalAccountId}
        </span>
      ),
    },
    {
      key: 'severity',
      header: 'Severity',
      render: (row) => (
        <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-primary-text">
          {row.severity}
        </span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      render: (row) => {
        const mapped = mapResiduePill(row.status);
        return <Pill status={mapped.pill} label={mapped.label} />;
      },
    },
    {
      key: 'actions',
      header: 'Action',
      render: (row) =>
        isHrAdmin && row.status === 'OPEN' ? (
          <Button
            variant="secondary"
            size="sm"
            isLoading={resolveMutation.isPending}
            onClick={() => resolveMutation.mutate(row.id)}
          >
            <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
            Resolve
          </Button>
        ) : (
          <span className="font-mono text-[0.8125rem] text-secondary-text">
            {row.resolvedAt ? row.resolvedAt.slice(0, 10) : '—'}
          </span>
        ),
    },
  ];

  return (
    <div className="w-full space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">
            Access Residue
          </h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Orphaned active grants detected on offboarded, auto-revoking, or past-end-date
            employees.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant="secondary"
            size="sm"
            isLoading={findingsQuery.isFetching}
            onClick={() => void findingsQuery.refetch()}
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh
          </Button>
          {isHrAdmin && (
            <Button
              variant="primary"
              size="sm"
              isLoading={scanMutation.isPending}
              onClick={() => scanMutation.mutate()}
            >
              <ShieldAlert className="h-3.5 w-3.5" aria-hidden="true" />
              Scan for residue
            </Button>
          )}
        </div>
      </div>

      {findingsQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {(findingsQuery.error as Error | null)?.message || 'Failed to load residue findings.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void findingsQuery.refetch()}>
            Retry
          </Button>
        </div>
      )}

      <DataTable
        columns={columns}
        data={rows}
        rowKey={(row) => String(row.id)}
        isLoading={findingsQuery.isLoading}
        emptyTitle="No access residue findings"
        emptyDescription="All offboarded employees currently have zero unrevoked active grants in ULO."
      />
    </div>
  );
}
