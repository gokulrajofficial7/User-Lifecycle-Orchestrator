/**
 * Returns the normalized backend API base URL for all frontend API clients.
 * Uses VITE_API_BASE_URL when configured, defaulting to http://localhost:8080 for local development.
 */
export function getApiBaseUrl(): string {
  const raw = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';
  return raw.replace(/\/+$/, '');
}
