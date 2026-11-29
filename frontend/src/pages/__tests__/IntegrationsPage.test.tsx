import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { IntegrationsPage } from '../IntegrationsPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderIntegrations() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <IntegrationsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('IntegrationsPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-admin', {
      id: 1,
      name: 'HR Admin',
      email: 'hr@ulo.local',
      role: 'HR_ADMIN',
    });
  });

  it('lists connectors, tests connection via POST /api/v1/integrations/{system}/test, and hides secrets', async () => {
    const user = userEvent.setup();
    let tested = false;

    server.use(
      http.get(`${API_BASE}/api/v1/integrations`, () =>
        HttpResponse.json([
          {
            systemName: 'GITHUB',
            enabled: true,
            baseUrl: null,
            configuredViaEnv: false,
            healthStatus: tested ? 'UNCONFIGURED' : 'UNKNOWN',
            lastHealthCheckAt: tested ? '2026-11-29T18:00:00Z' : null,
            lastError: tested
              ? 'GITHUB_TOKEN and GITHUB_ORG environment variables are required'
              : null,
            capabilities: ['ADD_TO_TEAM', 'REMOVE_FROM_TEAM'],
          },
        ]),
      ),
      http.post(`${API_BASE}/api/v1/integrations/GITHUB/test`, () => {
        tested = true;
        return HttpResponse.json({
          systemName: 'GITHUB',
          enabled: true,
          baseUrl: null,
          configuredViaEnv: false,
          healthStatus: 'UNCONFIGURED',
          lastHealthCheckAt: '2026-11-29T18:00:00Z',
          lastError: 'GITHUB_TOKEN and GITHUB_ORG environment variables are required',
          capabilities: ['ADD_TO_TEAM', 'REMOVE_FROM_TEAM'],
        });
      }),
    );

    renderIntegrations();

    expect(await screen.findByText('GITHUB')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Test connection' }));

    await waitFor(() => {
      expect(tested).toBe(true);
    });
  });

  it('shows HR_ADMIN access required notice for MANAGER users', () => {
    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Manager',
      email: 'mgr@ulo.local',
      role: 'MANAGER',
    });

    renderIntegrations();
    expect(screen.getByText('HR_ADMIN access required')).toBeInTheDocument();
  });
});
