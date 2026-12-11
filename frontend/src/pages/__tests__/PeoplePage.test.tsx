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

  it('hides Suspend Account for MANAGER and lets HR_ADMIN suspend and reactivate with mandatory reason', async () => {
    const user = userEvent.setup();
    const empRow = {
      id: 42,
      name: 'Meera DemoEmployee',
      email: 'meera@technova.example',
      githubUsername: 'meera-dev',
      discordId: null,
      department: 'Engineering',
      jobRole: 'Software Engineer',
      employmentType: 'FULL_TIME',
      location: 'Bengaluru',
      managerId: 2,
      managerName: 'Rohit Shah',
      status: 'PROVISIONED',
      startDate: '2026-10-01',
      expiryDate: null,
      accountSecurityStatus: 'ACTIVE',
    };

    let currentEmp: Record<string, unknown> = { ...empRow };
    let failNextSuspend = true;

    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({ content: [currentEmp], page: 0, size: 20, totalElements: 1, totalPages: 1 }),
      ),
      http.get(`${API_BASE}/api/v1/users/managers`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/grants`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/provisioning/tasks`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/approvals`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/audit/logs`, () =>
        HttpResponse.json({ content: [], page: 0, size: 8, totalElements: 0, totalPages: 0 }),
      ),
      http.post(`${API_BASE}/api/v1/employees/42/suspend`, async ({ request }) => {
        const body = (await request.json()) as { reason: string };
        if (failNextSuspend) {
          return HttpResponse.json(
            { status: 409, detail: 'Cannot suspend the last active HR_ADMIN account.' },
            { status: 409 },
          );
        }
        currentEmp = {
          ...currentEmp,
          accountSecurityStatus: 'SUSPENDED',
          suspendedByName: 'Kavya Menon',
          suspendedAt: '2026-12-09T14:00:00Z',
          suspensionReason: body.reason,
        };
        return HttpResponse.json(currentEmp);
      }),
      http.post(`${API_BASE}/api/v1/employees/42/reactivate`, async ({ request }) => {
        const body = (await request.json()) as { reason: string };
        currentEmp = {
          ...currentEmp,
          accountSecurityStatus: 'ACTIVE',
          reactivatedByName: 'Kavya Menon',
          reactivatedAt: '2026-12-09T14:05:00Z',
          reactivationReason: body.reason,
        };
        return HttpResponse.json(currentEmp);
      }),
    );

    // 1. MANAGER does NOT see Suspend Account
    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Rohit Shah',
      email: 'rohit@company.dev',
      role: 'MANAGER',
    });
    const { unmount } = renderPeople();
    await user.click(await screen.findByText('Meera DemoEmployee'));
    expect(await screen.findByText('Account Security')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Suspend Account' })).not.toBeInTheDocument();
    unmount();

    // 2. HR_ADMIN sees Suspend Account, validates reason, handles API error, suspends, and reactivates
    useAuthStore.getState().setSession('jwt-hr', {
      id: 1,
      name: 'Kavya Menon',
      email: 'hr@company.dev',
      role: 'HR_ADMIN',
    });
    renderPeople();
    await user.click(await screen.findByText('Meera DemoEmployee'));

    await user.click(await screen.findByRole('button', { name: 'Suspend Account' }));
    expect(await screen.findByText('Suspend Employee Account?')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Confirm Suspension' }));
    expect(await screen.findByText('Please provide a reason (at least 3 characters).')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Suspension reason/i), 'Suspicious login');
    await user.click(screen.getByRole('button', { name: 'Confirm Suspension' }));
    expect(
      await screen.findByText('Cannot suspend the last active HR_ADMIN account.'),
    ).toBeInTheDocument();

    failNextSuspend = false;
    await user.click(screen.getByRole('button', { name: 'Confirm Suspension' }));
    expect(await screen.findByText('Account Suspended')).toBeInTheDocument();
    expect(screen.getByText(/Emergency suspension is active/i)).toBeInTheDocument();

    // Reactivate requires reason and confirmation
    await user.click(screen.getByRole('button', { name: 'Reactivate Account' }));
    expect(await screen.findByText('Reactivate Employee Account?')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirm Reactivation' }));
    expect(await screen.findByText('Please provide a reason (at least 3 characters).')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Reactivation reason/i), 'SOC cleared');
    await user.click(screen.getByRole('button', { name: 'Confirm Reactivation' }));
    expect(await screen.findByRole('button', { name: 'Suspend Account' })).toBeInTheDocument();
  });
});
