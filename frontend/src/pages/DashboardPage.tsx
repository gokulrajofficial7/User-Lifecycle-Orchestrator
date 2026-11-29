import { useMemo } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Play, Plus, RefreshCw } from 'lucide-react';
import { listEmployees, type EmployeeDto } from '@/api/employees';
import { listPolicies } from '@/api/policies';
import {
  Button,
  DataTable,
  EmptyState,
  Pill,
  Skeleton,
  StatStrip,
  type DataTableColumn,
  type StatItem,
} from '@/components/ui';
import { getInitials, mapEmployeeStatus } from '@/lib/employeeStatus';

function isExpiringWithinDays(expiryDate: string | null, days: number): boolean {
  if (!expiryDate) return false;
  const now = new Date();
  const today = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
  const target = new Date(`${expiryDate}T00:00:00Z`);
  const diffDays = (target.getTime() - today.getTime()) / (1000 * 60 * 60 * 24);
  return diffDays >= 0 && diffDays <= days;
}

/**
 * Operations Dashboard matching 03-dashboard.png using only real backend employee & policy data.
 */
export function DashboardPage() {
  const navigate = useNavigate();

  const employeesQuery = useQuery({
    queryKey: ['dashboard', 'employees'],
    queryFn: () => listEmployees({ page: 0, size: 100 }),
  });

  const policiesQuery = useQuery({
    queryKey: ['dashboard', 'policies'],
    queryFn: listPolicies,
  });

  const employees = useMemo(() => employeesQuery.data?.content ?? [], [employeesQuery.data]);
  const policies = useMemo(() => policiesQuery.data ?? [], [policiesQuery.data]);

  const stats: StatItem[] = useMemo(() => {
    const totalEmployees = employeesQuery.data?.totalElements;
    const enabledPolicies = policiesQuery.data
      ? policies.filter((p) => p.enabled).length
      : undefined;
    const pendingOrDraft = employeesQuery.data
      ? employees.filter(
          (e) =>
            e.status === 'DRAFT' ||
            e.status === 'PENDING_APPROVAL' ||
            e.status === 'CHANGE_REQUIRES_REVIEW',
        ).length
      : undefined;
    const expiringSoon = employeesQuery.data
      ? employees.filter((e) => isExpiringWithinDays(e.expiryDate, 7)).length
      : undefined;

    return [
      {
        label: 'Employees',
        value: totalEmployees !== undefined ? String(totalEmployees) : '—',
        hint: employeesQuery.data
          ? `${employees.filter((e) => e.status === 'PROVISIONED').length} provisioned`
          : 'Loading...',
      },
      {
        label: 'Active policies',
        value: enabledPolicies !== undefined ? String(enabledPolicies) : '—',
        hint: policiesQuery.data ? `${policies.length} total configured` : 'Loading...',
      },
      {
        label: 'Draft / pending',
        value: pendingOrDraft !== undefined ? String(pendingOrDraft) : '—',
        hint: 'Awaiting onboarding or review',
      },
      {
        label: 'Expiring in 7 days',
        value: expiringSoon !== undefined ? String(expiringSoon) : '—',
        hint: 'Based on employee expiry dates',
      },
    ];
  }, [employees, employeesQuery.data, policies, policiesQuery.data]);

  const attentionItems = useMemo(
    () =>
      employees
        .filter(
          (e) =>
            e.status === 'DRAFT' ||
            e.status === 'PARTIAL_FAILURE' ||
            e.status === 'CHANGE_REQUIRES_REVIEW',
        )
        .slice(0, 4),
    [employees],
  );

  const previewColumns: DataTableColumn<EmployeeDto>[] = [
    {
      key: 'person',
      header: 'Person',
      render: (emp) => (
        <div className="flex items-center gap-2.5">
          <span className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-canvas font-mono text-[11px] font-medium text-secondary-text">
            {getInitials(emp.name)}
          </span>
          <div className="min-w-0">
            <p className="truncate font-medium text-primary-text">{emp.name}</p>
            <p className="truncate text-[11px] text-secondary-text">{emp.email}</p>
          </div>
        </div>
      ),
    },
    {
      key: 'role',
      header: 'Role',
      render: (emp) => <span className="text-primary-text">{emp.jobRole}</span>,
    },
    {
      key: 'state',
      header: 'State',
      render: (emp) => {
        const mapped = mapEmployeeStatus(emp.status);
        return <Pill status={mapped.pillStatus} label={mapped.label} />;
      },
    },
    {
      key: 'expires',
      header: 'Expires',
      render: (emp) => (
        <span className="font-mono text-[12px] tabular-nums text-secondary-text">
          {emp.expiryDate ?? '—'}
        </span>
      ),
    },
    {
      key: 'manager',
      header: 'Manager',
      render: (emp) => <span className="text-secondary-text">{emp.managerName ?? '—'}</span>,
    },
  ];

  const hasError = employeesQuery.isError || policiesQuery.isError;
  const errorMessage =
    (employeesQuery.error as Error | null)?.message ||
    (policiesQuery.error as Error | null)?.message ||
    'Unable to load dashboard data.';

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[20px] font-semibold tracking-[-0.02em] text-primary-text">
            Dashboard
          </h1>
          <p className="mt-0.5 text-[12px] text-secondary-text">
            Derived from live employee and policy records.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Link to="/policies?tab=simulate">
            <Button variant="secondary" size="sm">
              <Play className="h-3.5 w-3.5" aria-hidden="true" />
              Dry-run a policy
            </Button>
          </Link>
          <Link to="/people?new=1">
            <Button variant="primary" size="sm">
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              New employee
            </Button>
          </Link>
        </div>
      </div>

      {/* Error Banner */}
      {hasError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-3 rounded-sm border border-status-failed-dot/30 bg-status-failed-bg px-4 py-3 text-[12px] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{errorMessage}</span>
          </div>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => {
              void employeesQuery.refetch();
              void policiesQuery.refetch();
            }}
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </Button>
        </div>
      )}

      {/* StatStrip */}
      {employeesQuery.isLoading && policiesQuery.isLoading ? (
        <div className="rounded-md border border-border-light bg-surface p-4">
          <Skeleton className="h-14 w-full" />
        </div>
      ) : (
        <StatStrip items={stats} />
      )}

      {/* Middle 2-column grid */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <section className="rounded-md border border-border-light bg-surface shadow-xs lg:col-span-7">
          <div className="flex items-center justify-between border-b border-border-light px-4 py-3">
            <h2 className="text-[13px] font-semibold text-primary-text">Lifecycle feed</h2>
            <span className="font-mono text-[11px] text-secondary-text">Day 3 stream</span>
          </div>
          <div className="p-4">
            <EmptyState
              title="No lifecycle events streamed yet"
              description="Provisioning and approval execution events will appear here once Day 3 workflow execution is enabled."
            />
          </div>
        </section>

        <section className="rounded-md border border-border-light bg-surface shadow-xs lg:col-span-5">
          <div className="flex items-center justify-between border-b border-border-light px-4 py-3">
            <h2 className="text-[13px] font-semibold text-primary-text">Needs attention</h2>
            <span className="rounded-full bg-canvas px-2 py-0.5 font-mono text-[11px] tabular-nums text-secondary-text">
              {attentionItems.length}
            </span>
          </div>
          {employeesQuery.isLoading ? (
            <div className="space-y-3 p-4">
              <Skeleton className="h-10 w-full" />
              <Skeleton className="h-10 w-full" />
            </div>
          ) : attentionItems.length === 0 ? (
            <div className="p-4">
              <EmptyState
                title="Nothing needs attention"
                description="No employees are currently in Draft, Needs Review, or Partial Failure state."
              />
            </div>
          ) : (
            <ul className="divide-y divide-border-light">
              {attentionItems.map((emp) => {
                const mapped = mapEmployeeStatus(emp.status);
                return (
                  <li
                    key={emp.id}
                    className="flex items-center justify-between gap-3 px-4 py-3 text-[12px]"
                  >
                    <div className="min-w-0">
                      <p className="truncate font-medium text-primary-text">{emp.name}</p>
                      <p className="truncate text-secondary-text">
                        {emp.department} · {mapped.label}
                      </p>
                    </div>
                    <Button variant="secondary" size="sm" onClick={() => navigate('/people')}>
                      Open
                    </Button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      </div>

      {/* People Preview */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-[14px] font-semibold text-primary-text">People</h2>
          <Link
            to="/people"
            className="text-[12px] font-medium text-status-syncing-text hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          >
            View all
          </Link>
        </div>

        <DataTable<EmployeeDto>
          data={employees.slice(0, 5)}
          columns={previewColumns}
          rowKey={(emp) => emp.id}
          isLoading={employeesQuery.isLoading}
          onRowClick={() => navigate('/people')}
          emptyTitle="No employees recorded yet"
          emptyDescription="Create an employee record in People to begin lifecycle governance."
          emptyAction={
            <Button variant="primary" size="sm" onClick={() => navigate('/people?new=1')}>
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              New employee
            </Button>
          }
        />
      </section>
    </div>
  );
}
