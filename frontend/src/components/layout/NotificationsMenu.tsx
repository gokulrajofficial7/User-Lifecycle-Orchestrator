import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck, Loader2 } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import {
  getUnreadNotificationCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  markNotificationsBatchRead,
  type NotificationDto,
} from '@/api/features';
import { useAuthStore, type UserRole } from '@/stores/authStore';
import { cn } from '@/lib/cn';

function formatRelativeTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '';
  const diffMs = Date.now() - date.getTime();
  const minutes = Math.floor(diffMs / 60_000);
  if (minutes < 1) return 'Just now';
  if (minutes < 60) return `${minutes}m ago`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}h ago`;
  const days = Math.floor(hours / 24);
  return `${days}d ago`;
}

function resolveNotificationTarget(item: NotificationDto, role?: UserRole | null): string {
  if (role === 'EMPLOYEE') {
    if (item.entityType === 'APPROVAL' || item.entityType === 'APPROVAL_REQUEST') {
      return '/employee/requests';
    }
    return '/employee/notifications';
  }
  switch (item.entityType) {
    case 'EMPLOYEE':
      return item.entityId ? `/people?employeeId=${item.entityId}` : '/people';
    case 'APPROVAL':
      return '/approvals';
    case 'PROVISIONING':
      return '/workflows';
    case 'POLICY':
      return '/policies';
    case 'RESIDUE':
      return '/residue';
    default:
      return '/dashboard';
  }
}

/**
 * Header notification bell with persistent DB-backed unread count polling, dropdown list,
 * mark-as-read / mark-all-read actions, and click-to-navigate deep linking.
 */
export function NotificationsMenu() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const containerRef = useRef<HTMLDivElement>(null);
  const markedInSessionRef = useRef<Set<number>>(new Set());
  const [open, setOpen] = useState(false);

  const unreadQuery = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: getUnreadNotificationCount,
    refetchInterval: 30_000,
    staleTime: 10_000,
  });

  const listQuery = useQuery({
    queryKey: ['notifications', 'list'],
    queryFn: listNotifications,
    enabled: open,
    staleTime: 5_000,
  });

  const markReadMutation = useMutation({
    mutationFn: (id: number) => markNotificationRead(id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
  });

  const markAllMutation = useMutation({
    mutationFn: markAllNotificationsRead,
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
  });

  const markBatchMutation = useMutation({
    mutationFn: (ids: number[]) => markNotificationsBatchRead(ids),
    onSuccess: async (res) => {
      queryClient.setQueryData(['notifications', 'unread-count'], {
        unreadCount: res.unreadCount,
      });
      await queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (_err, ids) => {
      for (const id of ids) {
        markedInSessionRef.current.delete(id);
      }
    },
  });

  useEffect(() => {
    if (!open) {
      markedInSessionRef.current.clear();
      return;
    }
    const displayed = listQuery.data ?? [];
    const unreadIds = displayed
      .filter((item) => !item.read && !markedInSessionRef.current.has(item.id))
      .map((item) => item.id);
    if (unreadIds.length === 0) return;
    for (const id of unreadIds) {
      markedInSessionRef.current.add(id);
    }
    markBatchMutation.mutate(unreadIds);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, listQuery.data]);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const unreadCount = unreadQuery.data?.unreadCount ?? 0;
  const badgeText = unreadCount > 99 ? '99+' : String(unreadCount);
  const items = listQuery.data ?? [];

  const handleItemClick = (item: NotificationDto) => {
    if (!item.read) {
      markReadMutation.mutate(item.id);
    }
    setOpen(false);
    navigate(resolveNotificationTarget(item, user?.role));
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        aria-label={unreadCount > 0 ? `Notifications (${unreadCount} unread)` : 'Notifications'}
        aria-expanded={open}
        aria-haspopup="menu"
        onClick={() => setOpen((prev) => !prev)}
        className="relative inline-flex h-[2.5rem] w-[2.5rem] items-center justify-center rounded-[0.5rem] text-text-soft transition-colors hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
      >
        <Bell className="h-[1.25rem] w-[1.25rem]" aria-hidden="true" />
        {unreadCount > 0 && (
          <span
            aria-hidden="true"
            className="absolute right-1 top-1 inline-flex min-w-[1.125rem] items-center justify-center rounded-full bg-status-failed-dot px-1 text-[0.6875rem] font-bold leading-[1.125rem] text-white"
          >
            {badgeText}
          </span>
        )}
      </button>

      {open && (
        <div
          role="menu"
          aria-label="Notifications"
          className="absolute right-0 top-[calc(100%+0.375rem)] z-50 w-[min(23rem,calc(100vw-2rem))] overflow-hidden rounded-[0.625rem] border border-border-light bg-surface shadow-lg"
        >
          <div className="flex items-center justify-between border-b border-border-light px-4 py-2.5">
            <span className="text-[0.875rem] font-semibold text-primary-text">Notifications</span>
            <button
              type="button"
              disabled={unreadCount === 0 || markAllMutation.isPending}
              onClick={() => markAllMutation.mutate()}
              className="inline-flex items-center gap-1 text-[0.75rem] font-semibold text-accent-teal hover:underline disabled:cursor-not-allowed disabled:opacity-40"
            >
              <CheckCheck className="h-3.5 w-3.5" aria-hidden="true" />
              Mark all as read
            </button>
          </div>

          <div className="max-h-[22rem] divide-y divide-border-light overflow-y-auto">
            {listQuery.isLoading ? (
              <div className="flex items-center justify-center gap-2 px-4 py-6 text-[0.8125rem] text-secondary-text">
                <Loader2 className="h-4 w-4 animate-spin text-accent-teal" aria-hidden="true" />
                <span>Loading notifications...</span>
              </div>
            ) : listQuery.isError ? (
              <div className="px-4 py-5 text-center text-[0.8125rem] text-status-failed-text">
                Unable to load notifications right now.
              </div>
            ) : items.length === 0 ? (
              <div className="px-4 py-7 text-center">
                <p className="text-[0.875rem] font-medium text-primary-text">
                  You&apos;re all caught up
                </p>
                <p className="mt-0.5 text-[0.75rem] text-secondary-text">
                  Lifecycle approvals and provisioning alerts appear here.
                </p>
              </div>
            ) : (
              items.map((item) => (
                <div
                  key={item.id}
                  className={cn(
                    'flex items-start gap-2.5 px-4 py-3 transition-colors',
                    item.read ? 'bg-surface' : 'bg-teal-soft/25',
                  )}
                >
                  <span
                    aria-hidden="true"
                    className={cn(
                      'mt-1.5 h-2 w-2 shrink-0 rounded-full',
                      item.read ? 'bg-border-medium' : 'bg-accent-teal',
                    )}
                  />
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => handleItemClick(item)}
                    className="min-w-0 flex-1 text-left"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="truncate text-[0.8125rem] font-semibold text-primary-text">
                        {item.title}
                      </span>
                      <span className="shrink-0 text-[0.6875rem] text-secondary-text">
                        {formatRelativeTime(item.createdAt)}
                      </span>
                    </div>
                    <p className="mt-0.5 line-clamp-2 text-[0.75rem] text-text-soft">
                      {item.message}
                    </p>
                  </button>
                  {!item.read && (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        markReadMutation.mutate(item.id);
                      }}
                      className="hover:bg-teal-soft/40 shrink-0 rounded px-1.5 py-0.5 text-[0.6875rem] font-medium text-accent-teal"
                    >
                      Mark read
                    </button>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}
