import { useQuery } from '@tanstack/react-query';
import { Activity } from 'lucide-react';
import { getEmployeeActivity } from '@/api/employeePortal';
import { EmptyState, Skeleton } from '@/components/ui';

export function EmployeeActivityPage() {
  const { data: items, isLoading, error } = useQuery({
    queryKey: ['employee-portal', 'activity'],
    queryFn: getEmployeeActivity,
  });

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-2xl font-bold text-primary-text">My Activity</h1>
        <p className="mt-1 text-sm text-secondary-text">
          Timeline of your access requests and provisioning events.
        </p>
      </header>

      {isLoading ? (
        <Skeleton className="h-48 w-full rounded-xl" />
      ) : error ? (
        <EmptyState
          icon={<Activity className="h-8 w-8" aria-hidden="true" />}
          title="Could not load activity"
          description={error instanceof Error ? error.message : 'Please try again.'}
        />
      ) : !items || items.length === 0 ? (
        <EmptyState
          icon={<Activity className="h-8 w-8" aria-hidden="true" />}
          title="No activity yet"
          description="Your personal access request and provisioning timeline will appear here."
        />
      ) : (
        <ol className="space-y-3">
          {items.map((item) => (
            <li
              key={item.id}
              className="flex flex-col justify-between gap-2 rounded-xl border border-border-light bg-surface p-4 sm:flex-row sm:items-center"
            >
              <div>
                <p className="text-sm font-semibold text-primary-text">{item.title}</p>
                <p className="text-xs text-secondary-text">{item.detail}</p>
              </div>
              <div className="flex items-center gap-3">
                <span className="rounded-full border border-border-light bg-canvas px-2.5 py-0.5 text-xs font-semibold text-primary-text">
                  {item.status}
                </span>
                <span className="text-xs text-text-soft">
                  {new Date(item.timestamp).toLocaleString()}
                </span>
              </div>
            </li>
          ))}
        </ol>
      )}
    </div>
  );
}
