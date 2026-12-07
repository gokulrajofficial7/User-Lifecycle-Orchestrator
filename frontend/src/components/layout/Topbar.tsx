import { Menu } from 'lucide-react';
import { useLocation } from 'react-router-dom';
import { useAuthStore } from '@/stores/authStore';
import { AccountMenu } from './AccountMenu';
import { GlobalSearchBox } from './GlobalSearchBox';
import { NotificationsMenu } from './NotificationsMenu';
import { getRouteBreadcrumb } from './navigation';

export interface TopbarProps {
  onOpenSidebar?: () => void;
}

/**
 * 4rem authenticated top header displaying breadcrumb, global search bar (⌘K),
 * persistent notification bell, and clickable operator account menu.
 */
export function Topbar({ onOpenSidebar }: TopbarProps) {
  const { pathname } = useLocation();
  const user = useAuthStore((s) => s.user);
  const breadcrumb = getRouteBreadcrumb(pathname);
  const isEmployee = user?.role === 'EMPLOYEE';

  return (
    <header className="sticky top-0 z-[20] flex h-[4rem] shrink-0 items-center justify-between gap-[1rem] border-b border-border-light bg-surface px-[1.5rem] lg:px-[clamp(1.5rem,2.2vw,3rem)]">
      <div className="flex min-w-0 items-center gap-[0.75rem]">
        {onOpenSidebar && (
          <button
            type="button"
            onClick={onOpenSidebar}
            aria-label="Open navigation"
            className="inline-flex h-[2.5rem] w-[2.5rem] items-center justify-center rounded-[0.5rem] border border-border-light bg-surface text-text-soft hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft lg:hidden"
          >
            <Menu className="h-[1.25rem] w-[1.25rem]" aria-hidden="true" />
          </button>
        )}
        <nav
          aria-label="Breadcrumb"
          className="flex min-w-0 items-center gap-[0.5rem] text-[0.9375rem]"
        >
          <span className="hidden text-secondary-text sm:inline">{breadcrumb.group}</span>
          <span className="hidden text-border-medium sm:inline" aria-hidden="true">
            /
          </span>
          <span className="truncate font-semibold text-primary-text">{breadcrumb.title}</span>
        </nav>
      </div>

      {!isEmployee && (
        <div className="hidden flex-1 justify-center md:flex">
          <GlobalSearchBox />
        </div>
      )}

      <div className="flex items-center gap-[0.5rem]">
        <NotificationsMenu />
        <AccountMenu />
      </div>
    </header>
  );
}
