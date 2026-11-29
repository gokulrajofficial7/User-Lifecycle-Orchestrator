import { NavLink } from 'react-router-dom';
import { LogOut, Shield } from 'lucide-react';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';
import { NAV_GROUPS } from './navigation';

/**
 * Fixed 232px primary navigation sidebar with grouped routes and session footer.
 */
export function Sidebar() {
  const user = useAuthStore((s) => s.user);
  const logout = useAuthStore((s) => s.logout);

  return (
    <aside className="flex h-screen w-sidebar shrink-0 flex-col border-r border-border-light bg-surface">
      <div className="flex h-14 items-center gap-2.5 border-b border-border-light px-4">
        <div className="flex h-7 w-7 items-center justify-center rounded-sm bg-ink text-surface">
          <Shield className="h-4 w-4" aria-hidden="true" />
        </div>
        <div className="min-w-0">
          <p className="truncate text-[13px] font-semibold leading-4 text-primary-text">ULO</p>
          <p className="truncate text-[11px] leading-3 text-secondary-text">Lifecycle Governance</p>
        </div>
      </div>

      <nav aria-label="Primary navigation" className="flex-1 space-y-5 overflow-y-auto px-3 py-4">
        {NAV_GROUPS.map((group) => (
          <div key={group.label}>
            <p className="px-2 text-[10px] font-semibold uppercase tracking-[0.06em] text-secondary-text">
              {group.label}
            </p>
            <ul className="mt-1.5 space-y-0.5">
              {group.items.map((item) => {
                const Icon = item.icon;
                return (
                  <li key={item.path}>
                    <NavLink
                      to={item.path}
                      className={({ isActive }) =>
                        cn(
                          'flex items-center gap-2.5 rounded-sm px-2.5 py-1.5 text-[13px] font-medium transition-colors',
                          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                          isActive
                            ? 'bg-ink text-surface'
                            : 'text-secondary-text hover:bg-canvas hover:text-primary-text',
                        )
                      }
                    >
                      <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                      <span className="truncate">{item.label}</span>
                    </NavLink>
                  </li>
                );
              })}
            </ul>
          </div>
        ))}
      </nav>

      <div className="border-t border-border-light p-3">
        <div className="flex items-center justify-between gap-2 rounded-sm bg-canvas px-2.5 py-2">
          <div className="min-w-0">
            <p className="truncate text-[12px] font-medium text-primary-text">
              {user?.name ?? 'Authenticated User'}
            </p>
            <p className="truncate font-mono text-[10px] text-secondary-text">
              {user?.role ?? 'HR_ADMIN'}
            </p>
          </div>
          <button
            type="button"
            onClick={logout}
            aria-label="Sign out"
            title="Sign out"
            className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-sm text-secondary-text hover:bg-surface hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          >
            <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        </div>
      </div>
    </aside>
  );
}
