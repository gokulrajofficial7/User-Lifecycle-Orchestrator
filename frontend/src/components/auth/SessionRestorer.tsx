import { useEffect } from 'react';
import { fetchCurrentUser } from '@/api/auth';
import { useAuthStore } from '@/stores/authStore';

/**
 * Restores an existing sessionStorage JWT on page reload via GET /api/v1/auth/me.
 */
export function SessionRestorer() {
  const status = useAuthStore((s) => s.status);
  const accessToken = useAuthStore((s) => s.accessToken);
  const setSession = useAuthStore((s) => s.setSession);
  const logout = useAuthStore((s) => s.logout);

  useEffect(() => {
    if (status !== 'restoring' || !accessToken) {
      return;
    }

    let cancelled = false;

    fetchCurrentUser(accessToken)
      .then((user) => {
        if (!cancelled) {
          setSession(accessToken, user);
        }
      })
      .catch(() => {
        if (!cancelled) {
          logout();
        }
      });

    return () => {
      cancelled = true;
    };
  }, [accessToken, logout, setSession, status]);

  return null;
}
