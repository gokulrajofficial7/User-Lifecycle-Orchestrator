import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { Skeleton } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

/**
 * Route guard that waits for session restoration and redirects unauthenticated users to /login.
 */
export function ProtectedRoute() {
  const status = useAuthStore((s) => s.status);
  const accessToken = useAuthStore((s) => s.accessToken);
  const location = useLocation();

  if (status === 'restoring') {
    return (
      <div
        role="status"
        aria-label="Restoring session"
        className="flex min-h-screen items-center justify-center bg-canvas p-6"
      >
        <div className="w-full max-w-xs space-y-3 rounded-md border border-border-light bg-surface p-5 shadow-sm">
          <Skeleton className="h-4 w-32" />
          <Skeleton className="h-3 w-full" />
          <Skeleton className="h-3 w-2/3" />
        </div>
      </div>
    );
  }

  if (status !== 'authenticated' || !accessToken) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  return <Outlet />;
}
