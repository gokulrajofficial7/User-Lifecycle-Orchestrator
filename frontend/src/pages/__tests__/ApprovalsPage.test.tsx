import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { ApprovalsPage } from '../ApprovalsPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderApprovals() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <ApprovalsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const SAMPLE_APPROVAL = {
  id: 11,
  employeeId: 5,
  employeeName: 'Karthik Venkatesh',
  employeeEmail: 'karthik@company.dev',
  lifecycleAction: 'JOINER',
  status: 'PENDING',
  planVersion: 1,
  plan: {
    matchedPolicies: [{ id: 1, name: 'Eng', priority: 1 }],
    unmatchedPolicies: [],
    actions: [
      {
        app: 'GITHUB',
        type: 'ADD_TO_TEAM',
        params: { teamSlug: 'platform-eng' },
        sourcePolicyIds: [1],
      },
    ],
    requiresApproval: true,
    defaultExpiryDays: 90,
    warnings: [],
  },
  requestedByName: 'HR Admin',
  approverName: null,
  decisionReason: null,
  expiresAt: '2026-12-05T00:00:00Z',
  decidedAt: null,
  createdAt: '2026-11-29T00:00:00Z',
  provisioningStatus: 'NONE',
  linkedGrants: [],
  availableActions: ['APPROVE', 'REJECT'],
};

describe('ApprovalsPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Rohit Shah',
      email: 'rohit@company.dev',
      role: 'MANAGER',
    });
  });

  it('lists approvals, opens detail drawer, and approves pending request', async () => {
    const user = userEvent.setup();
    let approved = false;

    server.use(
      http.get(`${API_BASE}/api/v1/approvals`, () =>
        HttpResponse.json([
          {
            ...SAMPLE_APPROVAL,
            status: approved ? 'APPROVED' : 'PENDING',
            provisioningStatus: approved ? 'PENDING' : 'NONE',
            availableActions: approved ? ['CANCEL_APPROVAL'] : ['APPROVE', 'REJECT'],
          },
        ]),
      ),
      http.post(`${API_BASE}/api/v1/approvals/11/approve`, () => {
        approved = true;
        return HttpResponse.json({
          ...SAMPLE_APPROVAL,
          status: 'APPROVED',
          provisioningStatus: 'PENDING',
          availableActions: ['CANCEL_APPROVAL'],
        });
      }),
    );

    renderApprovals();

    expect(await screen.findByText('Karthik Venkatesh')).toBeInTheDocument();
    await user.click(screen.getByText('Karthik Venkatesh'));
    expect(await screen.findByText('ADD_TO_TEAM')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /delete/i })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Approve' }));
    await user.click(screen.getByRole('button', { name: 'Confirm approval' }));

    await waitFor(() => {
      expect(approved).toBe(true);
    });
    expect(await screen.findByRole('button', { name: 'Cancel Approval' })).toBeInTheDocument();
  });

  it('allows cancelling an approved unprovisioned request via Cancel Approved Request dialog', async () => {
    const user = userEvent.setup();
    let cancelled = false;

    server.use(
      http.get(`${API_BASE}/api/v1/approvals`, () =>
        HttpResponse.json([
          {
            ...SAMPLE_APPROVAL,
            status: cancelled ? 'CANCELLED' : 'APPROVED',
            provisioningStatus: cancelled ? 'CANCELLED' : 'PENDING',
            availableActions: cancelled ? [] : ['CANCEL_APPROVAL'],
          },
        ]),
      ),
      http.post(`${API_BASE}/api/v1/approvals/11/cancel`, () => {
        cancelled = true;
        return HttpResponse.json({
          ...SAMPLE_APPROVAL,
          status: 'CANCELLED',
          provisioningStatus: 'CANCELLED',
          availableActions: [],
        });
      }),
    );

    renderApprovals();
    await user.click(await screen.findByText('Karthik Venkatesh'));
    await user.click(await screen.findByRole('button', { name: 'Cancel Approval' }));

    expect(await screen.findByText('Cancel Approved Request?')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirm cancellation' }));

    await waitFor(() => {
      expect(cancelled).toBe(true);
    });
    expect(screen.queryByRole('button', { name: 'Cancel Approval' })).not.toBeInTheDocument();
  });

  it('shows Revoke Access for ACTIVE grant, validates reason, and handles permission error', async () => {
    const user = userEvent.setup();
    let revokeCalls = 0;
    let shouldFailForbidden = true;

    const approvedWithActiveGrant = {
      ...SAMPLE_APPROVAL,
      status: 'APPROVED',
      provisioningStatus: 'DONE',
      linkedGrants: [
        {
          id: 91,
          targetSystem: 'GITHUB',
          entitlementKey: 'platform-eng',
          status: 'ACTIVE',
          revocationStatus: 'NONE',
          revocationTaskId: null,
          revocationReason: null,
        },
      ],
      availableActions: ['REVOKE_ACCESS'],
    };

    server.use(
      http.get(`${API_BASE}/api/v1/approvals`, () =>
        HttpResponse.json([approvedWithActiveGrant]),
      ),
      http.get(`${API_BASE}/api/v1/approvals/11`, () =>
        HttpResponse.json({
          ...approvedWithActiveGrant,
          linkedGrants: [
            {
              ...approvedWithActiveGrant.linkedGrants[0],
              revocationStatus: 'QUEUED',
            },
          ],
          availableActions: [],
        }),
      ),
      http.post(`${API_BASE}/api/v1/grants/91/revoke`, () => {
        revokeCalls += 1;
        if (shouldFailForbidden) {
          return HttpResponse.json(
            { status: 403, detail: 'Manager cannot revoke outside direct reports.' },
            { status: 403 },
          );
        }
        return HttpResponse.json({
          id: 91,
          employeeId: 5,
          employeeName: 'Karthik Venkatesh',
          employeeEmail: 'karthik@company.dev',
          targetSystem: 'GITHUB',
          entitlementKey: 'platform-eng',
          externalAccountId: null,
          status: 'ACTIVE',
          grantedAt: '2026-11-29T00:00:00Z',
          expiresAt: null,
          revokedAt: null,
          revocationStatus: 'QUEUED',
        });
      }),
    );

    renderApprovals();
    await user.click(await screen.findByText('Karthik Venkatesh'));

    const revokeButtons = await screen.findAllByRole('button', { name: 'Revoke Access' });
    expect(revokeButtons.length).toBeGreaterThan(0);
    await user.click(revokeButtons[0]!);

    expect(await screen.findByText('Revoke Employee Access?')).toBeInTheDocument();
    expect(screen.getByText(/Revoke GITHUB \(platform-eng\)/)).toBeInTheDocument();

    // Validation blocks empty reason
    await user.click(screen.getByRole('button', { name: 'Confirm revocation' }));
    expect(
      await screen.findByText('Please provide a revocation reason (at least 3 characters).'),
    ).toBeInTheDocument();
    expect(revokeCalls).toBe(0);

    // 403 error is shown clearly
    await user.type(screen.getByLabelText(/Revocation reason/i), 'Role changed');
    await user.click(screen.getByRole('button', { name: 'Confirm revocation' }));
    expect(
      await screen.findByText('Manager cannot revoke outside direct reports.'),
    ).toBeInTheDocument();

    // Retry succeeds and hides duplicate Revoke button
    shouldFailForbidden = false;
    await user.click(screen.getByRole('button', { name: 'Confirm revocation' }));
    await waitFor(() => {
      expect(revokeCalls).toBe(2);
    });
    expect(await screen.findByText('Revocation Queued')).toBeInTheDocument();
  });

  it('hides cancel when provisioning is RUNNING and shows Cancel Invitation for PENDING_USER', async () => {
    const user = userEvent.setup();
    useAuthStore.getState().setSession('jwt-hr', {
      id: 1,
      name: 'Kavya Menon',
      email: 'hr@company.dev',
      role: 'HR_ADMIN',
    });

    server.use(
      http.get(`${API_BASE}/api/v1/approvals`, () =>
        HttpResponse.json([
          {
            ...SAMPLE_APPROVAL,
            id: 21,
            employeeName: 'Running Emp',
            status: 'APPROVED',
            provisioningStatus: 'RUNNING',
            availableActions: ['PROVISIONING_RUNNING'],
          },
          {
            ...SAMPLE_APPROVAL,
            id: 22,
            employeeName: 'Pending User Emp',
            status: 'APPROVED',
            provisioningStatus: 'DONE',
            linkedGrants: [
              {
                id: 99,
                targetSystem: 'DISCORD',
                entitlementKey: 'engineering',
                status: 'PENDING_USER',
                revocationStatus: 'NONE',
                revocationTaskId: null,
                revocationReason: null,
              },
            ],
            availableActions: ['CANCEL_INVITATION'],
          },
        ]),
      ),
    );

    renderApprovals();
    await user.click(await screen.findByText('Running Emp'));
    expect(
      await screen.findByText(/Provisioning is currently running/i),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cancel Approval' })).not.toBeInTheDocument();

    await user.click(screen.getByText('Pending User Emp'));
    expect(await screen.findAllByRole('button', { name: 'Cancel Invitation' })).toHaveLength(2);
  });
});
