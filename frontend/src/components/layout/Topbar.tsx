import { useLocation } from 'react-router-dom';
import { useAuthStore } from '@/stores/authStore';
import { getRouteTitle } from './navigation';

/**
 * Top bar displaying the current section title and authenticated operator context.
 */
export function Topbar() {
  const { pathname } = useLocation();
  const user = useAuthStore((s) => s.user);
  const title = getRouteTitle(pathname);

  return (
    <header className="flex h-14 shrink-0 items-center justify-between border-b border-border-light bg-surface px-6">
      <div className="flex items-center gap-3">
        <h1 className="text-[15px] font-semibold tracking-[-0.01em] text-primary-text">{title}</h1>
      </div>
      <div className="flex items-center gap-3">
        {user && (
          <div className="flex items-center gap-2 text-[12px] text-secondary-text">
            <span className="hidden sm:inline">{user.email}</span>
            <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[11px] font-medium text-primary-text">
              {user.role}
            </span>
          </div>
        )}
      </div>
    </header>
  );
}
