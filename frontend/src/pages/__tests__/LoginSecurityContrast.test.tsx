import { describe, it, expect, beforeAll, afterAll, afterEach, beforeEach, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { LoginPage } from '../LoginPage';
import { useAuthStore } from '@/stores/authStore';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderLogin() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/dashboard" element={<div>Dashboard Route</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Login Security & Contrast Accessibility', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
    document.documentElement.removeAttribute('data-contrast');
    document.documentElement.classList.remove('hc');
    useAuthStore.setState({ accessToken: null, user: null, status: 'unauthenticated' });
  });

  it('starts with empty fields, hidden password, no Remember my email, and clears stale email key', () => {
    window.localStorage.setItem('ulo_remembered_email', 'stale.user@example.com');
    renderLogin();

    const emailInput = screen.getByLabelText('Work email');
    const passwordInput = screen.getByLabelText('Password');

    expect(emailInput).toHaveValue('');
    expect(passwordInput).toHaveValue('');
    expect(emailInput).toHaveAttribute('autocomplete', 'username');
    expect(passwordInput).toHaveAttribute('autocomplete', 'off');
    expect(passwordInput).toHaveAttribute('type', 'password');
    expect(screen.queryByLabelText(/Remember my email/i)).not.toBeInTheDocument();
    expect(window.localStorage.getItem('ulo_remembered_email')).toBeNull();
  });

  it('reveals password only on explicit toggle click and never persists credentials', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${API_BASE}/api/v1/auth/login`, () =>
        HttpResponse.json({
          accessToken: 'jwt-hr-token',
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: {
            id: 1,
            name: 'Kavya Menon',
            email: 'orchestrator.hr.demo@gmail.com',
            role: 'HR_ADMIN',
          },
        }),
      ),
    );

    renderLogin();
    const passwordInput = screen.getByLabelText('Password');
    expect(passwordInput).toHaveAttribute('type', 'password');

    await user.click(screen.getByRole('button', { name: 'Show password' }));
    expect(passwordInput).toHaveAttribute('type', 'text');

    await user.type(screen.getByLabelText('Work email'), 'orchestrator.hr.demo@gmail.com');
    await user.type(passwordInput, 'dummypass@123');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    await waitFor(() => {
      expect(screen.getByText('Dashboard Route')).toBeInTheDocument();
    });

    expect(window.localStorage.getItem('ulo_remembered_email')).toBeNull();
    expect(JSON.stringify(window.localStorage)).not.toContain('dummypass@123');
    expect(JSON.stringify(window.sessionStorage)).not.toContain('dummypass@123');
  });

  it('toggles high contrast mode ON and OFF with accessible attributes', async () => {
    const user = userEvent.setup();
    renderLogin();

    const contrastBtn = screen.getByRole('button', { name: /High contrast mode disabled/i });
    expect(contrastBtn).toHaveAttribute('aria-pressed', 'false');
    expect(document.documentElement.getAttribute('data-contrast')).toBe('normal');

    await user.click(contrastBtn);
    const activeBtn = screen.getByRole('button', { name: /High contrast mode enabled/i });
    expect(activeBtn).toHaveAttribute('aria-pressed', 'true');
    expect(activeBtn).toHaveTextContent('Contrast: High');
    expect(document.documentElement.getAttribute('data-contrast')).toBe('high');
    expect(document.documentElement.classList.contains('hc')).toBe(true);

    await user.click(activeBtn);
    expect(screen.getByRole('button', { name: /High contrast mode disabled/i })).toHaveAttribute(
      'aria-pressed',
      'false',
    );
    expect(document.documentElement.getAttribute('data-contrast')).toBe('normal');
    expect(document.documentElement.classList.contains('hc')).toBe(false);
  });

  it('clears both login fields on logout and sets autocomplete="off" on form and inputs', async () => {
    window.localStorage.setItem('ulo_remembered_email', 'stale.user@technova.dev');
    const user = userEvent.setup();
    const { container, unmount } = renderLogin();

    const form = container.querySelector('form');
    const emailInput = screen.getByLabelText('Work email');
    const passwordInput = screen.getByLabelText('Password');

    expect(form).toHaveAttribute('autocomplete', 'off');
    expect(emailInput).toHaveAttribute('autocomplete', 'username');
    expect(passwordInput).toHaveAttribute('autocomplete', 'off');
    expect(emailInput).toHaveValue('');
    expect(passwordInput).toHaveValue('');
    expect(window.localStorage.getItem('ulo_remembered_email')).toBeNull();

    await user.type(emailInput, 'orchestrator.manager.demo@gmail.com');
    await user.type(passwordInput, 'dummypass@123');
    expect(emailInput).toHaveValue('orchestrator.manager.demo@gmail.com');
    expect(passwordInput).toHaveValue('dummypass@123');

    const toggleBtn = screen.getByRole('button', { name: 'Show password' });
    await user.click(toggleBtn);
    expect(passwordInput).toHaveAttribute('type', 'text');
    await user.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(passwordInput).toHaveAttribute('type', 'password');

    const prevNonce = useAuthStore.getState().logoutNonce;
    useAuthStore.getState().logout();

    await waitFor(() => {
      expect(useAuthStore.getState().logoutNonce).toBe(prevNonce + 1);
      expect(screen.getByLabelText('Work email')).toHaveValue('');
      expect(screen.getByLabelText('Password')).toHaveValue('');
    });
    expect(window.sessionStorage.getItem('ulo_access_token')).toBeNull();

    unmount();
    renderLogin();
    expect(screen.getByLabelText('Work email')).toHaveValue('');
    expect(screen.getByLabelText('Password')).toHaveValue('');
  });

  it('calls navigator.credentials.preventSilentAccess on logout when supported', () => {
    const preventSilentAccess = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'credentials', {
      configurable: true,
      value: { preventSilentAccess },
    });

    useAuthStore.getState().logout();
    expect(preventSilentAccess).toHaveBeenCalledTimes(1);
  });
});
