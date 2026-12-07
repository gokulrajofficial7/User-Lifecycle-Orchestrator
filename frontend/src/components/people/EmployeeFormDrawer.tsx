import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle } from 'lucide-react';
import { ApiError } from '@/api/client';
import {
  createEmployee,
  updateEmployee,
  type EmployeeDto,
  type EmployeeRequestPayload,
} from '@/api/employees';
import { listManagers } from '@/api/users';
import { Button, Drawer, useToastStore } from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

const employeeFormSchema = z
  .object({
    name: z.string().trim().min(1, 'Name is required').max(150, 'Max 150 characters'),
    email: z.string().trim().min(1, 'Email is required').email('Enter a valid email').max(255),
    githubUsername: z.string().trim().max(100, 'Max 100 characters').optional(),
    discordId: z.string().trim().max(100, 'Max 100 characters').optional(),
    department: z.string().trim().min(1, 'Department is required').max(100),
    jobRole: z.string().trim().min(1, 'Job role is required').max(100),
    employmentType: z.enum(['FULL_TIME', 'INTERN', 'CONTRACTOR']),
    location: z.string().trim().min(1, 'Location is required').max(150),
    managerId: z.string().optional(),
    startDate: z.string().optional(),
    expiryDate: z.string().optional(),
  })
  .refine(
    (vals) => {
      if (vals.startDate && vals.expiryDate) {
        return vals.expiryDate >= vals.startDate;
      }
      return true;
    },
    { message: 'Expiry date cannot be before start date', path: ['expiryDate'] },
  );

type EmployeeFormValues = z.infer<typeof employeeFormSchema>;

export interface EmployeeFormDrawerProps {
  open: boolean;
  employee: EmployeeDto | null;
  onClose: () => void;
  onSaved?: (saved: EmployeeDto) => void;
}

/**
 * Reusable 520px Drawer form for creating or editing an employee using React Hook Form + Zod.
 */
export function EmployeeFormDrawer({ open, employee, onClose, onSaved }: EmployeeFormDrawerProps) {
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);
  const [serverError, setServerError] = useState<string | null>(null);

  const managersQuery = useQuery({
    queryKey: ['managers'],
    queryFn: listManagers,
    enabled: open && isHrAdmin,
  });

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<EmployeeFormValues>({
    resolver: zodResolver(employeeFormSchema),
    defaultValues: {
      name: '',
      email: '',
      githubUsername: '',
      discordId: '',
      department: '',
      jobRole: '',
      employmentType: 'FULL_TIME',
      location: '',
      managerId: '',
      startDate: '',
      expiryDate: '',
    },
  });

  useEffect(() => {
    if (!open) return;
    setServerError(null);
    if (employee) {
      reset({
        name: employee.name,
        email: employee.email,
        githubUsername: employee.githubUsername ?? '',
        discordId: employee.discordId ?? '',
        department: employee.department,
        jobRole: employee.jobRole,
        employmentType: employee.employmentType,
        location: employee.location,
        managerId: employee.managerId ? String(employee.managerId) : '',
        startDate: employee.startDate ?? '',
        expiryDate: employee.expiryDate ?? '',
      });
    } else {
      reset({
        name: '',
        email: '',
        githubUsername: '',
        discordId: '',
        department: '',
        jobRole: '',
        employmentType: 'FULL_TIME',
        location: '',
        managerId: !isHrAdmin && user ? String(user.id) : '',
        startDate: '',
        expiryDate: '',
      });
    }
  }, [open, employee, reset, isHrAdmin, user]);

  const saveMutation = useMutation({
    mutationFn: (payload: EmployeeRequestPayload) =>
      employee ? updateEmployee(employee.id, payload) : createEmployee(payload),
    onSuccess: async (saved) => {
      pushToast({
        variant: 'success',
        title: employee ? 'Employee updated' : 'Employee created',
        description: `${saved.name} (${saved.status}) saved.`,
      });
      await queryClient.invalidateQueries({ queryKey: ['employees'] });
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      onSaved?.(saved);
      onClose();
    },
    onError: (err) => {
      if (err instanceof ApiError) {
        if (err.fieldErrors) {
          for (const [field, msg] of Object.entries(err.fieldErrors)) {
            if (field in employeeFormSchema.innerType().shape) {
              setError(field as keyof EmployeeFormValues, { type: 'server', message: msg });
            }
          }
        }
        setServerError(err.message);
        return;
      }
      setServerError('Unable to save employee.');
    },
  });

  const onSubmit = (values: EmployeeFormValues) => {
    setServerError(null);
    const parsedManagerId =
      values.managerId && values.managerId.trim() !== '' ? Number(values.managerId) : null;

    const payload: EmployeeRequestPayload = {
      name: values.name.trim(),
      email: values.email.trim(),
      githubUsername: values.githubUsername?.trim() || null,
      discordId: values.discordId?.trim() || null,
      department: values.department.trim(),
      jobRole: values.jobRole.trim(),
      employmentType: values.employmentType,
      location: values.location.trim(),
      managerId: isHrAdmin ? parsedManagerId : (user?.id ?? null),
      startDate: values.startDate || null,
      expiryDate: values.expiryDate || null,
    };
    saveMutation.mutate(payload);
  };

  const pending = isSubmitting || saveMutation.isPending;

  return (
    <Drawer
      open={open}
      onClose={onClose}
      title={employee ? 'Edit employee' : 'New employee'}
      subtitle={
        employee
          ? `Updating ${employee.name} (status remains ${employee.status})`
          : 'Creates a new lifecycle subject in DRAFT status.'
      }
      footer={
        <div className="flex w-full justify-end gap-2">
          <Button variant="secondary" size="sm" onClick={onClose} disabled={pending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="employee-form"
            variant="primary"
            size="sm"
            isLoading={pending}
          >
            {employee ? 'Save changes' : 'Create employee'}
          </Button>
        </div>
      }
    >
      <form id="employee-form" onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        {serverError && (
          <div
            role="alert"
            className="border-status-failed-dot/30 flex items-start gap-2 rounded-sm border bg-status-failed-bg px-3 py-2.5 text-[0.8125rem] text-status-failed-text"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{serverError}</span>
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div className="space-y-1 sm:col-span-2">
            <label
              htmlFor="emp-name"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Full name
            </label>
            <input
              id="emp-name"
              type="text"
              disabled={pending}
              aria-invalid={Boolean(errors.name)}
              aria-describedby={errors.name ? 'emp-name-error' : undefined}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                errors.name ? 'border-status-failed-dot' : 'border-border-control',
              )}
              {...register('name')}
            />
            {errors.name && (
              <p
                id="emp-name-error"
                aria-live="polite"
                className="text-[0.8125rem] text-status-failed-text"
              >
                {errors.name.message}
              </p>
            )}
          </div>

          <div className="space-y-1 sm:col-span-2">
            <label
              htmlFor="emp-email"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Work email
            </label>
            <input
              id="emp-email"
              type="email"
              disabled={pending}
              aria-invalid={Boolean(errors.email)}
              aria-describedby={errors.email ? 'emp-email-error' : undefined}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                errors.email ? 'border-status-failed-dot' : 'border-border-control',
              )}
              {...register('email')}
            />
            {errors.email && (
              <p
                id="emp-email-error"
                aria-live="polite"
                className="text-[0.8125rem] text-status-failed-text"
              >
                {errors.email.message}
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-dept"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Department
            </label>
            <input
              id="emp-dept"
              type="text"
              disabled={pending}
              aria-invalid={Boolean(errors.department)}
              aria-describedby={errors.department ? 'emp-dept-error' : undefined}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                errors.department ? 'border-status-failed-dot' : 'border-border-control',
              )}
              {...register('department')}
            />
            {errors.department && (
              <p
                id="emp-dept-error"
                aria-live="polite"
                className="text-[0.8125rem] text-status-failed-text"
              >
                {errors.department.message}
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-role"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Job role
            </label>
            <input
              id="emp-role"
              type="text"
              disabled={pending}
              aria-invalid={Boolean(errors.jobRole)}
              aria-describedby={errors.jobRole ? 'emp-role-error' : undefined}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                errors.jobRole ? 'border-status-failed-dot' : 'border-border-control',
              )}
              {...register('jobRole')}
            />
            {errors.jobRole && (
              <p
                id="emp-role-error"
                aria-live="polite"
                className="text-[0.8125rem] text-status-failed-text"
              >
                {errors.jobRole.message}
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-type"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Employment type
            </label>
            <select
              id="emp-type"
              disabled={pending}
              className="h-[2.75rem] w-full rounded-sm border border-border-control bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal"
              {...register('employmentType')}
            >
              <option value="FULL_TIME">Full-time</option>
              <option value="INTERN">Intern</option>
              <option value="CONTRACTOR">Contractor</option>
            </select>
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-location"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Location
            </label>
            <input
              id="emp-location"
              type="text"
              disabled={pending}
              aria-invalid={Boolean(errors.location)}
              aria-describedby={errors.location ? 'emp-location-error' : undefined}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                errors.location ? 'border-status-failed-dot' : 'border-border-control',
              )}
              {...register('location')}
            />
            {errors.location && (
              <p
                id="emp-location-error"
                aria-live="polite"
                className="text-[0.8125rem] text-status-failed-text"
              >
                {errors.location.message}
              </p>
            )}
          </div>

          <div className="space-y-1 sm:col-span-2">
            <label
              htmlFor="emp-manager"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Manager
            </label>
            {isHrAdmin ? (
              <select
                id="emp-manager"
                disabled={pending || managersQuery.isLoading}
                className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
                {...register('managerId')}
              >
                <option value="">Unassigned</option>
                {(managersQuery.data ?? []).map((m) => (
                  <option key={m.id} value={String(m.id)}>
                    {m.name} ({m.email})
                  </option>
                ))}
              </select>
            ) : (
              <p
                id="emp-manager"
                className="rounded-sm border border-border-light bg-canvas px-3 py-2 text-[0.8125rem] text-secondary-text"
              >
                Assigned to your manager account ({user?.name})
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-github"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              GitHub username
            </label>
            <input
              id="emp-github"
              type="text"
              disabled={pending}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              {...register('githubUsername')}
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-discord"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Discord ID
            </label>
            <input
              id="emp-discord"
              type="text"
              disabled={pending}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              {...register('discordId')}
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-start"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Start date
            </label>
            <input
              id="emp-start"
              type="date"
              disabled={pending}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              {...register('startDate')}
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="emp-expiry"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Expiry date
            </label>
            <input
              id="emp-expiry"
              type="date"
              disabled={pending}
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                errors.expiryDate ? 'border-status-failed-dot' : 'border-border-medium',
              )}
              {...register('expiryDate')}
            />
            {errors.expiryDate && (
              <p className="text-[0.8125rem] text-status-failed-text">
                {errors.expiryDate.message}
              </p>
            )}
          </div>
        </div>
      </form>
    </Drawer>
  );
}
