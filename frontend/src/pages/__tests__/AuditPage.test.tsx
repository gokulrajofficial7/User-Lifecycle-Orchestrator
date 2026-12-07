import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { HttpResponse, http } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { useAuthStore } from '@/stores/authStore';
import { AuditPage } from '../AuditPage';

const server = setupServer(
  http.get('*/api/v1/audit/verify', () =>
    HttpResponse.json({
      valid: true,
      totalEntries: 12,
      firstBrokenSeq: null,
      message: 'All entries intact',
    }),
  ),
  http.get('*/api/v1/audit/logs', () =>
    HttpResponse.json({
      content: [
        {
          seq: 12,
          actor: 'hr.admin@technova.example',
          action: 'EMPLOYEE_CREATED',
          entityType: 'Employee',
          entityId: '1',
          payloadJson: '{"employeeCode":"TN-1001","name":"Arun Kumar"}',
          prevHash: '0000000000000000',
          hash: 'a91f3c07b2e6e47b',
          createdAt: '2026-12-04T10:00:00Z',
        },
      ],
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
    }),
  ),
);

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderAuditPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <AuditPage />
    </QueryClientProvider>,
  );
}

describe('AuditPage', () => {
  beforeEach(() => {
    useAuthStore.getState().logout();
  });

  it('verifies hash chain and lists persisted audit entries for HR_ADMIN', async () => {
    const user = userEvent.setup();
    useAuthStore.getState().setSession('jwt-admin', {
      id: 1,
      name: 'Kavya Menon',
      email: 'hr.admin@technova.example',
      role: 'HR_ADMIN',
    });

    renderAuditPage();
    expect(await screen.findByText('Chain verified')).toBeInTheDocument();
    expect(await screen.findByText('Entry #12')).toBeInTheDocument();
    expect(screen.getByText(/Arun Kumar/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Verify again/i }));
    expect(await screen.findByText('Chain verified')).toBeInTheDocument();
  });

  it('shows HR_ADMIN restriction notice when signed in as MANAGER', () => {
    useAuthStore.getState().setSession('jwt-mgr', {
      id: 2,
      name: 'Rohit Shah',
      email: 'manager@technova.example',
      role: 'MANAGER',
    });

    renderAuditPage();
    expect(
      screen.getByText(/Cryptographic chain verification requires HR_ADMIN/i),
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Verify again/i })).not.toBeInTheDocument();
  });
});
