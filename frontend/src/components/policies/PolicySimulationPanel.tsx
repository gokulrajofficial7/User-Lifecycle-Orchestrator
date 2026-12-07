import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Info, Play, ShieldAlert, XCircle } from 'lucide-react';
import { ApiError } from '@/api/client';
import {
  simulatePolicies,
  type PolicySimulationRequestPayload,
  type PolicySimulationResponseDto,
} from '@/api/policies';
import { Button, Pill } from '@/components/ui';
import { cn } from '@/lib/cn';

const simulationSchema = z.object({
  trigger: z.enum(['JOINER', 'MOVER', 'LEAVER']),
  department: z.string().trim().min(1, 'Department is required'),
  role: z.string().trim().min(1, 'Role is required'),
  employmentType: z.enum(['FULL_TIME', 'INTERN', 'CONTRACTOR']),
  location: z.string().trim().min(1, 'Location is required'),
});

type SimulationFormValues = z.infer<typeof simulationSchema>;

/**
 * Dry-run policy simulation panel calling POST /api/v1/policies/simulate.
 * Never creates provisioning tasks, access grants, or external connector calls.
 */
export function PolicySimulationPanel() {
  const [result, setResult] = useState<PolicySimulationResponseDto | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<SimulationFormValues>({
    resolver: zodResolver(simulationSchema),
    defaultValues: {
      trigger: 'JOINER',
      department: '',
      role: '',
      employmentType: 'FULL_TIME',
      location: '',
    },
  });

  const simMutation = useMutation({
    mutationFn: (payload: PolicySimulationRequestPayload) => simulatePolicies(payload),
    onSuccess: (data) => {
      setServerError(null);
      setResult(data);
    },
    onError: (err) => {
      setResult(null);
      setServerError(err instanceof ApiError ? err.message : 'Simulation failed.');
    },
  });

  const onSubmit = (values: SimulationFormValues) => {
    setServerError(null);
    simMutation.mutate({
      trigger: values.trigger,
      employee: {
        department: values.department.trim(),
        role: values.role.trim(),
        employmentType: values.employmentType,
        location: values.location.trim(),
      },
    });
  };

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
      {/* Left: Dry-run input form */}
      <section className="rounded-md border border-border-light bg-surface p-5 shadow-xs lg:col-span-5">
        <div className="mb-4 flex items-center justify-between gap-2">
          <div>
            <h2 className="text-[0.875rem] font-semibold text-primary-text">Dry-run parameters</h2>
            <p className="text-[0.8125rem] text-secondary-text">
              Evaluate active policies against a hypothetical subject.
            </p>
          </div>
          <Pill status="syncing" label="Dry-run" />
        </div>

        <div className="mb-4 flex items-start gap-2 rounded-sm border border-border-light bg-canvas px-3 py-2 text-[0.8125rem] text-secondary-text">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-status-syncing-text" aria-hidden="true" />
          <span>
            Read-only simulation: no provisioning tasks, access grants, or external API calls are
            executed.
          </span>
        </div>

        <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-3.5">
          <div className="space-y-1">
            <label
              htmlFor="sim-trigger"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Lifecycle trigger
            </label>
            <select
              id="sim-trigger"
              disabled={simMutation.isPending}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              {...register('trigger')}
            >
              <option value="JOINER">JOINER</option>
              <option value="MOVER">MOVER</option>
              <option value="LEAVER">LEAVER</option>
            </select>
          </div>

          <div className="space-y-1">
            <label
              htmlFor="sim-dept"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Department
            </label>
            <input
              id="sim-dept"
              type="text"
              disabled={simMutation.isPending}
              placeholder="e.g. Engineering"
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                errors.department ? 'border-status-failed-dot' : 'border-border-medium',
              )}
              {...register('department')}
            />
            {errors.department && (
              <p className="text-[0.8125rem] text-status-failed-text">
                {errors.department.message}
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="sim-role"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Job role
            </label>
            <input
              id="sim-role"
              type="text"
              disabled={simMutation.isPending}
              placeholder="e.g. Backend Engineer"
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                errors.role ? 'border-status-failed-dot' : 'border-border-medium',
              )}
              {...register('role')}
            />
            {errors.role && (
              <p className="text-[0.8125rem] text-status-failed-text">{errors.role.message}</p>
            )}
          </div>

          <div className="space-y-1">
            <label
              htmlFor="sim-type"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Employment type
            </label>
            <select
              id="sim-type"
              disabled={simMutation.isPending}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              {...register('employmentType')}
            >
              <option value="FULL_TIME">Full-time</option>
              <option value="INTERN">Intern</option>
              <option value="CONTRACTOR">Contractor</option>
            </select>
          </div>

          <div className="space-y-1">
            <label
              htmlFor="sim-location"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Location
            </label>
            <input
              id="sim-location"
              type="text"
              disabled={simMutation.isPending}
              placeholder="e.g. Remote"
              className={cn(
                'h-[2.75rem] w-full rounded-sm border bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink',
                errors.location ? 'border-status-failed-dot' : 'border-border-medium',
              )}
              {...register('location')}
            />
            {errors.location && (
              <p className="text-[0.8125rem] text-status-failed-text">{errors.location.message}</p>
            )}
          </div>

          <Button
            type="submit"
            variant="primary"
            size="md"
            isLoading={simMutation.isPending}
            className="w-full"
          >
            <Play className="h-3.5 w-3.5" aria-hidden="true" />
            Run dry-run simulation
          </Button>
        </form>
      </section>

      {/* Right: Simulation output */}
      <section className="rounded-md border border-border-light bg-surface p-5 shadow-xs lg:col-span-7">
        <h2 className="text-[0.875rem] font-semibold text-primary-text">Evaluation result</h2>
        <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
          Matched policies, unmatched explanations, and deduplicated actions.
        </p>

        {serverError && (
          <div
            role="alert"
            className="border-status-failed-dot/30 mt-4 flex items-start gap-2 rounded-sm border bg-status-failed-bg px-3.5 py-2.5 text-[0.8125rem] text-status-failed-text"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{serverError}</span>
          </div>
        )}

        {!result && !serverError && (
          <div className="mt-6 rounded-sm border border-dashed border-border-medium bg-canvas px-6 py-10 text-center text-[0.8125rem] text-secondary-text">
            Enter subject attributes and click <strong>Run dry-run simulation</strong> to inspect
            policy evaluation.
          </div>
        )}

        {result && (
          <div className="mt-4 space-y-5">
            {/* Summary strip */}
            <div className="grid grid-cols-3 divide-x divide-border-light rounded-sm border border-border-light bg-canvas text-[0.8125rem]">
              <div className="p-3">
                <p className="text-secondary-text">Matched policies</p>
                <p className="mt-0.5 font-mono text-[16px] font-semibold tabular-nums text-primary-text">
                  {result.matchedPolicies.length}
                </p>
              </div>
              <div className="p-3">
                <p className="text-secondary-text">Approval</p>
                <p className="mt-0.5 font-medium text-primary-text">
                  {result.requiresApproval ? 'Required' : 'Automatic'}
                </p>
              </div>
              <div className="p-3">
                <p className="text-secondary-text">Default expiry</p>
                <p className="mt-0.5 font-mono tabular-nums text-primary-text">
                  {result.defaultExpiryDays ? `${result.defaultExpiryDays} days` : 'None'}
                </p>
              </div>
            </div>

            {result.warnings.length > 0 && (
              <div className="border-status-pending-dot/30 rounded-sm border bg-status-pending-bg px-3.5 py-2.5 text-[0.8125rem] text-status-pending-text">
                <p className="flex items-center gap-1.5 font-medium">
                  <ShieldAlert className="h-4 w-4" aria-hidden="true" />
                  Warnings
                </p>
                <ul className="mt-1 list-disc space-y-0.5 pl-5">
                  {result.warnings.map((w, idx) => (
                    <li key={idx}>{w}</li>
                  ))}
                </ul>
              </div>
            )}

            {/* Deduplicated Actions */}
            <div>
              <h3 className="text-[0.8125rem] font-semibold text-primary-text">
                Deduplicated actions ({result.actions.length})
              </h3>
              {result.actions.length === 0 ? (
                <p className="mt-1.5 text-[0.8125rem] text-secondary-text">
                  No actions matched for this subject.
                </p>
              ) : (
                <ul className="mt-2 divide-y divide-border-light rounded-sm border border-border-light">
                  {result.actions.map((act, idx) => (
                    <li
                      key={idx}
                      className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5 text-[0.8125rem]"
                    >
                      <div className="flex items-center gap-2">
                        <span className="rounded-sm bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-primary-text">
                          {act.app}
                        </span>
                        <span className="font-mono text-primary-text">{act.type}</span>
                        {act.params && Object.keys(act.params).length > 0 && (
                          <span className="font-mono text-[0.8125rem] text-secondary-text">
                            {JSON.stringify(act.params)}
                          </span>
                        )}
                      </div>
                      <span className="font-mono text-[0.8125rem] text-secondary-text">
                        policies: {act.sourcePolicyIds.join(', ')}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {/* Matched & Unmatched */}
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <h3 className="text-[0.8125rem] font-semibold text-primary-text">Matched</h3>
                <ul className="mt-2 space-y-1.5 text-[0.8125rem]">
                  {result.matchedPolicies.map((m) => (
                    <li
                      key={m.id}
                      className="flex items-center gap-2 rounded-sm border border-border-light bg-canvas px-2.5 py-1.5"
                    >
                      <CheckCircle2
                        className="h-3.5 w-3.5 shrink-0 text-status-provisioned-text"
                        aria-hidden="true"
                      />
                      <span className="truncate font-medium text-primary-text">{m.name}</span>
                      <span className="ml-auto font-mono text-[0.8125rem] text-secondary-text">
                        p{m.priority}
                      </span>
                    </li>
                  ))}
                  {result.matchedPolicies.length === 0 && (
                    <li className="text-secondary-text">None</li>
                  )}
                </ul>
              </div>

              <div>
                <h3 className="text-[0.8125rem] font-semibold text-primary-text">Unmatched</h3>
                <ul className="mt-2 space-y-1.5 text-[0.8125rem]">
                  {result.unmatchedPolicies.map((u) => (
                    <li
                      key={u.id}
                      className="rounded-sm border border-border-light bg-canvas px-2.5 py-1.5"
                    >
                      <div className="flex items-center gap-1.5 font-medium text-primary-text">
                        <XCircle
                          className="h-3.5 w-3.5 shrink-0 text-secondary-text"
                          aria-hidden="true"
                        />
                        <span className="truncate">{u.name}</span>
                      </div>
                      <p className="mt-0.5 pl-5 text-[0.8125rem] text-secondary-text">{u.reason}</p>
                    </li>
                  ))}
                  {result.unmatchedPolicies.length === 0 && (
                    <li className="text-secondary-text">None</li>
                  )}
                </ul>
              </div>
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
