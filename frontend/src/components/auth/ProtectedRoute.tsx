import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { Skeleton } from '@/components/ui';
import { getDefaultHomeRoute, useAuthStore, type UserRole } from '@/stores/authStore';

export interface ProtectedRouteProps {
  allowedRoles?: UserRole[];
}

/**
 * Route guard that waits for session restoration, redirects unauthenticated users to /login,
 * and enforces optional role restrictions for HR_ADMIN-only routes.
 */
export function ProtectedRoute({ allowedRoles }: ProtectedRouteProps = {}) {
  const status = useAuthStore((s) => s.status);
  const accessToken = useAuthStore((s) => s.accessToken);
  const user = useAuthStore((s) => s.user);
  const location = useLocation();

  if (status === 'restoring') {
    return (
      <div
        role="status"
        aria-label="Restoring session"
        className="flex min-h-screen items-center justify-center bg-canvas p-6"
      >
        <div className="w-full max-w-xs space-y-4 rounded-md border border-border-light bg-surface p-5 shadow-sm">
          <OrchestratorLogo size={28} subtitle="Restoring session..." />
          <div className="space-y-2.5">
            <Skeleton className="h-3 w-full" />
            <Skeleton className="h-3 w-2/3" />
          </div>
        </div>
      </div>
    );
  }

  if (status !== 'authenticated' || !accessToken) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (allowedRoles && user && !allowedRoles.includes(user.role)) {
    return <Navigate to={getDefaultHomeRoute(user.role)} replace />;
  }

  return <Outlet />;
}
