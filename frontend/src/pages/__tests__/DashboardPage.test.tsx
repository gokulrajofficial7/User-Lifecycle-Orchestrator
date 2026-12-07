import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { DashboardPage } from '../DashboardPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderDashboard() {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <DashboardPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('DashboardPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-token', {
      id: 1,
      name: 'HR Admin',
      email: 'hr@ulo.local',
      role: 'HR_ADMIN',
    });
  });

  it('derives real stats and people preview from backend APIs without fake metrics', async () => {
    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({
          content: [
            {
              id: 10,
              name: 'Priya Raghavan',
              email: 'priya@company.dev',
              githubUsername: 'priya-r',
              discordId: null,
              department: 'Engineering',
              jobRole: 'Backend Engineer',
              employmentType: 'FULL_TIME',
              location: 'Bangalore',
              managerId: 2,
              managerName: 'Rohit Shah',
              status: 'DRAFT',
              startDate: '2026-12-01',
              expiryDate: null,
            },
          ],
          page: 0,
          size: 100,
          totalElements: 1,
          totalPages: 1,
        }),
      ),
      http.get(`${API_BASE}/api/v1/policies`, () =>
        HttpResponse.json([
          {
            id: 1,
            name: 'Eng Policy',
            trigger: 'JOINER',
            conditions: { all: [], any: [] },
            actions: [{ app: 'GITHUB', type: 'ADD_TO_TEAM', params: { teamSlug: 'eng' } }],
            requiresApproval: true,
            approver: 'MANAGER',
            defaultExpiryDays: 90,
            priority: 1,
            enabled: true,
            version: 0,
            createdAt: '2026-11-29T00:00:00Z',
            updatedAt: '2026-11-29T00:00:00Z',
          },
        ]),
      ),
    );

    renderDashboard();

    await waitFor(() => {
      expect(screen.getAllByText('Priya Raghavan').length).toBeGreaterThanOrEqual(1);
    });
    expect(screen.getByText('Backend Engineer')).toBeInTheDocument();
    expect(
      screen.getByText('Review full lifecycle trail in Audit Log & Workflows'),
    ).toBeInTheDocument();
  });

  it('displays error banner with retry when backend fails', async () => {
    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({ detail: 'Service unavailable' }, { status: 503 }),
      ),
      http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([])),
    );

    renderDashboard();

    expect(await screen.findByRole('alert')).toHaveTextContent('Service unavailable');
    expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument();
  });
});
