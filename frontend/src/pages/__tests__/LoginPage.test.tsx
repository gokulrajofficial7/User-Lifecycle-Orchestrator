import { describe, it, expect, beforeAll, afterAll, afterEach, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import App from '@/App';
import { apiFetch } from '@/api/client';
import { getApiBaseUrl } from '@/api/config';
import { AUTH_TOKEN_STORAGE_KEY, useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');

const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

describe('LoginPage and Real Auth Flow', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
    useAuthStore.setState({
      accessToken: null,
      user: null,
      status: 'unauthenticated',
    });
    server.use(
      http.get(`${API_BASE}/api/v1/employees`, () =>
        HttpResponse.json({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0 }),
      ),
      http.get(`${API_BASE}/api/v1/policies`, () => HttpResponse.json([])),
      http.get(`${API_BASE}/api/v1/notifications/unread-count`, () =>
        HttpResponse.json({ unreadCount: 0 }),
      ),
    );
  });

  it('renders split-screen hero, monochrome connector marks, and login form', () => {
    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole('heading', { name: 'Every identity. Accounted for.' }),
    ).toBeInTheDocument();
    expect(screen.getByText('GitHub')).toBeInTheDocument();
    expect(screen.getByText('Discord')).toBeInTheDocument();
    expect(screen.getByText('Email')).toBeInTheDocument();
    expect(screen.getByText('Slack')).toBeInTheDocument();
    expect(screen.getByLabelText('Work email')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('validates email and password with Zod before calling API', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Work email is required.')).toBeInTheDocument();
    expect(screen.getByText('Password is required.')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Work email'), 'not-an-email');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Enter a valid email address.')).toBeInTheDocument();
  });

  it('authenticates via POST /api/v1/auth/login, stores token in sessionStorage, and navigates to /dashboard', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, async ({ request }) => {
        const body = (await request.json()) as { email: string; password: string };
        expect(body).toEqual({
          email: 'admin@ulo.dev',
          password: 'correct-horse-battery',
        });
        return HttpResponse.json({
          accessToken: 'jwt-real-token',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: {
            id: 1,
            name: 'Elena Rostova',
            email: 'admin@ulo.dev',
            role: 'HR_ADMIN',
          },
        });
      }),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'correct-horse-battery');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe('jwt-real-token');
    expect(window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
    expect(useAuthStore.getState().status).toBe('authenticated');
  });

  it('displays RFC 7807 401 Invalid credentials error', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Unauthorized',
            status: 401,
            detail: 'Invalid credentials',
          },
          { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'wrong-password');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Invalid credentials');
    expect(screen.getByLabelText('Password')).toHaveValue('');
  });

  it('displays 429 rate-limit error', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, () =>
        HttpResponse.json(
          {
            status: 429,
            detail: 'Too many sign-in attempts. Please wait and try again.',
          },
          { status: 429, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Too many sign-in attempts');
  });

  it('maps 400 validation fieldErrors from server', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, () =>
        HttpResponse.json(
          {
            status: 400,
            detail: 'Validation failed',
            fieldErrors: {
              email: 'Domain is not permitted.',
            },
          },
          { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'user@external.com');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Domain is not permitted.')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Validation failed');
  });

  it('displays network error when authentication server is unreachable', async () => {
    const user = userEvent.setup();
    server.use(http.post(`${API_BASE}/api/v1/auth/login`, () => HttpResponse.error()));

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Cannot reach the server');
  });

  it('restores session via GET /api/v1/auth/me on reload when token exists', async () => {
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'persisted-jwt');
    useAuthStore.setState({
      accessToken: 'persisted-jwt',
      user: null,
      status: 'restoring',
    });

    server.use(
      http.get(`${API_BASE}/api/v1/auth/me`, ({ request }) => {
        expect(request.headers.get('Authorization')).toBe('Bearer persisted-jwt');
        return HttpResponse.json({
          id: 7,
          name: 'Marcus Vance',
          email: 'marcus@ulo.dev',
          role: 'MANAGER',
        });
      }),
    );

    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(screen.getByText('Marcus Vance')).toBeInTheDocument();
    expect(useAuthStore.getState().status).toBe('authenticated');
  });

  it('clears invalid token and redirects to /login when GET /api/v1/auth/me returns 401', async () => {
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'expired-jwt');
    useAuthStore.setState({
      accessToken: 'expired-jwt',
      user: null,
      status: 'restoring',
    });

    server.use(
      http.get(`${API_BASE}/api/v1/auth/me`, () =>
        HttpResponse.json({ status: 401, detail: 'Expired token' }, { status: 401 }),
      ),
    );

    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    await waitFor(() => {
      expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
      expect(useAuthStore.getState().status).toBe('unauthenticated');
    });
  });

  it('uses centralized API base URL and treats backend 500 as Server error instead of unreachable', async () => {
    expect(getApiBaseUrl()).toBe('http://localhost:8080');
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, () =>
        HttpResponse.json({ status: 500 }, { status: 500 }),
      ),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Server error');
    expect(alert).not.toHaveTextContent('Cannot reach the server');
    expect(useAuthStore.getState().status).toBe('unauthenticated');
  });

  it('prevents duplicate login submissions while a request is in progress', async () => {
    const user = userEvent.setup();
    let callCount = 0;
    let resolveLogin!: () => void;
    const pendingGate = new Promise<void>((resolve) => {
      resolveLogin = resolve;
    });

    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, async () => {
        callCount += 1;
        await pendingGate;
        return HttpResponse.json({
          accessToken: 'jwt-once',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: { id: 1, name: 'Kavya Menon', email: 'admin@ulo.dev', role: 'HR_ADMIN' },
        });
      }),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    const submitBtn = screen.getByRole('button', { name: 'Sign in' });
    await user.click(submitBtn);
    await user.click(submitBtn);

    expect(callCount).toBe(1);
    resolveLogin();
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
  });

  it('does not attach stale Authorization header to login and does not let an older 401 erase a newer session', async () => {
    const user = userEvent.setup();
    window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'old-expired-jwt');
    useAuthStore.setState({
      accessToken: 'old-expired-jwt',
      user: null,
      status: 'unauthenticated',
    });

    let loginAuthHeader: string | null = null;
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, ({ request }) => {
        loginAuthHeader = request.headers.get('Authorization');
        return HttpResponse.json({
          accessToken: 'fresh-new-jwt',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: { id: 1, name: 'Kavya Menon', email: 'admin@ulo.dev', role: 'HR_ADMIN' },
        });
      }),
      http.get(`${API_BASE}/api/v1/stale-check`, () =>
        HttpResponse.json({ status: 401, detail: 'Old token expired' }, { status: 401 }),
      ),
    );

    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: { from: { pathname: '/approvals' } } }]}
      >
        <App />
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText('Work email'), 'admin@ulo.dev');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(loginAuthHeader).toBeNull();

    // Simulate an in-flight request that started with the old token failing 401 after login
    useAuthStore.setState({ accessToken: 'old-expired-jwt' });
    const oldReqPromise = apiFetch('/api/v1/stale-check');
    useAuthStore.getState().setSession('fresh-new-jwt', {
      id: 1,
      name: 'Kavya Menon',
      email: 'admin@ulo.dev',
      role: 'HR_ADMIN',
    });

    await expect(oldReqPromise).rejects.toThrow('Old token expired');
    expect(useAuthStore.getState().accessToken).toBe('fresh-new-jwt');
    expect(useAuthStore.getState().status).toBe('authenticated');
  });
});
