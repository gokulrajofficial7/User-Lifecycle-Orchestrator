import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Check, RefreshCw, X } from 'lucide-react';
import {
  approveRequest,
  listApprovals,
  rejectRequest,
  type ApprovalDto,
  type ApprovalStatus,
} from '@/api/approvals';
import { ApiError } from '@/api/client';
import {
  Button,
  ConfirmDialog,
  DataTable,
  Drawer,
  Pill,
  useToastStore,
  type DataTableColumn,
  type PillStatus,
} from '@/components/ui';

function mapApprovalPill(status: ApprovalStatus): { pill: PillStatus; label: string } {
  switch (status) {
    case 'PENDING':
      return { pill: 'pending_approval', label: 'Pending' };
    case 'APPROVED':
      return { pill: 'provisioned', label: 'Approved' };
    case 'REJECTED':
      return { pill: 'failed', label: 'Rejected' };
    case 'EXPIRED':
      return { pill: 'revoked', label: 'Expired' };
    case 'CANCELLED':
      return { pill: 'revoked', label: 'Cancelled' };
    case 'WITHDRAWN':
      return { pill: 'revoked', label: 'Withdrawn' };
    case 'DECLINED':
      return { pill: 'revoked', label: 'Declined' };
  }
}

/**
 * Approvals Queue page consuming real Day 3 approval workflow APIs.
 */
export function ApprovalsPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [statusFilter, setStatusFilter] = useState<ApprovalStatus | ''>('');
  const [selected, setSelected] = useState<ApprovalDto | null>(null);
  const [reason, setReason] = useState('');
  const [confirmAction, setConfirmAction] = useState<'approve' | 'reject' | null>(null);

  const approvalsQuery = useQuery({
    queryKey: ['approvals', statusFilter],
    queryFn: () => listApprovals(statusFilter || undefined),
  });

  const decisionMutation = useMutation({
    mutationFn: ({
      id,
      action,
      note,
    }: {
      id: number;
      action: 'approve' | 'reject';
      note: string;
    }) => (action === 'approve' ? approveRequest(id, note) : rejectRequest(id, note)),
    onSuccess: async (updated) => {
      pushToast({
        variant: 'success',
        title: updated.status === 'APPROVED' ? 'Request approved' : 'Request rejected',
        description: `${updated.employeeName} (${updated.lifecycleAction}) marked ${updated.status}.`,
      });
      setConfirmAction(null);
      setReason('');
      setSelected(updated);
      await queryClient.invalidateQueries({ queryKey: ['approvals'] });
      await queryClient.invalidateQueries({ queryKey: ['employees'] });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Decision failed',
        description: err instanceof ApiError ? err.message : 'Unable to record decision.',
      });
      setConfirmAction(null);
    },
  });

  const rows = approvalsQuery.data ?? [];

  const columns: DataTableColumn<ApprovalDto>[] = [
    {
      key: 'employee',
      header: 'Employee',
      render: (row) => (
        <div>
          <p className="font-medium text-primary-text">{row.employeeName}</p>
          <p className="text-[0.8125rem] text-secondary-text">{row.employeeEmail}</p>
        </div>
      ),
    },
    {
      key: 'action',
      header: 'Lifecycle',
      render: (row) => (
        <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] text-primary-text">
          {row.lifecycleAction} · v{row.planVersion}
        </span>
      ),
    },
    {
      key: 'changes',
      header: 'Requested actions',
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {row.plan?.actions.length ?? 0}
        </span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      render: (row) => {
        const mapped = mapApprovalPill(row.status);
        return <Pill status={mapped.pill} label={mapped.label} />;
      },
    },
    {
      key: 'expires',
      header: 'Expires',
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {row.expiresAt ? row.expiresAt.slice(0, 19).replace('T', ' ') : '—'}
        </span>
      ),
    },
  ];

  const isPendingSelected = selected?.status === 'PENDING';

  return (
    <div className="space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Approvals</h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Review and decide pending lifecycle access plans before provisioning executes.
          </p>
        </div>

        <select
          aria-label="Filter approvals by status"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value as ApprovalStatus | '')}
          className="h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
        >
          <option value="">All statuses</option>
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="REJECTED">Rejected</option>
          <option value="EXPIRED">Expired</option>
          <option value="CANCELLED">Cancelled</option>
        </select>
      </div>

      {approvalsQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {(approvalsQuery.error as Error | null)?.message || 'Failed to load approvals.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void approvalsQuery.refetch()}>
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </Button>
        </div>
      )}

      <DataTable<ApprovalDto>
        data={rows}
        columns={columns}
        rowKey={(r) => r.id}
        isLoading={approvalsQuery.isLoading}
        onRowClick={(r) => {
          setReason('');
          setSelected(r);
        }}
        emptyTitle="No approval requests"
        emptyDescription="Trigger a Joiner, Mover, or Leaver plan from People when policies require approval."
      />

      <Drawer
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
        title={selected?.employeeName ?? ''}
        subtitle={
          selected
            ? `${selected.lifecycleAction} plan v${selected.planVersion} · ${selected.employeeEmail}`
            : undefined
        }
        footer={
          selected && isPendingSelected ? (
            <div className="flex w-full items-center justify-end gap-2">
              <Button
                variant="danger"
                size="sm"
                onClick={() => setConfirmAction('reject')}
                disabled={decisionMutation.isPending}
              >
                <X className="h-3.5 w-3.5" aria-hidden="true" />
                Reject
              </Button>
              <Button
                variant="primary"
                size="sm"
                onClick={() => setConfirmAction('approve')}
                disabled={decisionMutation.isPending}
              >
                <Check className="h-3.5 w-3.5" aria-hidden="true" />
                Approve
              </Button>
            </div>
          ) : undefined
        }
      >
        {selected && (
          <div className="space-y-5">
            <div className="flex items-center justify-between">
              <Pill
                status={mapApprovalPill(selected.status).pill}
                label={mapApprovalPill(selected.status).label}
              />
              <span className="font-mono text-[0.8125rem] text-secondary-text">
                Request #{selected.id}
              </span>
            </div>

            <div>
              <h3 className="text-[0.8125rem] font-semibold text-primary-text">
                Requested access changes ({selected.plan?.actions.length ?? 0})
              </h3>
              <ul className="mt-2 divide-y divide-border-light rounded-sm border border-border-light">
                {(selected.plan?.actions ?? []).map((act, idx) => (
                  <li key={idx} className="px-3 py-2.5 text-[0.8125rem]">
                    <div className="flex items-center gap-2">
                      <span className="rounded-sm bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-primary-text">
                        {act.app}
                      </span>
                      <span className="font-mono text-primary-text">{act.type}</span>
                    </div>
                    {act.params && Object.keys(act.params).length > 0 && (
                      <p className="mt-1 font-mono text-[0.8125rem] text-secondary-text">
                        {JSON.stringify(act.params)}
                      </p>
                    )}
                  </li>
                ))}
                {(selected.plan?.actions.length ?? 0) === 0 && (
                  <li className="px-3 py-2.5 text-[0.8125rem] text-secondary-text">
                    No actions in plan.
                  </li>
                )}
              </ul>
            </div>

            {isPendingSelected ? (
              <div className="space-y-1">
                <label
                  htmlFor="approval-reason"
                  className="block text-[0.8125rem] font-medium text-primary-text"
                >
                  Decision note (optional)
                </label>
                <textarea
                  id="approval-reason"
                  rows={2}
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder="Optional justification recorded in the audit log"
                  className="w-full rounded-sm border border-border-medium bg-surface p-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
                />
              </div>
            ) : (
              <dl className="grid grid-cols-2 gap-3 rounded-sm border border-border-light bg-canvas p-3 text-[0.8125rem]">
                <div>
                  <dt className="text-secondary-text">Decided by</dt>
                  <dd className="mt-0.5 font-medium text-primary-text">
                    {selected.approverName ?? '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-secondary-text">Reason</dt>
                  <dd className="mt-0.5 text-primary-text">{selected.decisionReason ?? '—'}</dd>
                </div>
              </dl>
            )}
          </div>
        )}
      </Drawer>

      <ConfirmDialog
        open={confirmAction !== null}
        onClose={() => setConfirmAction(null)}
        onConfirm={() => {
          if (selected && confirmAction) {
            decisionMutation.mutate({ id: selected.id, action: confirmAction, note: reason });
          }
        }}
        title={confirmAction === 'approve' ? 'Approve lifecycle plan?' : 'Reject lifecycle plan?'}
        description={
          selected
            ? confirmAction === 'approve'
              ? `Approving will queue provisioning tasks for ${selected.employeeName}.`
              : `Rejecting will halt provisioning for ${selected.employeeName}.`
            : ''
        }
        confirmLabel={confirmAction === 'approve' ? 'Confirm approval' : 'Confirm rejection'}
        variant={confirmAction === 'reject' ? 'danger' : 'primary'}
        isLoading={decisionMutation.isPending}
      />
    </div>
  );
}
