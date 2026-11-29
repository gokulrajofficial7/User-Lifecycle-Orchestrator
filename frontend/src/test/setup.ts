import '@testing-library/jest-dom';
import { vi } from 'vitest';

if (!import.meta.env.VITE_API_BASE_URL) {
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost:8080');
}
