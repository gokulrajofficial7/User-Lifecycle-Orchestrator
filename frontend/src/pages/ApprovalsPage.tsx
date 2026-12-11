import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Ban, Check, RefreshCw, ShieldOff, X } from 'lucide-react';
import {
  approveRequest,
  cancelApprovalRequest,
  getApproval,
  listApprovals,
  rejectRequest,
  type ApprovalAvailableAction,
  type ApprovalDto,
  type ApprovalStatus,
  type LinkedGrantSummaryDto,
} from '@/api/approvals';
import { ApiError } from '@/api/client';
import { revokeAccessGrant } from '@/api/grants';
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

function mapGrantPill(grant: LinkedGrantSummaryDto): { pill: PillStatus; label: string } {
  if (grant.revocationStatus === 'REQUESTED') {
    return { pill: 'pending_approval', label: 'Revocation Requested' };
  }
  if (grant.revocationStatus === 'QUEUED') {
    return { pill: 'pending_approval', label: 'Revocation Queued' };
  }
  if (grant.revocationStatus === 'EXECUTING') {
    return { pill: 'pending_approval', label: 'Revoking' };
  }
  if (grant.revocationStatus === 'FAILED') {
    return { pill: 'failed', label: 'Revocation Failed' };
  }
  if (grant.status === 'ACTIVE') {
    return { pill: 'provisioned', label: 'Active' };
  }
  if (grant.status === 'PENDING_USER') {
    return { pill: 'pending_approval', label: 'Pending User' };
  }
  return { pill: 'revoked', label: 'Revoked' };
}

function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  return value.slice(0, 19).replace('T', ' ');
}

function summarizeRequestedResources(row: ApprovalDto): string {
  const actions = row.plan?.actions ?? [];
  if (actions.length === 0) return '—';
  return actions
    .map((act) => {
      const target =
        (act.params?.teamSlug as string | undefined) ||
        (act.params?.roleName as string | undefined) ||
        (act.params?.channel as string | undefined) ||
        act.type;
      return `${act.app}: ${target}`;
    })
    .join(', ');
}

function deriveAvailableActions(row: ApprovalDto): ApprovalAvailableAction[] {
  if (row.availableActions && row.availableActions.length > 0) {
    return row.availableActions;
  }
  if (row.status === 'PENDING') {
    return ['APPROVE', 'REJECT'];
  }
  if (row.status !== 'APPROVED') {
    return [];
  }
  const grants = row.linkedGrants ?? [];
  const prov = row.provisioningStatus ?? 'NONE';
  const hasActive = grants.some(
    (g) =>
      g.status === 'ACTIVE' &&
      g.revocationStatus !== 'REQUESTED' &&
      g.revocationStatus !== 'QUEUED' &&
      g.revocationStatus !== 'EXECUTING',
  );
  const hasPendingUser = grants.some(
    (g) =>
      g.status === 'PENDING_USER' &&
      g.revocationStatus !== 'REQUESTED' &&
      g.revocationStatus !== 'QUEUED' &&
      g.revocationStatus !== 'EXECUTING',
  );
  const hasFailedRevoke = grants.some(
    (g) => g.status !== 'REVOKED' && g.revocationStatus === 'FAILED',
  );

  const actions: ApprovalAvailableAction[] = [];
  if (prov === 'RUNNING') {
    actions.push('PROVISIONING_RUNNING');
  } else if (
    !hasActive &&
    (prov === 'NONE' || prov === 'PENDING' || prov === 'FAILED_RETRYING' || prov === 'DEAD')
  ) {
    actions.push('CANCEL_APPROVAL');
  }
  if (hasPendingUser) actions.push('CANCEL_INVITATION');
  if (hasActive) actions.push('REVOKE_ACCESS');
  if (hasFailedRevoke) actions.push('RETRY_REVOCATION');
  return actions;
}

function summarizeActionLabel(row: ApprovalDto): string {
  const actions = deriveAvailableActions(row);
  if (actions.includes('APPROVE')) return 'Approve / Reject';
  if (actions.includes('REVOKE_ACCESS')) return 'Remove Access';
  if (actions.includes('CANCEL_INVITATION')) return 'Cancel Invitation';
  if (actions.includes('CANCEL_APPROVAL')) return 'Cancel Approval';
  if (actions.includes('RETRY_REVOCATION')) return 'Retry Revocation';
  if (actions.includes('PROVISIONING_RUNNING')) return 'Provisioning Running';
  const grants = row.linkedGrants ?? [];
  if (grants.some((g) => g.revocationStatus === 'QUEUED' || g.revocationStatus === 'EXECUTING')) {
    return 'Revocation In Progress';
  }
  return 'No Actions';
}

function formatExpiryRemaining(
  expiresAt: string | null | undefined,
  status: ApprovalStatus,
): string | null {
  if (!expiresAt) return null;
  const targetMs = new Date(expiresAt).getTime();
  if (Number.isNaN(targetMs)) return null;
  if (status === 'EXPIRED' || targetMs <= Date.now()) {
    return 'Expired';
  }
  const totalMinutes = Math.max(1, Math.floor((targetMs - Date.now()) / 60_000));
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  return hours > 0 ? `Expires in ${hours}h ${minutes}m` : `Expires in ${minutes}m`;
}

/**
 * Shared Approvals Queue for HR_ADMIN and scoped MANAGER users with state-aware
 * pre-approval decisions, post-approval cancellation, pending-user invitation invalidation,
 * and active-grant revocation.
 */
export function ApprovalsPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [statusFilter, setStatusFilter] = useState<ApprovalStatus | ''>('');
  const [selected, setSelected] = useState<ApprovalDto | null>(null);
  const [reason, setReason] = useState('');
  const [confirmAction, setConfirmAction] = useState<'approve' | 'reject' | 'cancel' | null>(null);
  const [revokeTarget, setRevokeTarget] = useState<LinkedGrantSummaryDto | null>(null);
  const [revokeReason, setRevokeReason] = useState('');
  const [revokeError, setRevokeError] = useState<string | null>(null);

  const approvalsQuery = useQuery({
    queryKey: ['approvals', statusFilter],
    queryFn: () => listApprovals(statusFilter || undefined),
  });

  const invalidateRelated = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['approvals'] }),
      queryClient.invalidateQueries({ queryKey: ['grants'] }),
      queryClient.invalidateQueries({ queryKey: ['employees'] }),
      queryClient.invalidateQueries({ queryKey: ['provisioning'] }),
    ]);
  };

  const decisionMutation = useMutation({
    mutationFn: ({
      id,
      action,
      note,
    }: {
      id: number;
      action: 'approve' | 'reject' | 'cancel';
      note: string;
    }) => {
      if (action === 'approve') return approveRequest(id, note);
      if (action === 'reject') return rejectRequest(id, note);
      return cancelApprovalRequest(id, note);
    },
    onSuccess: async (updated, vars) => {
      const title =
        vars.action === 'approve'
          ? 'Request approved'
          : vars.action === 'reject'
            ? 'Request rejected'
            : 'Approved request cancelled';
      pushToast({
        variant: 'success',
        title,
        description: `${updated.employeeName} (${updated.lifecycleAction}) is now ${updated.status}.`,
      });
      setConfirmAction(null);
      setReason('');
      setSelected(updated);
      await invalidateRelated();
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Action failed',
        description: err instanceof ApiError ? err.message : 'Unable to update approval.',
      });
      setConfirmAction(null);
    },
  });

  const revokeMutation = useMutation({
    mutationFn: ({ grantId, note }: { grantId: number; note: string }) =>
      revokeAccessGrant(grantId, note),
    onSuccess: async (updatedGrant) => {
      pushToast({
        variant: 'success',
        title: 'Revocation queued',
        description: `${updatedGrant.targetSystem} (${updatedGrant.entitlementKey}) revocation queued. Grant will be marked REVOKED once remote removal is verified.`,
      });
      setRevokeTarget(null);
      setRevokeReason('');
      setRevokeError(null);
      await invalidateRelated();
      if (selected) {
        try {
          const refreshed = await getApproval(selected.id);
          setSelected(refreshed);
        } catch {
          // Ignore refresh error; query invalidation will refresh list
        }
      }
    },
    onError: (err) => {
      const msg = err instanceof ApiError ? err.message : 'Unable to queue access revocation.';
      setRevokeError(msg);
      pushToast({
        variant: 'error',
        title: 'Revocation failed',
        description: msg,
      });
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
          <p className="text-[0.8125rem] text-secondary-text">
            #{row.employeeId} · {row.employeeEmail}
          </p>
        </div>
      ),
    },
    {
      key: 'resource',
      header: 'Requested Resource',
      render: (row) => (
        <div>
          <p className="font-mono text-[0.8125rem] text-primary-text">
            {summarizeRequestedResources(row)}
          </p>
          <p className="text-[0.75rem] text-secondary-text">
            {row.lifecycleAction} · v{row.planVersion} · {formatDateTime(row.createdAt)}
          </p>
        </div>
      ),
    },
    {
      key: 'status',
      header: 'Approval',
      render: (row) => {
        const mapped = mapApprovalPill(row.status);
        const expiryNote =
          row.status === 'PENDING' || row.status === 'EXPIRED'
            ? formatExpiryRemaining(row.expiresAt, row.status)
            : null;
        return (
          <div className="space-y-1">
            <Pill status={mapped.pill} label={mapped.label} />
            {expiryNote && (
              <p className="font-mono text-[0.75rem] text-secondary-text">{expiryNote}</p>
            )}
          </div>
        );
      },
    },
    {
      key: 'provisioning',
      header: 'Provisioning / Grant',
      render: (row) => {
        const grants = row.linkedGrants ?? [];
        const firstGrant = grants[0];
        return (
          <div className="space-y-1">
            <span className="inline-block rounded-sm border border-border-light bg-canvas px-1.5 py-0.5 font-mono text-[0.75rem] text-secondary-text">
              Prov: {row.provisioningStatus ?? 'NONE'}
            </span>
            {firstGrant && (
              <div>
                <Pill
                  status={mapGrantPill(firstGrant).pill}
                  label={`${firstGrant.targetSystem}: ${mapGrantPill(firstGrant).label}`}
                />
              </div>
            )}
          </div>
        );
      },
    },
    {
      key: 'actions',
      header: 'Available Actions',
      render: (row) => (
        <span className="text-[0.8125rem] font-medium text-secondary-text">
          {summarizeActionLabel(row)}
        </span>
      ),
    },
  ];

  const selectedActions = selected ? deriveAvailableActions(selected) : [];
  const isPendingSelected = selected?.status === 'PENDING';
  const isApprovedSelected = selected?.status === 'APPROVED';
  const linkedGrants = selected?.linkedGrants ?? [];
  const primaryActiveGrant = linkedGrants.find(
    (g) =>
      g.status === 'ACTIVE' &&
      g.revocationStatus !== 'REQUESTED' &&
      g.revocationStatus !== 'QUEUED' &&
      g.revocationStatus !== 'EXECUTING',
  );
  const primaryPendingUserGrant = linkedGrants.find(
    (g) =>
      g.status === 'PENDING_USER' &&
      g.revocationStatus !== 'REQUESTED' &&
      g.revocationStatus !== 'QUEUED' &&
      g.revocationStatus !== 'EXECUTING',
  );
  const primaryFailedGrant = linkedGrants.find(
    (g) => g.status !== 'REVOKED' && g.revocationStatus === 'FAILED',
  );

  const openRevokeModal = (grant: LinkedGrantSummaryDto) => {
    setRevokeTarget(grant);
    setRevokeReason('');
    setRevokeError(null);
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Approvals</h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Review pending requests, cancel unprovisioned approvals, or revoke provisioned access.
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
          <option value="CANCELLED">Cancelled</option>
          <option value="WITHDRAWN">Withdrawn</option>
          <option value="DECLINED">Declined</option>
          <option value="EXPIRED">Expired</option>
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
            ? `#${selected.employeeId} · ${selected.lifecycleAction} plan v${selected.planVersion} · ${selected.employeeEmail}`
            : undefined
        }
        footer={
          selected ? (
            <div className="flex w-full flex-wrap items-center justify-end gap-2">
              {isPendingSelected && (
                <>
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
                </>
              )}
              {isApprovedSelected && selectedActions.includes('CANCEL_APPROVAL') && (
                <Button
                  variant="danger"
                  size="sm"
                  onClick={() => setConfirmAction('cancel')}
                  disabled={decisionMutation.isPending}
                >
                  <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                  Cancel Approval
                </Button>
              )}
              {isApprovedSelected &&
                selectedActions.includes('CANCEL_INVITATION') &&
                !selectedActions.includes('CANCEL_APPROVAL') &&
                primaryPendingUserGrant && (
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => openRevokeModal(primaryPendingUserGrant)}
                    disabled={revokeMutation.isPending}
                  >
                    <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                    Cancel Invitation
                  </Button>
                )}
              {isApprovedSelected &&
                selectedActions.includes('REVOKE_ACCESS') &&
                primaryActiveGrant && (
                  <Button
                    variant="danger"
                    size="sm"
                    onClick={() => openRevokeModal(primaryActiveGrant)}
                    disabled={revokeMutation.isPending}
                  >
                    <ShieldOff className="h-3.5 w-3.5" aria-hidden="true" />
                    Remove Access
                  </Button>
                )}
              {isApprovedSelected &&
                selectedActions.includes('RETRY_REVOCATION') &&
                primaryFailedGrant && (
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => openRevokeModal(primaryFailedGrant)}
                    disabled={revokeMutation.isPending}
                  >
                    <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                    Retry Revocation
                  </Button>
                )}
            </div>
          ) : undefined
        }
      >
        {selected && (
          <div className="space-y-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Pill
                  status={mapApprovalPill(selected.status).pill}
                  label={mapApprovalPill(selected.status).label}
                />
                <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.75rem] text-secondary-text">
                  Provisioning: {selected.provisioningStatus ?? 'NONE'}
                </span>
              </div>
              <span className="font-mono text-[0.8125rem] text-secondary-text">
                Request #{selected.id}
              </span>
            </div>

            {selectedActions.includes('PROVISIONING_RUNNING') && (
              <div
                role="status"
                className="rounded-sm border border-border-medium bg-canvas px-3 py-2.5 text-[0.8125rem] text-primary-text"
              >
                Provisioning is currently running. Cancellation is disabled while remote execution
                is in progress; if access becomes active, revoke it once complete.
              </div>
            )}

            <dl className="grid grid-cols-2 gap-3 rounded-sm border border-border-light bg-canvas p-3 text-[0.8125rem]">
              <div>
                <dt className="text-secondary-text">Requested by</dt>
                <dd className="mt-0.5 font-medium text-primary-text">
                  {selected.requestedByName ?? '—'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Requested at</dt>
                <dd className="mt-0.5 font-mono text-primary-text">
                  {formatDateTime(selected.createdAt)}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Expires at</dt>
                <dd className="mt-0.5 font-mono text-primary-text">
                  {selected.expiresAt ? formatDateTime(selected.expiresAt) : '—'}
                  {selected.status === 'PENDING' &&
                  formatExpiryRemaining(selected.expiresAt, selected.status)
                    ? ` (${formatExpiryRemaining(selected.expiresAt, selected.status)})`
                    : ''}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Decided by</dt>
                <dd className="mt-0.5 font-medium text-primary-text">
                  {selected.approverName ?? '—'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Decided at</dt>
                <dd className="mt-0.5 font-mono text-primary-text">
                  {formatDateTime(selected.decidedAt)}
                </dd>
              </div>
              <div className="col-span-2">
                <dt className="text-secondary-text">Reason / note</dt>
                <dd className="mt-0.5 text-primary-text">{selected.decisionReason ?? '—'}</dd>
              </div>
            </dl>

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

            {linkedGrants.length > 0 && (
              <div>
                <h3 className="text-[0.8125rem] font-semibold text-primary-text">
                  Linked Access Grants ({linkedGrants.length})
                </h3>
                <ul className="mt-2 divide-y divide-border-light rounded-sm border border-border-light">
                  {linkedGrants.map((grant) => {
                    const pill = mapGrantPill(grant);
                    const inProgress =
                      grant.revocationStatus === 'REQUESTED' ||
                      grant.revocationStatus === 'QUEUED' ||
                      grant.revocationStatus === 'EXECUTING';
                    const canRevoke = grant.status === 'ACTIVE' && !inProgress;
                    const canCancelInvite = grant.status === 'PENDING_USER' && !inProgress;
                    const canRetryRevoke =
                      grant.status !== 'REVOKED' && grant.revocationStatus === 'FAILED';
                    return (
                      <li
                        key={grant.id}
                        className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5 text-[0.8125rem]"
                      >
                        <div>
                          <p className="font-mono font-medium text-primary-text">
                            {grant.targetSystem} · {grant.entitlementKey}
                          </p>
                          <div className="mt-1 flex items-center gap-2">
                            <Pill status={pill.pill} label={pill.label} />
                            {grant.revocationReason && (
                              <span className="text-[0.75rem] text-secondary-text">
                                {grant.revocationReason}
                              </span>
                            )}
                          </div>
                        </div>
                        {isApprovedSelected && canRevoke && (
                          <Button
                            variant="danger"
                            size="sm"
                            onClick={() => openRevokeModal(grant)}
                            disabled={revokeMutation.isPending}
                          >
                            <ShieldOff className="h-3.5 w-3.5" aria-hidden="true" />
                            Remove Access
                          </Button>
                        )}
                        {isApprovedSelected && canCancelInvite && (
                          <Button
                            variant="danger"
                            size="sm"
                            onClick={() => openRevokeModal(grant)}
                            disabled={revokeMutation.isPending}
                          >
                            <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                            Cancel Invitation
                          </Button>
                        )}
                        {isApprovedSelected && canRetryRevoke && (
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => openRevokeModal(grant)}
                            disabled={revokeMutation.isPending}
                          >
                            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                            Retry Revocation
                          </Button>
                        )}
                      </li>
                    );
                  })}
                </ul>
              </div>
            )}

            {(isPendingSelected ||
              (isApprovedSelected && selectedActions.includes('CANCEL_APPROVAL'))) && (
              <div className="space-y-1">
                <label
                  htmlFor="approval-reason"
                  className="block text-[0.8125rem] font-medium text-primary-text"
                >
                  {isPendingSelected
                    ? 'Decision note (optional)'
                    : 'Cancellation reason (optional)'}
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
            )}
          </div>
        )}
      </Drawer>

      <ConfirmDialog
        open={confirmAction !== null}
        onClose={() => setConfirmAction(null)}
        onConfirm={() => {
          if (selected && confirmAction && !decisionMutation.isPending) {
            decisionMutation.mutate({ id: selected.id, action: confirmAction, note: reason });
          }
        }}
        title={
          confirmAction === 'approve'
            ? 'Approve lifecycle plan?'
            : confirmAction === 'reject'
              ? 'Reject lifecycle plan?'
              : 'Cancel Approved Request?'
        }
        description={
          selected
            ? confirmAction === 'approve'
              ? `Approving will queue provisioning tasks for ${selected.employeeName}.`
              : confirmAction === 'reject'
                ? `Rejecting will halt provisioning for ${selected.employeeName}.`
                : `Cancelling will stop unprovisioned tasks for ${selected.employeeName}, subject to the actual provisioning state. Any already-active access must be revoked separately.`
            : ''
        }
        confirmLabel={
          confirmAction === 'approve'
            ? 'Confirm approval'
            : confirmAction === 'reject'
              ? 'Confirm rejection'
              : 'Confirm cancellation'
        }
        variant={confirmAction === 'approve' ? 'primary' : 'danger'}
        isLoading={decisionMutation.isPending}
      />

      <ConfirmDialog
        open={revokeTarget !== null}
        onClose={() => {
          setRevokeTarget(null);
          setRevokeError(null);
        }}
        onConfirm={() => {
          if (!revokeTarget || revokeMutation.isPending) return;
          const trimmed = revokeReason.trim();
          if (trimmed.length < 3) {
            setRevokeError('Please provide a revocation reason (at least 3 characters).');
            return;
          }
          setRevokeError(null);
          revokeMutation.mutate({ grantId: revokeTarget.id, note: trimmed });
        }}
        title="Revoke Employee Access?"
        description={
          revokeTarget && selected
            ? `Revoke ${revokeTarget.targetSystem} (${revokeTarget.entitlementKey}) for ${selected.employeeName}. Remote access removal may take time and will only be marked REVOKED after absence is verified.`
            : ''
        }
        confirmLabel={
          revokeTarget?.status === 'PENDING_USER'
            ? 'Confirm invitation cancellation'
            : 'Confirm revocation'
        }
        variant="danger"
        isLoading={revokeMutation.isPending}
      >
        <div className="space-y-1.5">
          <label
            htmlFor="revoke-grant-reason"
            className="block text-[0.8125rem] font-medium text-primary-text"
          >
            Revocation reason <span className="text-status-failed-text">*</span>
          </label>
          <textarea
            id="revoke-grant-reason"
            rows={2}
            value={revokeReason}
            onChange={(e) => {
              setRevokeReason(e.target.value);
              if (revokeError) setRevokeError(null);
            }}
            placeholder="Reason for revoking access (recorded in audit log)"
            className="w-full rounded-sm border border-border-medium bg-surface p-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          />
          {revokeError && (
            <p role="alert" className="text-[0.8125rem] text-status-failed-text">
              {revokeError}
            </p>
          )}
        </div>
      </ConfirmDialog>
    </div>
  );
}
