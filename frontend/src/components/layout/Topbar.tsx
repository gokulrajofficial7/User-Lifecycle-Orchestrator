import { Bell, Menu, Search } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { getInitials } from '@/lib/employeeStatus';
import { useAuthStore } from '@/stores/authStore';
import { getRouteBreadcrumb } from './navigation';

export interface TopbarProps {
  onOpenSidebar?: () => void;
}

/**
 * Top bar displaying breadcrumbs, command search trigger, notifications icon, and operator badge.
 */
export function Topbar({ onOpenSidebar }: TopbarProps) {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const breadcrumb = getRouteBreadcrumb(pathname);

  return (
    <header className="sticky top-0 z-[20] flex h-14 shrink-0 items-center justify-between gap-4 border-b border-border-light bg-surface px-4 sm:px-6">
      <div className="flex min-w-0 items-center gap-3">
        {onOpenSidebar && (
          <button
            type="button"
            onClick={onOpenSidebar}
            aria-label="Open navigation"
            className="inline-flex h-10 w-10 items-center justify-center rounded-sm border border-border-light bg-surface text-secondary-text hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal lg:hidden"
          >
            <Menu className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
        <nav aria-label="Breadcrumb" className="flex min-w-0 items-center gap-1.5 text-[13px]">
          <span className="hidden text-secondary-text sm:inline">{breadcrumb.group}</span>
          <span className="hidden text-border-medium sm:inline" aria-hidden="true">
            /
          </span>
          <span className="truncate font-medium text-primary-text">{breadcrumb.title}</span>
        </nav>
      </div>

      <button
        type="button"
        onClick={() => navigate('/people')}
        className="hidden h-8 w-72 items-center justify-between rounded-sm border border-border-light bg-canvas px-3 text-[12px] text-secondary-text transition-colors hover:border-border-medium hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink md:flex"
      >
        <span className="flex items-center gap-2">
          <Search className="h-3.5 w-3.5" aria-hidden="true" />
          <span>Search people, policies...</span>
        </span>
        <kbd className="rounded border border-border-light bg-surface px-1.5 py-0.5 font-mono text-[10px] text-secondary-text">
          ⌘K
        </kbd>
      </button>

      <div className="flex items-center gap-2.5">
        <button
          type="button"
          aria-label="Notifications"
          title="No unread notifications"
          className="inline-flex h-9 w-9 items-center justify-center rounded-sm text-secondary-text hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal"
        >
          <Bell className="h-4 w-4" aria-hidden="true" />
        </button>

        {user && (
          <div className="flex items-center gap-2">
            <span className="hidden rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[11px] font-medium text-primary-text sm:inline">
              {user.role}
            </span>
            <span
              title={`${user.name} (${user.email})`}
              className="inline-flex h-7 w-7 items-center justify-center rounded-full bg-status-syncing-bg font-mono text-[11px] font-semibold text-status-syncing-text"
            >
              {getInitials(user.name)}
            </span>
          </div>
        )}
      </div>
    </header>
  );
}
