import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { PoliciesPage } from '../PoliciesPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderPolicies() {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <PoliciesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const SAMPLE_POLICY = {
  id: 1,
  name: 'Eng Joiner Policy',
  trigger: 'JOINER',
  conditions: {
    all: [{ field: 'department', op: 'EQ', value: 'Engineering' }],
    any: [],
  },
  actions: [{ app: 'GITHUB', type: 'ADD_TO_TEAM', params: { teamSlug: 'eng-core' } }],
  requiresApproval: true,
  approver: 'MANAGER',
  defaultExpiryDays: 90,
  priority: 1,
  enabled: true,
  version: 0,
  createdAt: '2026-11-29T00:00:00Z',
  updatedAt: '2026-11-29T00:00:00Z',
};

describe('PoliciesPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-admin', {
      id: 1,
      name: 'HR Admin',
      email: 'hr@ulo.local',
      role: 'HR_ADMIN',
    });
  });

  it('lists policies and toggles policy status via POST /api/v1/policies/{id}/toggle', async () => {
    const user = userEvent.setup();
    let enabled = true;

    server.use(
      http.get(`${API_BASE}/api/v1/policies`, () =>
        HttpResponse.json([{ ...SAMPLE_POLICY, enabled }]),
      ),
      http.post(`${API_BASE}/api/v1/policies/1/toggle`, () => {
        enabled = !enabled;
        return HttpResponse.json({ ...SAMPLE_POLICY, enabled });
      }),
    );

    renderPolicies();

    expect(await screen.findByText('Eng Joiner Policy')).toBeInTheDocument();
    expect(screen.getByText('Enabled')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Disable Eng Joiner Policy' }));

    await waitFor(() => {
      expect(enabled).toBe(false);
    });
  });

  it('creates a new policy via POST /api/v1/policies', async () => {
    const user = userEvent.setup();
    let postedBody: unknown = null;

    server.use(
      http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([])),
      http.post(`${API_BASE}/api/v1/policies`, async ({ request }) => {
        postedBody = await request.json();
        return HttpResponse.json(SAMPLE_POLICY, { status: 201 });
      }),
    );

    renderPolicies();

    await user.click(await screen.findByRole('button', { name: /New policy/i }));
    await user.type(screen.getByLabelText('Policy name'), 'Intern Access');
    await user.type(screen.getByLabelText('Action 1 parameter'), 'interns');
    await user.click(screen.getByRole('button', { name: 'Create policy' }));

    await waitFor(() => {
      expect(postedBody).toMatchObject({
        name: 'Intern Access',
        trigger: 'JOINER',
        actions: [{ app: 'GITHUB', type: 'ADD_TO_TEAM', params: { teamSlug: 'interns' } }],
      });
    });
  });

  it('hides policy mutation controls for MANAGER users', async () => {
    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Manager',
      email: 'mgr@ulo.local',
      role: 'MANAGER',
    });

    server.use(http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([SAMPLE_POLICY])));

    renderPolicies();

    expect(await screen.findByText('Eng Joiner Policy')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /New policy/i })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: /Edit Eng Joiner Policy/i }),
    ).not.toBeInTheDocument();
  });

  it('runs read-only dry-run simulation via POST /api/v1/policies/simulate and validates inputs', async () => {
    const user = userEvent.setup();
    let simulateCalls = 0;

    server.use(
      http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([SAMPLE_POLICY])),
      http.post(`${API_BASE}/api/v1/policies/simulate`, async ({ request }) => {
        simulateCalls += 1;
        const body = (await request.json()) as {
          trigger: string;
          employee: { department: string };
        };
        expect(body.trigger).toBe('JOINER');
        expect(body.employee.department).toBe('Engineering');
        return HttpResponse.json({
          matchedPolicies: [{ id: 1, name: 'Eng Joiner Policy', priority: 1 }],
          unmatchedPolicies: [{ id: 2, name: 'Finance Rule', reason: 'Department mismatch' }],
          actions: [
            {
              app: 'GITHUB',
              type: 'ADD_TO_TEAM',
              params: { teamSlug: 'eng-core' },
              sourcePolicyIds: [1],
            },
          ],
          requiresApproval: true,
          defaultExpiryDays: 90,
          warnings: [],
        });
      }),
    );

    renderPolicies();

    await user.click(await screen.findByRole('tab', { name: /Dry-run simulation/i }));
    expect(screen.getByText(/Read-only simulation/i)).toBeInTheDocument();

    // Validation before API call
    await user.click(screen.getByRole('button', { name: /Run dry-run simulation/i }));
    expect(await screen.findByText('Department is required')).toBeInTheDocument();
    expect(simulateCalls).toBe(0);

    await user.type(screen.getByLabelText('Department'), 'Engineering');
    await user.type(screen.getByLabelText('Job role'), 'Backend Engineer');
    await user.type(screen.getByLabelText('Location'), 'Remote');
    await user.click(screen.getByRole('button', { name: /Run dry-run simulation/i }));

    expect(await screen.findByText('Eng Joiner Policy')).toBeInTheDocument();
    expect(screen.getByText('ADD_TO_TEAM')).toBeInTheDocument();
    expect(screen.getByText('Department mismatch')).toBeInTheDocument();
    expect(simulateCalls).toBe(1);
  });
});
