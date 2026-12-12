import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { AccessPage } from '../AccessPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderAccess() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <AccessPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('AccessPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-admin', {
      id: 1,
      name: 'HR Admin',
      email: 'hr@ulo.local',
      role: 'HR_ADMIN',
    });
  });

  it('displays grants and retries DEAD provisioning task via POST /api/v1/provisioning/tasks/{id}/retry', async () => {
    const user = userEvent.setup();
    let retried = false;

    server.use(
      http.get(`${API_BASE}/api/v1/approvals`, () =>
        HttpResponse.json([
          {
            id: 99,
            employeeId: 5,
            employeeName: 'Priya Raghavan',
            employeeEmail: 'priya@company.dev',
            lifecycleAction: 'MOVER',
            status: 'EXPIRED',
            planVersion: 1,
            plan: {
              matchedPolicies: [],
              missingFields: [],
              actions: [
                { app: 'GITHUB', type: 'ADD_TO_TEAM', params: { team: 'eng-core' }, reasons: [] },
              ],
              requiresApproval: true,
              approverRole: 'MANAGER',
              notes: [],
            },
            requestedByName: 'Kavya Menon',
            approverName: null,
            decisionReason: 'Project repository contributor access',
            expiresAt: '2026-12-01T10:00:00Z',
            decidedAt: '2026-12-01T10:01:00Z',
            createdAt: '2026-11-29T10:00:00Z',
          },
        ]),
      ),
      http.get(`${API_BASE}/api/v1/grants`, () =>
        HttpResponse.json([
          {
            id: 1,
            employeeId: 5,
            employeeName: 'Priya Raghavan',
            employeeEmail: 'priya@company.dev',
            targetSystem: 'GITHUB',
            entitlementKey: 'eng-core',
            externalAccountId: 'priya-gh',
            status: 'ACTIVE',
            grantedAt: '2026-11-29T10:00:00Z',
            expiresAt: null,
            revokedAt: null,
          },
        ]),
      ),
      http.get(`${API_BASE}/api/v1/provisioning/tasks`, () =>
        HttpResponse.json([
          {
            id: 42,
            employeeId: 5,
            employeeName: 'Priya Raghavan',
            employeeEmail: 'priya@company.dev',
            approvalRequestId: null,
            targetSystem: 'DISCORD',
            operation: 'ASSIGN_ROLE',
            entitlementKey: 'dev-role',
            status: retried ? 'PENDING' : 'DEAD',
            attemptCount: 3,
            maxAttempts: 3,
            errorCode: 'HTTP_429',
            errorMessage: 'Rate limited',
            planVersion: 1,
            nextRetryAt: null,
            executedAt: null,
            createdAt: '2026-11-29T10:00:00Z',
          },
        ]),
      ),
      http.post(`${API_BASE}/api/v1/provisioning/tasks/42/retry`, () => {
        retried = true;
        return HttpResponse.json({ id: 42, status: 'PENDING' });
      }),
    );

    renderAccess();

    expect(await screen.findByText('eng-core')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Expired requests/i }));
    expect(await screen.findByText('Expired (Not Granted)')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Access grants/i }));
    await user.click(await screen.findByRole('button', { name: /Remove access/i }));
    expect(await screen.findByText('Remove Access?')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Cancel' }));

    await user.click(screen.getByRole('tab', { name: /Provisioning queue/i }));

    expect(await screen.findByText('dev-role')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retry task 42' }));

    await waitFor(() => {
      expect(retried).toBe(true);
    });
  });

  it('displays SIMULATED_ASSIGNED, COMPLETED, and SIMULATED labels for simulated Discord provisioning', async () => {
    const user = userEvent.setup();

    server.use(
      http.get(`${API_BASE}/api/v1/grants`, () =>
        HttpResponse.json([
          {
            id: 22,
            employeeId: 10,
            employeeName: 'Sim Joiner',
            employeeEmail: 'sim.joiner@technova.example',
            targetSystem: 'DISCORD',
            entitlementKey: 'dev-role',
            externalAccountId: 'DEMO-SIMULATED:discord-tn-sim-1',
            status: 'ACTIVE',
            grantedAt: '2026-12-12T10:00:00Z',
            expiresAt: null,
            revokedAt: null,
            executionMode: 'SIMULATED',
            simulatedRoleStatus: 'SIMULATED_ASSIGNED',
          },
        ]),
      ),
      http.get(`${API_BASE}/api/v1/approvals/expired`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/provisioning/tasks`, () =>
        HttpResponse.json([
          {
            id: 77,
            employeeId: 10,
            employeeName: 'Sim Joiner',
            employeeEmail: 'sim.joiner@technova.example',
            approvalRequestId: 5,
            targetSystem: 'DISCORD',
            operation: 'ASSIGN_ROLE',
            entitlementKey: 'dev-role',
            status: 'DONE',
            attemptCount: 1,
            maxAttempts: 3,
            errorCode: null,
            errorMessage: null,
            planVersion: 1,
            executionMode: 'SIMULATED',
            nextRetryAt: null,
            executedAt: '2026-12-12T10:00:00Z',
            createdAt: '2026-12-12T10:00:00Z',
          },
        ]),
      ),
    );

    renderAccess();

    expect(await screen.findByText('SIMULATED_ASSIGNED')).toBeInTheDocument();
    expect(screen.getByText('SIMULATED')).toBeInTheDocument();
    expect(screen.getByText(/no real DISCORD role was changed/i)).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Provisioning queue/i }));
    expect(await screen.findByText('COMPLETED')).toBeInTheDocument();
    expect(screen.getByText(/no live DISCORD API call made/i)).toBeInTheDocument();
  });
});
