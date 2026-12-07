import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ClipboardList } from 'lucide-react';
import { Link } from 'react-router-dom';
import {
  declineEmployeeRequest,
  getEmployeeAccessRequests,
  withdrawEmployeeRequest,
} from '@/api/employeePortal';
import { Button, EmptyState, Skeleton, useToastStore } from '@/components/ui';

export function EmployeeRequestsPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const { data: requests, isLoading, error } = useQuery({
    queryKey: ['employee-portal', 'requests'],
    queryFn: getEmployeeAccessRequests,
  });

  const withdrawMutation = useMutation({
    mutationFn: withdrawEmployeeRequest,
    onSuccess: async () => {
      pushToast({ variant: 'success', title: 'Request withdrawn' });
      await queryClient.invalidateQueries({ queryKey: ['employee-portal'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Withdraw failed',
        description: err instanceof Error ? err.message : 'Unable to withdraw request.',
      });
    },
  });

  const declineMutation = useMutation({
    mutationFn: declineEmployeeRequest,
    onSuccess: async () => {
      pushToast({ variant: 'success', title: 'Approved access declined' });
      await queryClient.invalidateQueries({ queryKey: ['employee-portal'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Decline failed',
        description: err instanceof Error ? err.message : 'Unable to decline access.',
      });
    },
  });

  return (
    <div className="space-y-6">
      <header className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold text-primary-text">My Requests</h1>
          <p className="mt-1 text-sm text-secondary-text">
            Track your submitted access requests and approval decisions.
          </p>
        </div>
        <Link to="/employee/request-access">
          <Button variant="primary" size="md">
            New Access Request
          </Button>
        </Link>
      </header>

      {isLoading ? (
        <Skeleton className="h-48 w-full rounded-xl" />
      ) : error ? (
        <EmptyState
          icon={<ClipboardList className="h-8 w-8" aria-hidden="true" />}
          title="Could not load your requests"
          description={error instanceof Error ? error.message : 'Please try again.'}
        />
      ) : !requests || requests.length === 0 ? (
        <EmptyState
          icon={<ClipboardList className="h-8 w-8" aria-hidden="true" />}
          title="No requests submitted"
          description="Submit an access request whenever you need permissions in GitHub, Discord, Slack, or Email."
        />
      ) : (
        <div className="space-y-3">
          {requests.map((req) => {
            const firstAction = req.plan?.actions?.[0];
            const entitlement = firstAction
              ? Object.values(firstAction.params || {}).join(', ')
              : null;
            return (
              <article
                key={req.id}
                className="flex flex-col justify-between gap-3 rounded-xl border border-border-light bg-surface p-5 sm:flex-row sm:items-center"
              >
                <div className="space-y-1">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-bold text-primary-text">Request #{req.id}</span>
                    <span className="rounded-full border border-border-light bg-canvas px-2.5 py-0.5 text-xs font-semibold text-primary-text">
                      {req.status}
                    </span>
                  </div>
                  <p className="text-sm text-primary-text">
                    {firstAction
                      ? `${firstAction.app} — ${entitlement || firstAction.type}`
                      : req.lifecycleAction}
                  </p>
                  <p className="text-xs text-secondary-text">
                    {req.decisionReason || 'No justification recorded'} • Approver:{' '}
                    {req.approverName || 'Manager / HR'}
                  </p>
                </div>
                <div className="flex flex-col items-start gap-2 sm:items-end">
                  <div className="text-xs text-secondary-text sm:text-right">
                    <p>Submitted {new Date(req.createdAt).toLocaleString()}</p>
                    {req.decidedAt && <p>Decided {new Date(req.decidedAt).toLocaleString()}</p>}
                  </div>
                  {req.status === 'PENDING' && (
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={withdrawMutation.isPending}
                      onClick={() => withdrawMutation.mutate(req.id)}
                    >
                      Withdraw Request
                    </Button>
                  )}
                  {req.status === 'APPROVED' && (
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={declineMutation.isPending}
                      onClick={() => declineMutation.mutate(req.id)}
                    >
                      Decline Access
                    </Button>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
