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
  errors?: Record<string, string>;
  fieldErrors?: Record<string, string>;
}

export class AuthApiError extends Error {
  readonly status: number;
  readonly fieldErrors?: Record<string, string>;

  constructor(message: string, status: number, fieldErrors?: Record<string, string>) {
    super(message);
    this.name = 'AuthApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

function getApiBaseUrl(): string {
  const base = import.meta.env.VITE_API_BASE_URL ?? '';
  return base.replace(/\/+$/, '');
}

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
    response = await fetch(`${getApiBaseUrl()}/api/v1/auth/login`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      body: JSON.stringify(payload),
    });
  } catch {
    throw new AuthApiError(
      'Unable to reach the authentication server. Check your connection and try again.',
      0,
    );
  }

  if (!response.ok) {
    const problem = await parseProblemDetail(response);
    const fieldErrors = problem?.fieldErrors ?? problem?.errors;

    if (response.status === 401) {
      throw new AuthApiError(problem?.detail || 'Invalid credentials', 401);
    }
    if (response.status === 429) {
      throw new AuthApiError(
        problem?.detail || 'Too many sign-in attempts. Please wait and try again.',
        429,
      );
    }
    if (response.status === 400) {
      throw new AuthApiError(
        problem?.detail || 'Please check the highlighted fields and try again.',
        400,
        fieldErrors,
      );
    }

    throw new AuthApiError(
      problem?.detail || `Authentication failed (${response.status}).`,
      response.status,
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
