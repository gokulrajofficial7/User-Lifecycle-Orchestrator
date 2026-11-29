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
        HttpResponse.json([{ ...SAMPLE_APPROVAL, status: approved ? 'APPROVED' : 'PENDING' }]),
      ),
      http.post(`${API_BASE}/api/v1/approvals/11/approve`, () => {
        approved = true;
        return HttpResponse.json({ ...SAMPLE_APPROVAL, status: 'APPROVED' });
      }),
    );

    renderApprovals();

    expect(await screen.findByText('Karthik Venkatesh')).toBeInTheDocument();
    await user.click(screen.getByText('Karthik Venkatesh'));
    expect(await screen.findByText('ADD_TO_TEAM')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Approve' }));
    await user.click(screen.getByRole('button', { name: 'Confirm approval' }));

    await waitFor(() => {
      expect(approved).toBe(true);
    });
  });
});
