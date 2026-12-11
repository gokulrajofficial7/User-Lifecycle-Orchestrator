import { getApiBaseUrl } from '@/api/config';
import { useAuthStore } from '@/stores/authStore';

const API_BASE_URL = getApiBaseUrl();

export interface ProblemDetailPayload {
  title?: string;
  status?: number;
  detail?: string;
  fieldErrors?: Record<string, string>;
}

export class ApiError extends Error {
  readonly status: number;
  readonly fieldErrors?: Record<string, string>;

  constructor(status: number, message: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const requestToken = useAuthStore.getState().accessToken;
  const headers = new Headers(init.headers);
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json, application/problem+json');
  }
  if (init.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (requestToken) {
    headers.set('Authorization', `Bearer ${requestToken}`);
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...init,
      headers,
    });
  } catch {
    throw new ApiError(0, 'Cannot reach server. Check your connection and try again.');
  }

  if (response.status === 204) {
    return undefined as T;
  }

  let payload: unknown = null;
  try {
    const text = await response.text();
    payload = text ? (JSON.parse(text) as unknown) : null;
  } catch {
    payload = null;
  }

  if (!response.ok) {
    const problem = (payload ?? {}) as ProblemDetailPayload;
    if (response.status === 401) {
      if (requestToken && useAuthStore.getState().accessToken === requestToken) {
        useAuthStore.getState().logout();
      }
      throw new ApiError(401, problem.detail || 'Session expired. Please sign in again.');
    }
    throw new ApiError(
      response.status,
      problem.detail || problem.title || `Request failed (${response.status})`,
      problem.fieldErrors,
    );
  }

  return payload as T;
}
