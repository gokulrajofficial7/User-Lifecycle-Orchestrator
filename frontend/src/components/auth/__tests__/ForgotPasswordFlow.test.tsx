import { describe, it, expect, beforeAll, afterAll, afterEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { ForgotPasswordFlow } from '../ForgotPasswordFlow';

const API_BASE = import.meta.env.VITE_API_BASE_URL.replace(/\/+$/, '');
const server = setupServer();

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

describe('ForgotPasswordFlow', () => {
  it('completes 3-step email OTP recovery flow', async () => {
    const user = userEvent.setup();
    let returnedToLogin = '';

    server.use(
      http.post(`${API_BASE}/api/v1/auth/forgot-password`, () =>
        HttpResponse.json({
          message:
            'If an account exists for that email, a 6-digit verification code has been sent.',
        }),
      ),
      http.post(`${API_BASE}/api/v1/auth/verify-reset-otp`, () =>
        HttpResponse.json({
          resetToken: 'reset-tok-123',
          expiresInSeconds: 600,
        }),
      ),
      http.post(`${API_BASE}/api/v1/auth/reset-password`, () =>
        HttpResponse.json({
          message: 'Password updated successfully.',
        }),
      ),
    );

    render(
      <ForgotPasswordFlow
        initialEmail="kavya.menon@technova.example"
        onBackToLogin={(email) => {
          returnedToLogin = email ?? '';
        }}
      />,
    );

    await user.click(screen.getByRole('button', { name: /Send verification code/i }));
    const otpInput = await screen.findByLabelText(/6-digit verification code/i);
    expect(screen.getByRole('button', { name: /Resend code in 60s/i })).toBeDisabled();

    await user.type(otpInput, '482913');
    await user.click(screen.getByRole('button', { name: /Verify code/i }));

    const newPwdInput = await screen.findByLabelText('New password');
    const confirmInput = screen.getByLabelText('Confirm new password');
    await user.type(newPwdInput, 'StrongPass123');
    await user.type(confirmInput, 'StrongPass123');
    await user.click(screen.getByRole('button', { name: /Update password/i }));

    await waitFor(() => {
      expect(screen.getByText(/Password updated\. You can now sign in/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Return to sign in/i }));
    expect(returnedToLogin).toBe('kavya.menon@technova.example');
  });
});
