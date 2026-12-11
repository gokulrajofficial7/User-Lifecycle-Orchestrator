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

  it('shows unread notification badge, lists notifications, and marks all as read', async () => {
    const user = userEvent.setup();
    let unread = 2;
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
        unread = 0;
        items = items.map((i) => ({ ...i, read: true }));
        return HttpResponse.json({ updated: 1 });
      }),
    );

    renderTopbar();
    const bellBtn = await screen.findByRole('button', { name: /Notifications \(2 unread\)/i });
    await user.click(bellBtn);

    expect(await screen.findByText('Approval needed')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Mark all as read/i }));

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Notifications' })).toBeInTheDocument();
    });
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

  it('marks only displayed notification IDs as read via read-batch when opening NotificationsMenu', async () => {
    const user = userEvent.setup();
    let markedIds: number[] = [];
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
          {
            id: 102,
            notificationType: 'APPROVAL_PENDING',
            title: 'Access request B',
            message: 'Discord access',
            entityType: 'APPROVAL',
            entityId: 11,
            read: false,
            readAt: null,
            createdAt: '2026-12-11T10:05:00Z',
          },
        ]),
      ),
      http.patch(`${API_BASE}/api/v1/notifications/read-batch`, async ({ request }) => {
        const body = (await request.json()) as { ids: number[] };
        markedIds = body.ids;
        currentUnread = 1; // Simulate newly-arrived notification C remaining unread
        return HttpResponse.json({ updated: 2, unreadCount: 1 });
      }),
    );

    renderTopbar();
    const bell = await screen.findByRole('button', { name: /Notifications \(3 unread\)/i });
    await user.click(bell);

    await waitFor(() => {
      expect(markedIds).toEqual([101, 102]);
      expect(
        screen.getByRole('button', { name: /Notifications \(1 unread\)/i }),
      ).toBeInTheDocument();
    });
  });
});
