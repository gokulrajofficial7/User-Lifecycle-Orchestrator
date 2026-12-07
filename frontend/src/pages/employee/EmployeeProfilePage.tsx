import { useQuery } from '@tanstack/react-query';
import { UserCheck } from 'lucide-react';
import { getEmployeeProfile } from '@/api/employeePortal';
import { EmptyState, Skeleton } from '@/components/ui';

export function EmployeeProfilePage() {
  const { data: profile, isLoading, error } = useQuery({
    queryKey: ['employee-portal', 'profile'],
    queryFn: getEmployeeProfile,
  });

  if (isLoading) {
    return <Skeleton className="h-64 w-full rounded-xl" />;
  }

  if (error || !profile) {
    return (
      <EmptyState
        icon={<UserCheck className="h-8 w-8" aria-hidden="true" />}
        title="Profile unavailable"
        description={error instanceof Error ? error.message : 'Could not load your profile.'}
      />
    );
  }

  const fields = [
    { label: 'Full Name', value: profile.name },
    { label: 'Work Email', value: profile.email },
    { label: 'Employee Code', value: profile.employeeCode },
    { label: 'Lifecycle Status', value: profile.status },
    { label: 'Department', value: profile.department },
    { label: 'Job Role', value: profile.jobRole },
    { label: 'Employment Type', value: profile.employmentType },
    { label: 'Location', value: profile.location || 'Not specified' },
    { label: 'Reporting Manager', value: profile.managerName || 'Unassigned' },
    { label: 'GitHub Username', value: profile.githubUsername || 'Not linked' },
    { label: 'Discord ID', value: profile.discordId || 'Not linked' },
    { label: 'Start Date', value: profile.startDate || 'Not set' },
  ];

  return (
    <div className="space-y-6">
      <header>
        <h1 className="text-2xl font-bold text-primary-text">My Profile</h1>
        <p className="mt-1 text-sm text-secondary-text">
          Read-only view of your TechNova identity record. Contact HR for employment updates.
        </p>
      </header>

      <section className="rounded-xl border border-border-light bg-surface p-6">
        <dl className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {fields.map((field) => (
            <div key={field.label} className="rounded-lg border border-border-light bg-canvas/50 p-4">
              <dt className="text-xs font-semibold uppercase tracking-wide text-secondary-text">
                {field.label}
              </dt>
              <dd className="mt-1 text-sm font-semibold text-primary-text">{field.value}</dd>
            </div>
          ))}
        </dl>
      </section>
    </div>
  );
}
