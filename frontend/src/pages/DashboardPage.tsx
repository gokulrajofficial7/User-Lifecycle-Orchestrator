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
import {
  ChartCard,
  DoughnutChart,
  HorizontalBarChart,
  VerticalBarChart,
  type ChartDatum,
} from '@/components/analytics/Charts';
import {
  buildDepartmentChartData,
  EMPLOYEE_STATUS_META,
  mapRecordToChartData,
} from '@/components/analytics/chartColors';
import { buttonLinkClasses } from '@/components/ui/buttonStyles';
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
        onClick: () => navigate('/people'),
      },
      {
        label: 'Active policies',
        value: enabledPolicies !== undefined ? String(enabledPolicies) : '—',
        hint: policiesQuery.data ? `${policies.length} total configured` : 'Loading...',
        onClick: () => navigate('/policies'),
      },
      {
        label: 'Draft / pending',
        value: pendingOrDraft !== undefined ? String(pendingOrDraft) : '—',
        hint: 'Awaiting onboarding or review',
        onClick: () => navigate('/people?status=DRAFT'),
      },
      {
        label: 'Expiring in 7 days',
        value: expiringSoon !== undefined ? String(expiringSoon) : '—',
        hint: 'Based on employee expiry dates',
        onClick: () => navigate('/access'),
      },
    ];
  }, [employees, employeesQuery.data, navigate, policies, policiesQuery.data]);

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

  const statusChartData: ChartDatum[] = useMemo(() => {
    const counts: Record<string, number> = {};
    for (const emp of employees) {
      counts[emp.status] = (counts[emp.status] ?? 0) + 1;
    }
    return mapRecordToChartData(counts, EMPLOYEE_STATUS_META);
  }, [employees]);

  const departmentChartData: ChartDatum[] = useMemo(() => {
    const counts: Record<string, number> = {};
    for (const emp of employees) {
      const dept = emp.department?.trim() || 'Unassigned';
      counts[dept] = (counts[dept] ?? 0) + 1;
    }
    return buildDepartmentChartData(counts);
  }, [employees]);

  const policyTriggerData: ChartDatum[] = useMemo(() => {
    const triggers: Array<{ key: string; label: string; color: string }> = [
      { key: 'JOINER', label: 'Joiner', color: 'var(--color-accent-teal)' },
      { key: 'MOVER', label: 'Mover', color: 'var(--color-status-pending-dot)' },
      { key: 'LEAVER', label: 'Leaver', color: 'var(--color-status-revoking-dot)' },
    ];
    return triggers.map((t) => ({
      ...t,
      value: policies.filter((p) => p.trigger === t.key && p.enabled).length,
    }));
  }, [policies]);

  const attentionChartData: ChartDatum[] = useMemo(
    () => [
      {
        key: 'DRAFT',
        label: 'Draft employees',
        value: employees.filter((e) => e.status === 'DRAFT').length,
        color: 'var(--color-status-revoked-dot)',
      },
      {
        key: 'PARTIAL_FAILURE',
        label: 'Partial failures',
        value: employees.filter((e) => e.status === 'PARTIAL_FAILURE').length,
        color: 'var(--color-status-failed-dot)',
      },
      {
        key: 'CHANGE_REQUIRES_REVIEW',
        label: 'Change review',
        value: employees.filter((e) => e.status === 'CHANGE_REQUIRES_REVIEW').length,
        color: 'var(--color-status-pending-dot)',
      },
      {
        key: 'EXPIRING_7D',
        label: 'Expiring in 7 days',
        value: employees.filter((e) => isExpiringWithinDays(e.expiryDate, 7)).length,
        color: 'var(--color-status-revoking-dot)',
      },
    ],
    [employees],
  );

  const previewColumns: DataTableColumn<EmployeeDto>[] = [
    {
      key: 'person',
      header: 'Person',
      render: (emp) => (
        <div className="flex items-center gap-2.5">
          <span className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-canvas font-mono text-[0.8125rem] font-medium text-secondary-text">
            {getInitials(emp.name)}
          </span>
          <div className="min-w-0">
            <p className="truncate font-medium text-primary-text">{emp.name}</p>
            <p className="truncate text-[0.8125rem] text-secondary-text">{emp.email}</p>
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
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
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
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Dashboard</h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Derived from live employee and policy records.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Link to="/policies?tab=simulate" className={buttonLinkClasses('secondary', 'sm')}>
            <Play className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Dry-run a policy</span>
          </Link>
          <Link to="/people?new=1" className={buttonLinkClasses('primary', 'sm')}>
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>New employee</span>
          </Link>
        </div>
      </div>

      {/* Error Banner */}
      {hasError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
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

      {/* Lifecycle Analytics */}
      <section aria-labelledby="dashboard-analytics-heading" className="space-y-[1rem]">
        <div>
          <h2
            id="dashboard-analytics-heading"
            className="text-[1.125rem] font-semibold text-primary-text"
          >
            Lifecycle Analytics
          </h2>
          <p className="mt-[0.125rem] text-[0.875rem] text-secondary-text">
            Visual overview of employee lifecycle activity and access distribution.
          </p>
        </div>

        {employeesQuery.isLoading ? (
          <div className="grid grid-cols-1 gap-[1.25rem] lg:grid-cols-2">
            <Skeleton className="h-[18rem] w-full rounded-[0.75rem]" />
            <Skeleton className="h-[18rem] w-full rounded-[0.75rem]" />
            <Skeleton className="h-[16rem] w-full rounded-[0.75rem]" />
            <Skeleton className="h-[16rem] w-full rounded-[0.75rem]" />
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-[1.25rem] lg:grid-cols-2">
            <ChartCard
              title="Employee lifecycle status"
              subtitle="Distribution of current employee records by lifecycle state"
            >
              <DoughnutChart
                items={statusChartData}
                centerTotal={employees.length}
                centerLabel="employees"
                ariaLabel="Employee lifecycle status doughnut chart"
              />
            </ChartCard>

            <ChartCard
              title="Employees by department"
              subtitle="Headcount breakdown across workspace departments"
            >
              <HorizontalBarChart
                items={departmentChartData}
                ariaLabel="Employees by department horizontal bar chart"
              />
            </ChartCard>

            <ChartCard
              title="Active policies by trigger"
              subtitle="Enabled rules configured per Joiner, Mover, and Leaver stage"
            >
              <VerticalBarChart
                items={policyTriggerData}
                ariaLabel="Active policies by lifecycle trigger bar chart"
              />
            </ChartCard>

            <ChartCard
              title="Attention overview"
              subtitle="Records currently requiring onboarding, remediation, or expiry review"
            >
              <HorizontalBarChart
                items={attentionChartData}
                ariaLabel="Attention overview bar chart"
              />
            </ChartCard>
          </div>
        )}
      </section>

      {/* Middle 2-column grid */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <section className="rounded-md border border-border-light bg-surface shadow-xs lg:col-span-7">
          <div className="flex items-center justify-between border-b border-border-light px-5 py-3.5">
            <h2 className="text-[1.125rem] font-bold text-primary-text">Lifecycle feed</h2>
            <Link
              to="/audit"
              className="text-[0.8125rem] font-medium text-accent-teal hover:underline"
            >
              Open audit log
            </Link>
          </div>
          <div className="p-5">
            <EmptyState
              title="Review full lifecycle trail in Audit Log & Workflows"
              description="All Joiner, Mover, Leaver, approval, and provisioning events are persisted and SHA-256 hash-chained."
            />
          </div>
        </section>

        <section className="rounded-md border border-border-light bg-surface shadow-xs lg:col-span-5">
          <div className="flex items-center justify-between border-b border-border-light px-5 py-3.5">
            <h2 className="text-[1.125rem] font-bold text-primary-text">Needs attention</h2>
            <span className="rounded-full bg-canvas px-2.5 py-0.5 font-mono text-[0.8125rem] tabular-nums text-secondary-text">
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
                    className="flex items-center justify-between gap-3 px-4 py-3 text-[0.8125rem]"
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
          <h2 className="text-[0.875rem] font-semibold text-primary-text">People</h2>
          <Link
            to="/people"
            className="text-[0.8125rem] font-medium text-status-syncing-text hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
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
