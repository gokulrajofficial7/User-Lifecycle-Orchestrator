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

    server.use(
      http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([SAMPLE_POLICY])),
    );

    renderPolicies();

    expect(await screen.findByText('Eng Joiner Policy')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /New policy/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Edit Eng Joiner Policy/i })).not.toBeInTheDocument();
  });
});
