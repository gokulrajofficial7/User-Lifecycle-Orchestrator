import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '../ProtectedRoute';
import { Sidebar } from '@/components/layout/Sidebar';
import { Topbar } from '@/components/layout/Topbar';
import { useAuthStore } from '@/stores/authStore';

describe('EMPLOYEE Workspace & Route Isolation', () => {
  beforeEach(() => {
    useAuthStore.setState({
      accessToken: 'jwt-emp-token',
      status: 'authenticated',
      user: {
        id: 23,
        name: 'Meera DemoEmployee',
        email: 'orchestrator.employee.demo@gmail.com',
        role: 'EMPLOYEE',
      },
    });
  });

  it('shows only Employee navigation links and hides Global Search in Topbar', () => {
    const qc = new QueryClient();
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/employee/dashboard']}>
          <Topbar />
          <Sidebar />
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={['EMPLOYEE']} />}>
              <Route path="/employee/dashboard" element={<div>Employee Home</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(screen.getByRole('link', { name: 'My Profile' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My Access' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Request Access' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My Requests' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My Activity' })).toBeInTheDocument();

    expect(screen.queryByRole('link', { name: 'People' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Approvals' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Audit Log' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Integrations' })).not.toBeInTheDocument();
    expect(screen.queryByPlaceholderText(/Search people/i)).not.toBeInTheDocument();
  });

  it('redirects EMPLOYEE away from HR/Manager /people route to /employee/dashboard', () => {
    const qc = new QueryClient();
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/people']}>
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={['HR_ADMIN', 'MANAGER']} />}>
              <Route path="/people" element={<div>People Admin Page</div>} />
            </Route>
            <Route path="/employee/dashboard" element={<div>Employee Home Redirect</div>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(screen.queryByText('People Admin Page')).not.toBeInTheDocument();
    expect(screen.getByText('Employee Home Redirect')).toBeInTheDocument();
  });
});
