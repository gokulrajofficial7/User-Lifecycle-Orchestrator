import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { KeyRound, ShieldOff } from 'lucide-react';
import { Link } from 'react-router-dom';
import {
  getEmployeeAccessGrants,
  requestEmployeeAccessRemoval,
  type EmployeeAccessGrantDto,
} from '@/api/employeePortal';
import { Button, ConfirmDialog, EmptyState, Skeleton, useToastStore } from '@/components/ui';

export function EmployeeAccessPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);
  const [selectedGrant, setSelectedGrant] = useState<EmployeeAccessGrantDto | null>(null);
  const [removalReason, setRemovalReason] = useState('');

  const { data: grants, isLoading, error } = useQuery({
    queryKey: ['employee-portal', 'access'],
    queryFn: getEmployeeAccessGrants,
  });

  const removalMutation = useMutation({
    mutationFn: ({ grantId, reason }: { grantId: number; reason: string }) =>
      requestEmployeeAccessRemoval(grantId, reason),
    onSuccess: async (updated) => {
      pushToast({
        variant: 'success',
        title: 'Access removal submitted',
        description: `${updated.targetSystem} (${updated.entitlementKey}) -> ${updated.revocationStatus ?? 'QUEUED'}`,
      });
      setSelectedGrant(null);
      setRemovalReason('');
      await queryClient.invalidateQueries({ queryKey: ['employee-portal'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Removal request failed',
        description: err instanceof Error ? err.message : 'Unable to request removal.',
      });
    },
  });

  return (
    <div className="space-y-6">
      <header className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold text-primary-text">My Access</h1>
          <p className="mt-1 text-sm text-secondary-text">
            System entitlements currently or previously assigned to your account.
          </p>
        </div>
        <Link to="/employee/request-access">
          <Button variant="primary" size="md">
            Request Additional Access
          </Button>
        </Link>
      </header>

      {isLoading ? (
        <Skeleton className="h-48 w-full rounded-xl" />
      ) : error ? (
        <EmptyState
          icon={<KeyRound className="h-8 w-8" aria-hidden="true" />}
          title="Could not load your access grants"
          description={error instanceof Error ? error.message : 'Please try again.'}
        />
      ) : !grants || grants.length === 0 ? (
        <EmptyState
          icon={<KeyRound className="h-8 w-8" aria-hidden="true" />}
          title="No access grants yet"
          description="You do not have any provisioned system entitlements yet. You can submit an access request for manager review."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border-light bg-surface">
          <table className="min-w-full divide-y divide-border-light text-left text-sm">
            <thead className="bg-canvas text-xs font-semibold uppercase tracking-wide text-secondary-text">
              <tr>
                <th className="px-4 py-3">System</th>
                <th className="px-4 py-3">Entitlement</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Removal Status</th>
                <th className="px-4 py-3">Granted</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border-light">
              {grants.map((grant) => {
                const revStatus = grant.revocationStatus ?? 'NONE';
                const canRequestRemoval =
                  (grant.status === 'ACTIVE' || grant.status === 'PENDING_USER') &&
                  revStatus !== 'REQUESTED' &&
                  revStatus !== 'QUEUED' &&
                  revStatus !== 'EXECUTING';

                return (
                  <tr key={grant.id}>
                    <td className="px-4 py-3 font-semibold text-primary-text">
                      {grant.targetSystem}
                    </td>
                    <td className="px-4 py-3 text-primary-text">{grant.entitlementKey}</td>
                    <td className="px-4 py-3">
                      <span className="rounded-full border border-border-light bg-canvas px-2.5 py-0.5 text-xs font-semibold text-primary-text">
                        {grant.status}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-secondary-text">
                      {revStatus}
                    </td>
                    <td className="px-4 py-3 text-secondary-text">
                      {new Date(grant.grantedAt).toLocaleDateString()}
                    </td>
                    <td className="px-4 py-3 text-right">
                      {canRequestRemoval ? (
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={() => {
                            setSelectedGrant(grant);
                            setRemovalReason('');
                          }}
                        >
                          <ShieldOff className="mr-1.5 h-3.5 w-3.5" aria-hidden="true" />
                          Request Removal
                        </Button>
                      ) : (
                        <span className="text-xs text-secondary-text">
                          {grant.status === 'REVOKED' ? 'Revoked' : revStatus}
                        </span>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(selectedGrant)}
        title="Remove this access?"
        description={
          selectedGrant
            ? `You currently have access to ${selectedGrant.targetSystem} (${selectedGrant.entitlementKey}). If you no longer need it, you can request its removal. This action will be recorded and the access-removal process will begin.`
            : ''
        }
        confirmLabel="Confirm Removal Request"
        cancelLabel="Keep Access"
        isLoading={removalMutation.isPending}
        onClose={() => {
          setSelectedGrant(null);
          setRemovalReason('');
        }}
        onConfirm={() => {
          if (!selectedGrant) return;
          removalMutation.mutate({
            grantId: selectedGrant.id,
            reason: removalReason.trim() || 'No longer needed',
          });
        }}
      />
    </div>
  );
}
