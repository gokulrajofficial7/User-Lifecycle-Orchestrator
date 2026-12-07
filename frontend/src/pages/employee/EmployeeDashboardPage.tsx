import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { ArrowRight, Bell, ClipboardList, KeyRound, PlusCircle, ShieldCheck } from 'lucide-react';
import { getEmployeeDashboard } from '@/api/employeePortal';
import { Button, EmptyState, Skeleton } from '@/components/ui';

function statusBadgeClass(status: string): string {
  switch (status) {
    case 'ACTIVE':
    case 'APPROVED':
    case 'DONE':
    case 'PROVISIONED':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'PENDING':
    case 'PROVISIONING':
    case 'DRAFT':
      return 'bg-amber-50 text-amber-800 border-amber-200';
    case 'REJECTED':
    case 'REVOKED':
    case 'DEAD':
    case 'PARTIAL_FAILURE':
      return 'bg-rose-50 text-rose-700 border-rose-200';
    default:
      return 'bg-canvas text-text-soft border-border-light';
  }
}

export function EmployeeDashboardPage() {
  const { data, isLoading, error } = useQuery({
    queryKey: ['employee-portal', 'dashboard'],
    queryFn: getEmployeeDashboard,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-24 w-full rounded-lg" />
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          <Skeleton className="h-28 rounded-lg" />
          <Skeleton className="h-28 rounded-lg" />
          <Skeleton className="h-28 rounded-lg" />
        </div>
      </div>
    );
  }

  if (error || !data) {
    return (
      <EmptyState
        icon={<ShieldCheck className="h-8 w-8" aria-hidden="true" />}
        title="Unable to load your employee workspace"
        description={
          error instanceof Error
            ? error.message
            : 'Your account may not be linked to an employee profile yet. Contact HR.'
        }
      />
    );
  }

  const { profile } = data;

  return (
    <div className="space-y-6">
      <section className="flex flex-col justify-between gap-4 rounded-xl border border-border-light bg-surface p-6 shadow-xs sm:flex-row sm:items-center">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-accent-teal">
            Employee Self-Service Portal
          </p>
          <h1 className="mt-1 text-2xl font-bold text-primary-text">
            Welcome back, {profile.name}
          </h1>
          <p className="mt-1 text-sm text-secondary-text">
            {profile.jobRole} • {profile.department} • Code {profile.employeeCode}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <Link to="/employee/request-access">
            <Button variant="primary" size="md">
              <PlusCircle className="mr-2 h-4 w-4" aria-hidden="true" />
              Request Access
            </Button>
          </Link>
          <Link to="/employee/profile">
            <Button variant="secondary" size="md">
              View My Profile
            </Button>
          </Link>
        </div>
      </section>

      <section className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-border-light bg-surface p-5">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium text-secondary-text">Active Access Grants</span>
            <KeyRound className="h-4 w-4 text-accent-teal" aria-hidden="true" />
          </div>
          <p className="mt-2 text-3xl font-bold text-primary-text">{data.activeGrantsCount}</p>
          <Link
            to="/employee/access"
            className="mt-3 inline-flex items-center gap-1 text-xs font-semibold text-accent-teal hover:underline"
          >
            Inspect my access <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        </div>

        <div className="rounded-xl border border-border-light bg-surface p-5">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium text-secondary-text">Pending Requests</span>
            <ClipboardList className="h-4 w-4 text-amber-600" aria-hidden="true" />
          </div>
          <p className="mt-2 text-3xl font-bold text-primary-text">{data.pendingRequestsCount}</p>
          <Link
            to="/employee/requests"
            className="mt-3 inline-flex items-center gap-1 text-xs font-semibold text-accent-teal hover:underline"
          >
            Track request status <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        </div>

        <div className="rounded-xl border border-border-light bg-surface p-5">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium text-secondary-text">Unread Notifications</span>
            <Bell className="h-4 w-4 text-accent-teal" aria-hidden="true" />
          </div>
          <p className="mt-2 text-3xl font-bold text-primary-text">
            {data.unreadNotificationsCount}
          </p>
          <Link
            to="/employee/notifications"
            className="mt-3 inline-flex items-center gap-1 text-xs font-semibold text-accent-teal hover:underline"
          >
            Open notifications <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        </div>
      </section>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <section className="rounded-xl border border-border-light bg-surface p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-primary-text">My Recent Access</h2>
            <Link to="/employee/access" className="text-xs font-semibold text-accent-teal hover:underline">
              View all
            </Link>
          </div>
          {data.recentGrants.length === 0 ? (
            <p className="mt-4 text-sm text-secondary-text">No access grants assigned yet.</p>
          ) : (
            <ul className="mt-4 divide-y divide-border-light">
              {data.recentGrants.map((grant) => (
                <li key={grant.id} className="flex items-center justify-between py-3">
                  <div>
                    <p className="text-sm font-semibold text-primary-text">
                      {grant.targetSystem} — {grant.entitlementKey}
                    </p>
                    <p className="text-xs text-secondary-text">
                      Granted {new Date(grant.grantedAt).toLocaleDateString()}
                    </p>
                  </div>
                  <span
                    className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(grant.status)}`}
                  >
                    {grant.status}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="rounded-xl border border-border-light bg-surface p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-primary-text">Recent Requests</h2>
            <Link to="/employee/requests" className="text-xs font-semibold text-accent-teal hover:underline">
              View all
            </Link>
          </div>
          {data.recentRequests.length === 0 ? (
            <p className="mt-4 text-sm text-secondary-text">
              You have not submitted any access requests yet.
            </p>
          ) : (
            <ul className="mt-4 divide-y divide-border-light">
              {data.recentRequests.map((req) => (
                <li key={req.id} className="flex items-center justify-between py-3">
                  <div className="min-w-0 pr-3">
                    <p className="truncate text-sm font-semibold text-primary-text">
                      Request #{req.id} ({req.lifecycleAction})
                    </p>
                    <p className="truncate text-xs text-secondary-text">
                      {req.decisionReason || 'Pending manager/HR review'}
                    </p>
                  </div>
                  <span
                    className={`shrink-0 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(req.status)}`}
                  >
                    {req.status}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}
