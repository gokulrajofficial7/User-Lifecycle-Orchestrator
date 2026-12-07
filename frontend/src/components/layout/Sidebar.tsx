import { useEffect, useRef } from 'react';
import { NavLink } from 'react-router-dom';
import { LogOut, X } from 'lucide-react';
import { logoutSession } from '@/api/auth';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { cn } from '@/lib/cn';
import { getInitials } from '@/lib/employeeStatus';
import { useAuthStore } from '@/stores/authStore';
import { EMPLOYEE_NAV_GROUPS, NAV_GROUPS } from './navigation';

export interface SidebarProps {
  open?: boolean;
  onClose?: () => void;
}

/**
 * Persistent 15.5rem primary navigation sidebar with Electron Orbit logo,
 * sentence-case group labels, 2.5rem nav items, and Escape-dismissible mobile drawer.
 */
export function Sidebar({ open = false, onClose }: SidebarProps) {
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const logout = useAuthStore((s) => s.logout);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!open || !onClose) return;

    previousFocusRef.current = document.activeElement as HTMLElement | null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      const trigger = previousFocusRef.current;
      if (trigger && typeof trigger.focus === 'function') {
        requestAnimationFrame(() => trigger.focus());
      }
    };
  }, [open, onClose]);

  const sidebarContent = (
    <aside className="flex h-screen w-sidebar shrink-0 flex-col border-r border-border-light bg-surface lg:sticky lg:top-0 lg:h-screen">
      <div className="flex h-[4rem] items-center justify-between border-b border-border-light px-[1.25rem]">
        <OrchestratorLogo size={36} subtitle="User lifecycle console" />
        {onClose && (
          <button
            ref={closeButtonRef}
            type="button"
            onClick={onClose}
            aria-label="Close navigation"
            className="inline-flex h-[2.5rem] w-[2.5rem] items-center justify-center rounded-[0.5rem] text-text-soft transition-colors duration-fast ease-standard hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft lg:hidden"
          >
            <X className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
          </button>
        )}
      </div>

      <nav
        aria-label="Primary navigation"
        className="flex-1 space-y-[1.5rem] overflow-y-auto px-[0.875rem] py-[1.25rem]"
      >
        {(user?.role === 'EMPLOYEE' ? EMPLOYEE_NAV_GROUPS : NAV_GROUPS).map((group) => {
          const visibleItems = group.items.filter(
            (item) => !item.roles || (user && item.roles.includes(user.role)),
          );
          if (visibleItems.length === 0) return null;
          return (
            <div key={group.label}>
              <p className="px-[0.75rem] text-[0.8125rem] font-semibold text-text-soft">
                {group.label}
              </p>
              <ul className="mt-[0.375rem] space-y-[0.25rem]">
                {visibleItems.map((item) => {
                  const Icon = item.icon;
                  return (
                    <li key={item.path}>
                      <NavLink
                        to={item.path}
                        onClick={onClose}
                        className={({ isActive }) =>
                          cn(
                            'flex h-[2.5rem] items-center gap-[0.75rem] rounded-[0.5rem] px-[0.75rem] text-[0.9375rem] font-medium transition-colors duration-fast ease-standard',
                            'focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
                            isActive
                              ? 'bg-teal-soft/70 border-l-[0.25rem] border-accent-teal font-semibold text-teal-deep'
                              : 'text-text-soft hover:bg-canvas hover:text-primary-text',
                          )
                        }
                      >
                        <Icon className="h-[1.125rem] w-[1.125rem] shrink-0" aria-hidden="true" />
                        <span className="truncate">{item.label}</span>
                      </NavLink>
                    </li>
                  );
                })}
              </ul>
            </div>
          );
        })}
      </nav>

      <div className="border-t border-border-light p-[0.875rem]">
        <div className="flex items-center justify-between gap-[0.5rem] rounded-[0.5rem] bg-canvas px-[0.75rem] py-[0.625rem]">
          <div className="flex min-w-0 items-center gap-[0.625rem]">
            <span className="inline-flex h-[2.25rem] w-[2.25rem] shrink-0 items-center justify-center rounded-full bg-teal-soft font-mono text-[0.8125rem] font-semibold text-teal-deep">
              {getInitials(user?.name ?? 'User')}
            </span>
            <div className="min-w-0">
              <p className="truncate text-[0.9375rem] font-semibold text-primary-text">
                {user?.name ?? 'Authenticated User'}
              </p>
              <p className="truncate text-[0.8125rem] text-secondary-text">
                {user?.role === 'MANAGER'
                  ? 'Manager'
                  : user?.role === 'EMPLOYEE'
                    ? 'Employee'
                    : 'HR admin'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => {
              const token = accessToken;
              logout();
              if (token) {
                void logoutSession(token).catch(() => {
                  // Best-effort revocation; local session already cleared.
                });
              }
            }}
            aria-label="Sign out"
            title="Sign out"
            className="inline-flex h-[2.5rem] w-[2.5rem] shrink-0 items-center justify-center rounded-[0.5rem] text-text-soft transition-colors duration-fast ease-standard hover:bg-surface hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
          >
            <LogOut className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
          </button>
        </div>
      </div>
    </aside>
  );

  return (
    <>
      <div className="hidden lg:block">{sidebarContent}</div>

      {open && (
        <div
          className="fixed inset-0 z-[50] flex lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Navigation menu"
        >
          <div
            className="fixed inset-0 bg-[#1B1F23]/40 backdrop-blur-[2px]"
            onClick={onClose}
            aria-hidden="true"
          />
          <div className="relative z-10">{sidebarContent}</div>
        </div>
      )}
    </>
  );
}
