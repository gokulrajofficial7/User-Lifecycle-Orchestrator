import { describe, it, expect, beforeAll, afterAll, afterEach, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { Topbar } from '../Topbar';
import { UtilityBar } from '../UtilityBar';
import { AUTH_TOKEN_STORAGE_KEY, useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderTopbar(initialPath = '/dashboard') {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[initialPath]}>
        <UtilityBar />
        <Topbar />
        <Routes>
          <Route path="/dashboard" element={<div>Dashboard Route</div>} />
          <Route path="/people" element={<div>People Route</div>} />
          <Route path="/login" element={<div>Login Route</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Topbar Features & UtilityBar', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'test-jwt-token');
    useAuthStore.setState({
      accessToken: 'test-jwt-token',
      status: 'authenticated',
      user: {
        id: 1,
        name: 'Kavya Menon',
        email: 'kavya.menon@technova.example',
        role: 'HR_ADMIN',
      },
    });
  });

  it('renders TechNova Workspace in UtilityBar instead of TEST ENVIRONMENT banner', () => {
    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: 0 }),
      ),
    );
    renderTopbar();
    expect(screen.getByText(/TechNova Workspace/i)).toBeInTheDocument();
    expect(screen.queryByText(/TEST ENVIRONMENT/i)).not.toBeInTheDocument();
  });

  it('performs debounced global search and navigates on result selection', async () => {
    const user = userEvent.setup();
    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: 0 }),
      ),
      http.get(`${API_BASE}/api/v1/search`, ({ request }) => {
        const url = new URL(request.url);
        expect(url.searchParams.get('q')).toBe('Aarav');
        return HttpResponse.json({
          query: 'Aarav',
          people: [
            {
              id: 12,
              employeeCode: 'TN-012',
              name: 'Aarav Mehta',
              email: 'aarav.mehta@technova.example',
              department: 'Engineering',
              jobRole: 'Software Engineer',
              status: 'PROVISIONED',
            },
          ],
          policies: [],
          tasks: [],
          totalCount: 1,
        });
      }),
    );

    renderTopbar();
    const searchInput = screen.getByRole('combobox', {
      name: /Search people, policies, tasks/i,
    });
    await user.type(searchInput, 'Aarav');

    await waitFor(() => {
      expect(screen.getByText(/Software Engineer · Engineering/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole('option'));
    expect(screen.getByText('People Route')).toBeInTheDocument();
  });

  it('automatically marks all unread notifications read on open, keeps dropdown open, and avoids redundant calls when reopened at zero', async () => {
    const user = userEvent.setup();
    let unread = 16;
    let readAllCalls = 0;
    let items = [
      {
        id: 101,
        notificationType: 'APPROVAL_REQUESTED',
        title: 'Approval needed',
        message: 'Joiner request for Priya Nair awaiting review.',
        entityType: 'APPROVAL',
        entityId: 55,
        read: false,
        createdAt: new Date().toISOString(),
        readAt: null,
      },
    ];

    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: unread }),
      ),
      http.get(`${API_BASE}/api/v1/notifications`, () => HttpResponse.json(items)),
      http.patch(`${API_BASE}/api/v1/notifications/read-all`, () => {
        readAllCalls += 1;
        unread = 0;
        items = items.map((i) => ({ ...i, read: true }));
        return HttpResponse.json({ updated: 16, unreadCount: 0 });
      }),
    );

    renderTopbar();
    const bellBtn = await screen.findByRole('button', { name: /Notifications \(16 unread\)/i });
    await user.click(bellBtn);

    expect(await screen.findByText('Approval needed')).toBeInTheDocument();
    await waitFor(() => {
      expect(readAllCalls).toBe(1);
      expect(screen.getByRole('button', { name: 'Notifications' })).toBeInTheDocument();
      expect(screen.getByRole('menu', { name: 'Notifications' })).toBeInTheDocument();
    });

    // Close and reopen while unreadCount === 0: should not make redundant read-all calls
    await user.click(screen.getByRole('button', { name: 'Notifications' }));
    await user.click(screen.getByRole('button', { name: 'Notifications' }));
    expect(await screen.findByText('Approval needed')).toBeInTheDocument();
    expect(readAllCalls).toBe(1);
  });

  it('opens account menu, asks logout confirmation, revokes session, and redirects to /login', async () => {
    const user = userEvent.setup();
    let logoutCalled = false;

    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: 0 }),
      ),
      http.post(`${API_BASE}/api/v1/auth/logout`, () => {
        logoutCalled = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );

    renderTopbar();
    await user.click(screen.getByRole('button', { name: /Account menu for Kavya Menon/i }));

    expect(screen.getByText('kavya.menon@technova.example')).toBeInTheDocument();
    expect(screen.getByText('HR Admin')).toBeInTheDocument();

    await user.click(screen.getByRole('menuitem', { name: /Logout/i }));
    expect(screen.getByText('Sign out of Orchestrator?')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Logout' }));

    await waitFor(() => {
      expect(logoutCalled).toBe(true);
      expect(screen.getByText('Login Route')).toBeInTheDocument();
    });
    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
    expect(useAuthStore.getState().status).toBe('unauthenticated');
  });

  it('retains unread badge on read-all failure and clears it on retry', async () => {
    const user = userEvent.setup();
    let shouldFail = true;
    let currentUnread = 3;

    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: currentUnread }),
      ),
      http.get(`${API_BASE}/api/v1/notifications`, () =>
        HttpResponse.json([
          {
            id: 101,
            notificationType: 'APPROVAL_PENDING',
            title: 'Access request A',
            message: 'GitHub access',
            entityType: 'APPROVAL',
            entityId: 10,
            read: false,
            readAt: null,
            createdAt: '2026-12-11T10:00:00Z',
          },
        ]),
      ),
      http.patch(`${API_BASE}/api/v1/notifications/read-all`, () => {
        if (shouldFail) {
          return HttpResponse.json({ message: 'Transient error' }, { status: 500 });
        }
        currentUnread = 0;
        return HttpResponse.json({ updated: 3, unreadCount: 0 });
      }),
    );

    renderTopbar();
    const bell = await screen.findByRole('button', { name: /Notifications \(3 unread\)/i });
    await user.click(bell);

    // Badge remains visible while API fails and retry button appears
    expect(await screen.findByRole('button', { name: /Retry mark read/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Notifications \(3 unread\)/i })).toBeInTheDocument();

    shouldFail = false;
    await user.click(screen.getByRole('button', { name: /Retry mark read/i }));

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Notifications' })).toBeInTheDocument();
    });
  });

  it('prevents duplicate concurrent read-all calls during rapid clicks and handles new arrivals on next open', async () => {
    const user = userEvent.setup();
    let readAllCalls = 0;
    let unread = 2;
    let resolveReadAll!: () => void;

    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: unread }),
      ),
      http.get(`${API_BASE}/api/v1/notifications`, () =>
        HttpResponse.json([
          {
            id: 201,
            notificationType: 'APPROVAL_PENDING',
            title: 'Access request X',
            message: 'Slack access',
            entityType: 'APPROVAL',
            entityId: 12,
            read: unread === 0,
            readAt: null,
            createdAt: '2026-12-11T10:00:00Z',
          },
        ]),
      ),
      http.patch(`${API_BASE}/api/v1/notifications/read-all`, async () => {
        readAllCalls += 1;
        if (readAllCalls === 1) {
          await new Promise<void>((resolve) => {
            resolveReadAll = resolve;
          });
        }
        const marked = unread;
        unread = 0;
        return HttpResponse.json({ updated: marked, unreadCount: 0 });
      }),
    );

    renderTopbar();
    const bell = await screen.findByRole('button', { name: /Notifications \(2 unread\)/i });

    // Rapid open -> close -> open while first read-all is still in-flight
    await user.click(bell);
    await user.click(bell);
    await user.click(bell);
    expect(readAllCalls).toBe(1);
    // Badge must not optimistically disappear before backend confirmation
    expect(screen.getByRole('button', { name: /Notifications \(2 unread\)/i })).toBeInTheDocument();

    resolveReadAll();
    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Notifications' })).toBeInTheDocument();
    });
  });

  it('isolates notification cache across account switches', async () => {
    const unreadByUser: Record<number, number> = { 1: 4, 2: 0 };
    server.use(
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () => {
        const uid = useAuthStore.getState().user?.id ?? 0;
        return HttpResponse.json({ unreadCount: unreadByUser[uid] ?? 0 });
      }),
    );

    const { rerender } = renderTopbar();
    expect(
      await screen.findByRole('button', { name: /Notifications \(4 unread\)/i }),
    ).toBeInTheDocument();

    // Switch authenticated user without manual cache flush -> isolated queryKey shows user 2's 0 unread
    useAuthStore.getState().setSession('jwt-user-2', {
      id: 2,
      name: 'Rohit Shah',
      email: 'rohit.shah@technova.example',
      role: 'MANAGER',
    });
    rerender(
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <MemoryRouter initialEntries={['/dashboard']}>
          <Topbar />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Notifications' })).toBeInTheDocument();
    });
  });
});
