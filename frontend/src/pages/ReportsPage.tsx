import { useQuery } from '@tanstack/react-query';
import { AlertCircle, RefreshCw } from 'lucide-react';
import { getReportSummary } from '@/api/governance';
import {
  ChartCard,
  DoughnutChart,
  HorizontalBarChart,
  OutcomeStackedCard,
} from '@/components/analytics/Charts';
import {
  APPROVAL_STATUS_META,
  buildDepartmentChartData,
  EMPLOYEE_STATUS_META,
  GRANT_STATUS_META,
  mapRecordToChartData,
  TASK_STATUS_META,
} from '@/components/analytics/chartColors';
import { Button, Skeleton, StatStrip, type StatItem } from '@/components/ui';

function BreakdownCard({ title, entries }: { title: string; entries: Record<string, number> }) {
  const pairs = Object.entries(entries);
  return (
    <section className="rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] shadow-xs">
      <h3 className="text-[0.9375rem] font-semibold text-primary-text">{title}</h3>
      {pairs.length === 0 ? (
        <p className="mt-[0.75rem] text-[0.875rem] text-secondary-text">No records available.</p>
      ) : (
        <dl className="mt-[0.75rem] space-y-[0.5rem] text-[0.875rem]">
          {pairs.map(([key, count]) => (
            <div
              key={key}
              className="border-border-light/60 flex items-center justify-between border-b pb-[0.375rem] last:border-0 last:pb-0"
            >
              <dt className="font-mono text-[0.8125rem] text-secondary-text">{key}</dt>
              <dd className="font-mono font-semibold tabular-nums text-primary-text">{count}</dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  );
}

/**
 * Database-backed operational summary reports with KPI strip, Visual Analytics charts,
 * and exact numerical breakdowns derived dynamically from MySQL records.
 */
export function ReportsPage() {
  const reportQuery = useQuery({
    queryKey: ['reports', 'summary'],
    queryFn: getReportSummary,
  });

  const data = reportQuery.data;

  const stats: StatItem[] = data
    ? [
        { label: 'Employees', value: String(data.totalEmployees) },
        { label: 'Approval Requests', value: String(data.totalApprovals) },
        { label: 'Access Grants', value: String(data.totalGrants) },
        { label: 'Provisioning Tasks', value: String(data.totalTasks) },
        { label: 'Open Residue', value: String(data.openResidueFindings) },
      ]
    : [];

  return (
    <div className="w-full space-y-[1.5rem]">
      <div className="flex flex-col justify-between gap-[1rem] sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">
            Compliance Reports
          </h1>
          <p className="mt-[0.25rem] text-[0.9375rem] text-secondary-text">
            Real-time lifecycle, approval, grant, and connector metrics calculated from MySQL.
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          isLoading={reportQuery.isFetching}
          onClick={() => void reportQuery.refetch()}
        >
          <RefreshCw className="h-[1rem] w-[1rem]" aria-hidden="true" />
          Refresh
        </Button>
      </div>

      {reportQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-[0.75rem] rounded-[0.5rem] border bg-status-failed-bg px-[1rem] py-[0.75rem] text-[0.875rem] text-status-failed-text"
        >
          <div className="flex items-center gap-[0.5rem]">
            <AlertCircle className="h-[1.125rem] w-[1.125rem] shrink-0" aria-hidden="true" />
            <span>
              {(reportQuery.error as Error | null)?.message || 'Failed to load report summary.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void reportQuery.refetch()}>
            Retry
          </Button>
        </div>
      )}

      {reportQuery.isLoading ? (
        <div className="space-y-[1.25rem]">
          <Skeleton className="h-[7.5rem] w-full rounded-[0.75rem]" />
          <div className="grid grid-cols-1 gap-[1.25rem] lg:grid-cols-2">
            <Skeleton className="h-[18rem] w-full rounded-[0.75rem]" />
            <Skeleton className="h-[18rem] w-full rounded-[0.75rem]" />
          </div>
        </div>
      ) : (
        data && (
          <>
            <StatStrip items={stats} className="lg:grid-cols-5" />

            {/* Visual Analytics Section */}
            <section aria-labelledby="reports-analytics-heading" className="space-y-[1rem]">
              <div>
                <h2
                  id="reports-analytics-heading"
                  className="text-[1.125rem] font-semibold text-primary-text"
                >
                  Visual Analytics
                </h2>
                <p className="mt-[0.125rem] text-[0.875rem] text-secondary-text">
                  Explore workforce, approval, access, and provisioning metrics.
                </p>
              </div>

              <div className="grid grid-cols-1 gap-[1.25rem] lg:grid-cols-2 xl:grid-cols-3">
                <ChartCard
                  title="Employees by status"
                  subtitle="Current lifecycle state of all employees"
                >
                  <DoughnutChart
                    items={mapRecordToChartData(data.employeesByStatus, EMPLOYEE_STATUS_META)}
                    centerTotal={data.totalEmployees}
                    centerLabel="employees"
                    ariaLabel="Employees by status doughnut chart"
                  />
                </ChartCard>

                <ChartCard title="Employees by department" subtitle="Headcount in each department">
                  <HorizontalBarChart
                    items={buildDepartmentChartData(data.employeesByDepartment)}
                    ariaLabel="Employees by department horizontal bar chart"
                  />
                </ChartCard>

                <ChartCard
                  title="Approvals by status"
                  subtitle="Manager decisions on access requests"
                >
                  <DoughnutChart
                    items={mapRecordToChartData(data.approvalsByStatus, APPROVAL_STATUS_META)}
                    centerTotal={data.totalApprovals}
                    centerLabel="requests"
                    ariaLabel="Approvals by status doughnut chart"
                  />
                </ChartCard>

                <ChartCard
                  title="Provisioning and connectors"
                  subtitle="Task outcomes and connector execution mode"
                >
                  <OutcomeStackedCard
                    tasks={mapRecordToChartData(data.tasksByStatus, TASK_STATUS_META)}
                    totalTasks={data.totalTasks}
                    connectorsReal={data.connectorsConfigured}
                    connectorsSimulated={data.connectorsSimulated}
                  />
                </ChartCard>

                <ChartCard
                  title="Access grants by status"
                  subtitle="Active and revoked entitlements recorded"
                >
                  <DoughnutChart
                    items={mapRecordToChartData(data.grantsByStatus, GRANT_STATUS_META)}
                    centerTotal={data.totalGrants}
                    centerLabel="grants"
                    ariaLabel="Access grants by status doughnut chart"
                  />
                </ChartCard>
              </div>
            </section>

            {/* Exact Numerical Breakdowns */}
            <div className="grid grid-cols-1 gap-[1rem] md:grid-cols-2 xl:grid-cols-4">
              <BreakdownCard title="Employees by Status" entries={data.employeesByStatus} />
              <BreakdownCard title="Employees by Department" entries={data.employeesByDepartment} />
              <BreakdownCard title="Approvals by Status" entries={data.approvalsByStatus} />
              <BreakdownCard
                title="Provisioning & Connectors"
                entries={{
                  ...data.tasksByStatus,
                  CONNECTORS_REAL: data.connectorsConfigured,
                  CONNECTORS_SIMULATED: data.connectorsSimulated,
                }}
              />
            </div>
          </>
        )
      )}
    </div>
  );
}
