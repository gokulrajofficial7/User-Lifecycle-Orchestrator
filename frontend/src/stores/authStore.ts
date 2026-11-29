import { create } from 'zustand';

export type UserRole = 'HR_ADMIN' | 'MANAGER';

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
  setSession: (accessToken, user) => {
    writeStoredToken(accessToken);
    set({ accessToken, user, status: 'authenticated' });
  },
  setStatus: (status) => set({ status }),
  logout: () => {
    writeStoredToken(null);
    set({ accessToken: null, user: null, status: 'unauthenticated' });
  },
}));
