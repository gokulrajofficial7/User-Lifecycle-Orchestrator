import { describe, it, expect, beforeEach } from 'vitest';
import { AUTH_TOKEN_STORAGE_KEY, useAuthStore } from '@/stores/authStore';

describe('useAuthStore', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
    useAuthStore.getState().logout();
  });

  it('stores token in sessionStorage only on setSession', () => {
    const user = {
      id: 1,
      name: 'Ada Lovelace',
      email: 'ada@ulo.dev',
      role: 'HR_ADMIN' as const,
    };

    useAuthStore.getState().setSession('jwt-token-123', user);

    const state = useAuthStore.getState();
    expect(state.accessToken).toBe('jwt-token-123');
    expect(state.user).toEqual(user);
    expect(state.status).toBe('authenticated');
    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe('jwt-token-123');
    expect(window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  });

  it('clears state and sessionStorage on logout', () => {
    useAuthStore.getState().setSession('jwt-token-123', {
      id: 2,
      name: 'Grace Hopper',
      email: 'grace@ulo.dev',
      role: 'MANAGER',
    });

    useAuthStore.getState().logout();

    const state = useAuthStore.getState();
    expect(state.accessToken).toBeNull();
    expect(state.user).toBeNull();
    expect(state.status).toBe('unauthenticated');
    expect(window.sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  });

  it('updates status via setStatus', () => {
    useAuthStore.getState().setStatus('restoring');
    expect(useAuthStore.getState().status).toBe('restoring');
  });
});
