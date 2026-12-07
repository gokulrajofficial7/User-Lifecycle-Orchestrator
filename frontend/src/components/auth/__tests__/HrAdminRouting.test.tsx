import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '../ProtectedRoute';
import { Sidebar } from '@/components/layout/Sidebar';
import { useAuthStore } from '@/stores/authStore';

describe('HR_ADMIN Routing & Navigation Guard', () => {
  beforeEach(() => {
    useAuthStore.setState({
      accessToken: 'jwt-token',
      status: 'authenticated',
      user: {
        id: 1,
        name: 'Kavya Menon',
        email: 'orchestrator.hr.demo@gmail.com',
        role: 'HR_ADMIN',
      },
    });
  });

  it('shows Audit Log and Integrations in Sidebar for HR_ADMIN and allows /audit route', () => {
    const qc = new QueryClient();
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/audit']}>
          <Sidebar />
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={['HR_ADMIN']} />}>
              <Route path="/audit" element={<div>Audit Page Content</div>} />
            </Route>
            <Route path="/dashboard" element={<div>Dashboard Fallback</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(screen.getByRole('link', { name: 'Audit Log' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Integrations' })).toBeInTheDocument();
    expect(screen.getByText('Audit Page Content')).toBeInTheDocument();
  });

  it('hides HR-only nav items and redirects MANAGER from /audit to /dashboard', () => {
    useAuthStore.setState({
      accessToken: 'jwt-token',
      status: 'authenticated',
      user: {
        id: 2,
        name: 'Rohit Shah',
        email: 'orchestrator.manager.demo@gmail.com',
        role: 'MANAGER',
      },
    });

    const qc = new QueryClient();
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/audit']}>
          <Sidebar />
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={['HR_ADMIN']} />}>
              <Route path="/audit" element={<div>Audit Page Content</div>} />
            </Route>
            <Route path="/dashboard" element={<div>Dashboard Fallback</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(screen.queryByRole('link', { name: 'Audit Log' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Integrations' })).not.toBeInTheDocument();
    expect(screen.queryByText('Audit Page Content')).not.toBeInTheDocument();
    expect(screen.getByText('Dashboard Fallback')).toBeInTheDocument();
  });
});
