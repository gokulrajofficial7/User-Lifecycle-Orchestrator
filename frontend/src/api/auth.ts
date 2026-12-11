import { getApiBaseUrl } from '@/api/config';
import type { AuthUser } from '@/stores/authStore';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  user: AuthUser;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  correlationId?: string;
  errors?: Record<string, string>;
  fieldErrors?: Record<string, string>;
}

export class AuthApiError extends Error {
  readonly status: number;
  readonly fieldErrors?: Record<string, string>;
  readonly correlationId?: string;

  constructor(
    message: string,
    status: number,
    fieldErrors?: Record<string, string>,
    correlationId?: string,
  ) {
    super(message);
    this.name = 'AuthApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
    this.correlationId = correlationId;
  }
}

const LOGIN_TIMEOUT_MS = 15000;
const LOGOUT_TIMEOUT_MS = 5000;

async function fetchWithTimeout(
  url: string,
  init: RequestInit,
  timeoutMs: number,
): Promise<Response> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...init, signal: controller.signal });
  } finally {
    window.clearTimeout(timer);
  }
}

// Centralized API base URL lives in @/api/config.ts

async function parseProblemDetail(response: Response): Promise<ProblemDetail | null> {
  try {
    const text = await response.text();
    if (!text) return null;
    return JSON.parse(text) as ProblemDetail;
  } catch {
    return null;
  }
}

/**
 * Authenticates an HR_ADMIN or MANAGER user via POST /api/v1/auth/login.
 */
export async function loginWithCredentials(payload: LoginRequest): Promise<LoginResponse> {
  let response: Response;
  try {
    response = await fetchWithTimeout(
      `${getApiBaseUrl()}/api/v1/auth/login`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json',
        },
        body: JSON.stringify(payload),
      },
      LOGIN_TIMEOUT_MS,
    );
  } catch (err) {
    const isTimeout = err instanceof DOMException && err.name === 'AbortError';
    throw new AuthApiError(
      isTimeout
        ? 'Authentication request timed out. Check that the backend is responsive and try again.'
        : 'Unable to reach the authentication server. Check your connection and try again.',
      0,
    );
  }

  if (!response.ok) {
    const problem = await parseProblemDetail(response);
    const fieldErrors = problem?.fieldErrors ?? problem?.errors;
    const correlationId = problem?.correlationId;

    if (response.status === 401) {
      throw new AuthApiError(problem?.detail || 'Invalid credentials', 401, undefined, correlationId);
    }
    if (response.status === 429) {
      throw new AuthApiError(
        problem?.detail || 'Too many sign-in attempts. Please wait and try again.',
        429,
        undefined,
        correlationId,
      );
    }
    if (response.status === 400) {
      throw new AuthApiError(
        problem?.detail || 'Please check the highlighted fields and try again.',
        400,
        fieldErrors,
        correlationId,
      );
    }

    if (response.status === 502 || response.status === 503 || response.status === 504) {
      throw new AuthApiError(
        problem?.detail ||
          'Authentication service is unavailable. Ensure the backend server is running and try again.',
        response.status,
        undefined,
        correlationId,
      );
    }

    if (response.status >= 500) {
      throw new AuthApiError(
        problem?.detail || 'Server error while signing in. Please try again.',
        response.status,
        undefined,
        correlationId,
      );
    }

    throw new AuthApiError(
      problem?.detail || `Authentication failed (${response.status}).`,
      response.status,
      undefined,
      correlationId,
    );
  }

  return (await response.json()) as LoginResponse;
}

/**
 * Fetches the current authenticated operator profile via GET /api/v1/auth/me.
 */
export async function fetchCurrentUser(accessToken: string): Promise<AuthUser> {
  let response: Response;
  try {
    response = await fetch(`${getApiBaseUrl()}/api/v1/auth/me`, {
      method: 'GET',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: 'application/json',
      },
    });
  } catch {
    throw new AuthApiError(
      'Unable to reach the authentication server. Check your connection and try again.',
      0,
    );
  }

  if (!response.ok) {
    const problem = await parseProblemDetail(response);
    throw new AuthApiError(problem?.detail || 'Session expired', response.status);
  }

  return (await response.json()) as AuthUser;
}

export interface GenericRecoveryResponse {
  message: string;
}

export interface VerifyOtpResponse {
  resetToken: string;
  expiresInSeconds: number;
}

async function postAuthJson<T>(path: string, body: unknown, accessToken?: string): Promise<T> {
  let response: Response;
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  };
  if (accessToken) {
    headers.Authorization = `Bearer ${accessToken}`;
  }

  try {
    response = await fetch(`${getApiBaseUrl()}${path}`, {
      method: 'POST',
      headers,
      body: JSON.stringify(body),
    });
  } catch {
    throw new AuthApiError(
      'Unable to reach the authentication server. Check your connection and try again.',
      0,
    );
  }

  if (!response.ok) {
    const problem = await parseProblemDetail(response);
    if (response.status === 502 || response.status === 503 || response.status === 504) {
      throw new AuthApiError(
        problem?.detail ||
          'Authentication service is unavailable. Ensure the backend server is running and try again.',
        response.status,
      );
    }

    if (response.status >= 500) {
      throw new AuthApiError(
        problem?.detail || 'Server error while signing in. Please try again.',
        response.status,
      );
    }
    throw new AuthApiError(
      problem?.detail || `Request failed (${response.status}).`,
      response.status,
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

/**
 * Revokes the current JWT token on the server via POST /api/v1/auth/logout.
 * Best-effort: callers should still clear local session state if the token already expired.
 */
export async function logoutSession(accessToken: string): Promise<void> {
  let response: Response;
  try {
    response = await fetchWithTimeout(
      `${getApiBaseUrl()}/api/v1/auth/logout`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${accessToken}`,
          Accept: 'application/json',
        },
      },
      LOGOUT_TIMEOUT_MS,
    );
  } catch {
    throw new AuthApiError('Unable to reach the authentication server during logout.', 0);
  }

  if (!response.ok && response.status !== 204 && response.status !== 401) {
    const problem = await parseProblemDetail(response);
    throw new AuthApiError(problem?.detail || 'Logout failed.', response.status);
  }
}

export function requestPasswordReset(email: string): Promise<GenericRecoveryResponse> {
  return postAuthJson<GenericRecoveryResponse>('/api/v1/auth/forgot-password', { email });
}

export function resendPasswordResetOtp(email: string): Promise<GenericRecoveryResponse> {
  return postAuthJson<GenericRecoveryResponse>('/api/v1/auth/resend-reset-otp', { email });
}

export function verifyPasswordResetOtp(email: string, otp: string): Promise<VerifyOtpResponse> {
  return postAuthJson<VerifyOtpResponse>('/api/v1/auth/verify-reset-otp', { email, otp });
}

export function completePasswordReset(
  resetToken: string,
  newPassword: string,
  confirmPassword: string,
): Promise<GenericRecoveryResponse> {
  return postAuthJson<GenericRecoveryResponse>('/api/v1/auth/reset-password', {
    resetToken,
    newPassword,
    confirmPassword,
  });
}
