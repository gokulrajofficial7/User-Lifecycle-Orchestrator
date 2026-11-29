import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import App from '@/App';
import { useAuthStore } from '@/stores/authStore';

describe('ProtectedRoute and AppShell', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    useAuthStore.setState({
      accessToken: null,
      user: null,
      status: 'unauthenticated',
    });
  });

  it('renders restoring indicator while status is restoring', () => {
    useAuthStore.setState({
      accessToken: 'token-abc',
      user: null,
      status: 'restoring',
    });

    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByRole('status', { name: 'Restoring session' })).toBeInTheDocument();
  });

  it('redirects unauthenticated users to /login', () => {
    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByRole('heading', { name: 'Sign in to ULO' })).toBeInTheDocument();
  });

  it('renders AppShell with 232px sidebar, all 3 nav groups, and 10 routes when authenticated', async () => {
    const user = userEvent.setup();
    useAuthStore.getState().setSession('valid-jwt', {
      id: 1,
      name: 'Elena Rostova',
      email: 'elena@ulo.dev',
      role: 'HR_ADMIN',
    });

    render(
      <MemoryRouter initialEntries={['/dashboard']}>
        <App />
      </MemoryRouter>,
    );

    const nav = screen.getByRole('navigation', { name: 'Primary navigation' });
    expect(nav.closest('aside')).toHaveClass('w-sidebar');

    expect(screen.getByText('Operations')).toBeInTheDocument();
    expect(screen.getByText('Governance')).toBeInTheDocument();
    expect(screen.getByText('Platform')).toBeInTheDocument();

    const expectedRoutes = [
      'Dashboard',
      'People',
      'Approvals',
      'Access',
      'Workflows',
      'Policies',
      'Audit',
      'Residue',
      'Integrations',
      'Reports',
    ];
    for (const label of expectedRoutes) {
      expect(screen.getByRole('link', { name: label })).toBeInTheDocument();
    }

    expect(screen.getByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(useAuthStore.getState().status).toBe('unauthenticated');
  });
});
