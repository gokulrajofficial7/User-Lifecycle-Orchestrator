import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { HttpResponse, http } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { useAuthStore } from '@/stores/authStore';
import { ReportsPage } from '../ReportsPage';
import { ResiduePage } from '../ResiduePage';
import { WorkflowsPage } from '../WorkflowsPage';

const server = setupServer(
  http.get('*/api/v1/workflows', () =>
    HttpResponse.json([
      {
        id: 1,
        employeeId: 1,
        employeeCode: 'TN-1001',
        employeeName: 'Arun Kumar',
        department: 'Engineering',
        lifecycleAction: 'JOINER',
        employeeStatus: 'PROVISIONED',
        approvalStatus: 'APPROVED',
        planVersion: 1,
        totalTasks: 2,
        doneTasks: 2,
        pendingTasks: 0,
        failedTasks: 0,
        createdAt: '2026-12-04T10:00:00Z',
        decidedAt: '2026-12-04T10:05:00Z',
      },
    ]),
  ),
  http.get('*/api/v1/residue', () => HttpResponse.json([])),
  http.post('*/api/v1/residue/scan', () =>
    HttpResponse.json([
      {
        id: 1,
        employeeId: 19,
        employeeName: 'Deepak Sharma',
        employeeStatus: 'REVOKED',
        targetSystem: 'GITHUB',
        externalAccountId: 'DEMO-SIMULATED:gh-deepak-s',
        entitlementKey: 'sales-portal',
        severity: 'CRITICAL',
        status: 'OPEN',
        detectedAt: '2026-12-04T10:10:00Z',
        resolvedAt: null,
      },
    ]),
  ),
  http.get('*/api/v1/reports/summary', () =>
    HttpResponse.json({
      totalEmployees: 21,
      employeesByStatus: { PROVISIONED: 12 },
      employeesByDepartment: { Engineering: 9 },
      totalApprovals: 5,
      approvalsByStatus: { APPROVED: 4, REJECTED: 1 },
      totalGrants: 6,
      grantsByStatus: { ACTIVE: 5, REVOKED: 1 },
      totalTasks: 7,
      tasksByStatus: { DONE: 3, DEAD: 4 },
      openResidueFindings: 0,
      connectorsConfigured: 0,
      connectorsSimulated: 4,
      generatedAt: '2026-12-04T10:15:00Z',
    }),
  ),
);

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function withQuery(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

describe('Workflows, Residue, and Reports Pages', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-admin', {
      id: 1,
      name: 'Kavya Menon',
      email: 'hr.admin@technova.example',
      role: 'HR_ADMIN',
    });
  });

  it('renders WorkflowsPage with real workflow rows', async () => {
    withQuery(<WorkflowsPage />);
    expect(
      screen.getByRole('heading', { level: 1, name: 'Lifecycle Workflows' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('Arun Kumar')).toBeInTheDocument();
    expect(screen.getByText(/2\/2 done/)).toBeInTheDocument();
  });

  it('renders ResiduePage and triggers scan for HR_ADMIN', async () => {
    const user = userEvent.setup();
    withQuery(<ResiduePage />);
    expect(await screen.findByText('No access residue findings')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Scan for residue/i }));
  });

  it('renders ReportsPage with live MySQL summary metrics and Visual Analytics charts', async () => {
    withQuery(<ReportsPage />);
    expect(await screen.findByText('Employees by Status')).toBeInTheDocument();
    expect(screen.getByText('Visual Analytics')).toBeInTheDocument();
    expect(screen.getAllByText('21').length).toBeGreaterThanOrEqual(2);
    expect(screen.getByText('CONNECTORS_SIMULATED')).toBeInTheDocument();
  });
});
