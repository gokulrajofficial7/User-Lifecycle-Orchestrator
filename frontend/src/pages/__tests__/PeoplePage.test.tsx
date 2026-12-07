import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { PeoplePage } from '../PeoplePage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderPeople() {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>
        <PeoplePage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const SAMPLE_EMPLOYEES = [
  {
    id: 1,
    name: 'Arjun Nair',
    email: 'arjun@company.dev',
    githubUsername: 'arjun-nair',
    discordId: 'arjun#1234',
    department: 'Engineering',
    jobRole: 'Backend Engineer',
    employmentType: 'CONTRACTOR',
    location: 'Remote',
    managerId: 2,
    managerName: 'Rohit Shah',
    status: 'DRAFT',
    startDate: '2026-12-01',
    expiryDate: '2027-03-01',
  },
];

describe('PeoplePage and Employee Forms', () => {
  beforeEach(() => {
    useAuthStore.getState().setSession('jwt-token', {
      id: 1,
      name: 'HR Admin',
      email: 'hr@ulo.local',
      role: 'HR_ADMIN',
    });
    server.use(
      http.get(`${API_BASE}/api/v1/users/managers`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/grants`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/provisioning/tasks`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/approvals`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/audit/logs`, () =>
        HttpResponse.json({ content: [], page: 0, size: 8, totalElements: 0, totalPages: 0 }),
      ),
    );
  });

  it('renders directory, opens 520px drawer on row click, and deletes DRAFT employee via ConfirmDialog', async () => {
    const user = userEvent.setup();
    let deleted = false;

    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({
          content: deleted ? [] : SAMPLE_EMPLOYEES,
          page: 0,
          size: 20,
          totalElements: deleted ? 0 : 1,
          totalPages: deleted ? 0 : 1,
        }),
      ),
      http.delete(`${API_BASE}/api/v1/employees/1`, () => {
        deleted = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );

    renderPeople();

    expect(await screen.findByText('Arjun Nair')).toBeInTheDocument();
    expect(screen.getByText('1 employee in this workspace')).toBeInTheDocument();

    await user.click(screen.getByText('Arjun Nair'));
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Delete/i }));
    await user.click(screen.getByRole('button', { name: 'Delete employee' }));

    await waitFor(() => {
      expect(deleted).toBe(true);
    });
  });

  it('creates an employee as HR_ADMIN using real managers dropdown', async () => {
    const user = userEvent.setup();
    let createdPayload: unknown = null;

    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({
          content: [],
          page: 0,
          size: 20,
          totalElements: 0,
          totalPages: 0,
        }),
      ),
      http.get(`${API_BASE}/api/v1/users/managers`, () =>
        HttpResponse.json([
          {
            id: 2,
            name: 'Rohit Shah',
            email: 'rohit@company.dev',
            role: 'MANAGER',
            active: true,
            createdAt: '2026-11-29T00:00:00Z',
          },
        ]),
      ),
      http.post(`${API_BASE}/api/v1/employees`, async ({ request }) => {
        createdPayload = await request.json();
        return HttpResponse.json(
          { ...SAMPLE_EMPLOYEES[0], id: 99, name: 'Meera Subramanian' },
          { status: 201 },
        );
      }),
    );

    renderPeople();

    await user.click(await screen.findByRole('button', { name: /New employee/i }));
    await user.type(screen.getByLabelText('Full name'), 'Meera Subramanian');
    await user.type(screen.getByLabelText('Work email'), 'meera@company.dev');
    await user.type(screen.getByLabelText('Department'), 'Platform');
    await user.type(screen.getByLabelText('Job role'), 'DevOps Engineer');
    await user.type(screen.getByLabelText('Location'), 'Chennai');
    await user.selectOptions(screen.getByLabelText('Manager'), '2');

    await user.click(screen.getByRole('button', { name: 'Create employee' }));

    await waitFor(() => {
      expect(createdPayload).toMatchObject({
        name: 'Meera Subramanian',
        email: 'meera@company.dev',
        department: 'Platform',
        jobRole: 'DevOps Engineer',
        location: 'Chennai',
        managerId: 2,
      });
    });
  });

  it('does not fetch HR_ADMIN-only managers list when signed in as MANAGER', async () => {
    const user = userEvent.setup();
    let managersCalled = false;

    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Rohit Shah',
      email: 'rohit@company.dev',
      role: 'MANAGER',
    });

    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
      ),
      http.get(`${API_BASE}/api/v1/users/managers`, () => {
        managersCalled = true;
        return HttpResponse.json([], { status: 403 });
      }),
    );

    renderPeople();

    await user.click(await screen.findByRole('button', { name: /New employee/i }));
    expect(screen.getByText(/Assigned to your manager account/i)).toBeInTheDocument();
    expect(managersCalled).toBe(false);
  });
});
