import { create } from 'zustand';

export type UserRole = 'HR_ADMIN' | 'MANAGER' | 'EMPLOYEE';

export function getDefaultHomeRoute(role?: UserRole | null): string {
  return role === 'EMPLOYEE' ? '/employee/dashboard' : '/dashboard';
}

export interface AuthUser {
  id: number;
  name: string;
  email: string;
  role: UserRole;
}

export type AuthStatus = 'restoring' | 'authenticated' | 'unauthenticated';

export const AUTH_TOKEN_STORAGE_KEY = 'ulo_access_token';

/**
 * Reads the persisted access token from sessionStorage only.
 */
export function readStoredToken(): string | null {
  try {
    return window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

function writeStoredToken(token: string | null): void {
  try {
    if (token) {
      window.sessionStorage.setItem(AUTH_TOKEN_STORAGE_KEY, token);
    } else {
      window.sessionStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
    }
  } catch {
    // Ignore storage access errors in restricted environments
  }
}

export interface AuthState {
  accessToken: string | null;
  user: AuthUser | null;
  status: AuthStatus;
  logoutNonce: number;
  setSession: (accessToken: string, user: AuthUser) => void;
  setStatus: (status: AuthStatus) => void;
  logout: () => void;
}

/**
 * Global authentication state backed by sessionStorage for token persistence.
 */
export const useAuthStore = create<AuthState>((set) => ({
  accessToken: readStoredToken(),
  user: null,
  status: readStoredToken() ? 'restoring' : 'unauthenticated',
  logoutNonce: 0,
  setSession: (accessToken, user) => {
    writeStoredToken(accessToken);
    set({ accessToken, user, status: 'authenticated' });
  },
  setStatus: (status) => set({ status }),
  logout: () => {
    writeStoredToken(null);
    if (
      typeof navigator !== 'undefined' &&
      navigator.credentials &&
      typeof navigator.credentials.preventSilentAccess === 'function'
    ) {
      void navigator.credentials.preventSilentAccess().catch(() => {
        // Ignore unsupported environments
      });
    }
    set((state) => ({
      accessToken: null,
      user: null,
      status: 'unauthenticated',
      logoutNonce: state.logoutNonce + 1,
    }));
  },
}));
