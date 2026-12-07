import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck } from 'lucide-react';
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '@/api/features';
import { Button, EmptyState, Skeleton } from '@/components/ui';

export function EmployeeNotificationsPage() {
  const queryClient = useQueryClient();
  const { data: notifications, isLoading, error } = useQuery({
    queryKey: ['notifications', 'list'],
    queryFn: listNotifications,
  });

  const markOne = useMutation({
    mutationFn: markNotificationRead,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      queryClient.invalidateQueries({ queryKey: ['employee-portal', 'dashboard'] });
    },
  });

  const markAll = useMutation({
    mutationFn: markAllNotificationsRead,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      queryClient.invalidateQueries({ queryKey: ['employee-portal', 'dashboard'] });
    },
  });

  return (
    <div className="space-y-6">
      <header className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold text-primary-text">Notifications</h1>
          <p className="mt-1 text-sm text-secondary-text">
            Personal updates on your access requests and lifecycle changes.
          </p>
        </div>
        <Button
          variant="secondary"
          size="md"
          onClick={() => markAll.mutate()}
          disabled={markAll.isPending || !notifications?.some((n) => !n.read)}
        >
          <CheckCheck className="mr-2 h-4 w-4" aria-hidden="true" />
          Mark all read
        </Button>
      </header>

      {isLoading ? (
        <Skeleton className="h-48 w-full rounded-xl" />
      ) : error ? (
        <EmptyState
          icon={<Bell className="h-8 w-8" aria-hidden="true" />}
          title="Could not load notifications"
          description={error instanceof Error ? error.message : 'Please try again.'}
        />
      ) : !notifications || notifications.length === 0 ? (
        <EmptyState
          icon={<Bell className="h-8 w-8" aria-hidden="true" />}
          title="You are all caught up"
          description="New updates about your access requests and provisioning will appear here."
        />
      ) : (
        <div className="divide-y divide-border-light overflow-hidden rounded-xl border border-border-light bg-surface">
          {notifications.map((item) => (
            <div
              key={item.id}
              className={`flex items-start justify-between gap-4 p-4 ${
                item.read ? 'bg-surface' : 'bg-teal-soft/20'
              }`}
            >
              <div>
                <p className="text-sm font-semibold text-primary-text">{item.title}</p>
                <p className="mt-0.5 text-sm text-secondary-text">{item.message}</p>
                <p className="mt-1 text-xs text-text-soft">
                  {new Date(item.createdAt).toLocaleString()}
                </p>
              </div>
              {!item.read && (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => markOne.mutate(item.id)}
                  disabled={markOne.isPending}
                >
                  Mark read
                </Button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
