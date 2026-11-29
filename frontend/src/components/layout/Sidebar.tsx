import { NavLink } from 'react-router-dom';
import { LogOut, Settings, X } from 'lucide-react';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { cn } from '@/lib/cn';
import { getInitials } from '@/lib/employeeStatus';
import { useAuthStore } from '@/stores/authStore';
import { NAV_GROUPS } from './navigation';

export interface SidebarProps {
  open?: boolean;
  onClose?: () => void;
}

/**
 * Fixed 232px primary navigation sidebar matching 03-dashboard.png and 04-people-with-drawer.png.
 */
export function Sidebar({ open = false, onClose }: SidebarProps) {
  const user = useAuthStore((s) => s.user);
  const logout = useAuthStore((s) => s.logout);

  const sidebarContent = (
    <aside className="flex h-screen w-sidebar shrink-0 flex-col border-r border-border-light bg-surface">
      <div className="flex h-14 items-center justify-between border-b border-border-light px-4">
        <OrchestratorLogo size={26} />
        {onClose && (
          <button
            type="button"
            onClick={onClose}
            aria-label="Close navigation"
            className="inline-flex h-7 w-7 items-center justify-center rounded-sm text-secondary-text hover:bg-canvas hover:text-primary-text lg:hidden"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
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
                      onClick={onClose}
                      className={({ isActive }) =>
                        cn(
                          'flex items-center gap-2.5 rounded-sm px-2.5 py-1.5 text-[13px] font-medium transition-colors',
                          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                          isActive
                            ? 'bg-status-syncing-bg/70 text-status-syncing-text'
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

      <div className="space-y-2 border-t border-border-light p-3">
        <NavLink
          to="/reports"
          onClick={onClose}
          className="flex items-center gap-2.5 rounded-sm px-2.5 py-1.5 text-[13px] font-medium text-secondary-text transition-colors hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
        >
          <Settings className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>Settings</span>
        </NavLink>

        <div className="flex items-center justify-between gap-2 rounded-sm bg-canvas px-2.5 py-2">
          <div className="flex min-w-0 items-center gap-2">
            <span className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-status-syncing-bg font-mono text-[11px] font-semibold text-status-syncing-text">
              {getInitials(user?.name ?? 'User')}
            </span>
            <div className="min-w-0">
              <p className="truncate text-[12px] font-medium text-primary-text">
                {user?.name ?? 'Authenticated User'}
              </p>
              <p className="truncate font-mono text-[10px] text-secondary-text">
                {user?.role ?? 'HR_ADMIN'}
              </p>
            </div>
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

  return (
    <>
      {/* Desktop persistent sidebar */}
      <div className="hidden lg:block">{sidebarContent}</div>

      {/* Tablet/Mobile slide-over sidebar */}
      {open && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div
            className="fixed inset-0 bg-ink/30"
            onClick={onClose}
            aria-hidden="true"
          />
          <div className="relative z-10">{sidebarContent}</div>
        </div>
      )}
    </>
  );
}
