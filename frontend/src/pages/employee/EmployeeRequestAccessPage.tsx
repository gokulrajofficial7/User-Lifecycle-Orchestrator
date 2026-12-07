import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import {
  getEmployeeCatalog,
  submitEmployeeAccessRequest,
  type EmployeePolicyApp,
} from '@/api/employeePortal';
import { Button, useToastStore } from '@/components/ui';

const SYSTEM_OPTIONS: Array<{ value: EmployeePolicyApp; label: string; hint: string }> = [
  { value: 'GITHUB', label: 'GitHub', hint: 'Example: eng-core, platform-docs' },
  { value: 'DISCORD', label: 'Discord', hint: 'Example: engineering, community-support' },
  { value: 'SLACK', label: 'Slack', hint: 'Example: #eng-deployments, #product-releases' },
  { value: 'EMAIL', label: 'Email / Mailing List', hint: 'Example: release-notes@technova.example' },
];

export function EmployeeRequestAccessPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [targetSystem, setTargetSystem] = useState<EmployeePolicyApp>('GITHUB');
  const [entitlementKey, setEntitlementKey] = useState('');
  const [reason, setReason] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const catalogQuery = useQuery({
    queryKey: ['employee-portal', 'catalog'],
    queryFn: getEmployeeCatalog,
  });

  const mutation = useMutation({
    mutationFn: submitEmployeeAccessRequest,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['employee-portal'] });
      pushToast({
        variant: 'success',
        title: 'Access request submitted',
        description: 'Your request is pending manager/HR approval.',
      });
      navigate('/employee/requests');
    },
    onError: (err) => {
      setFormError(err instanceof Error ? err.message : 'Unable to submit request.');
    },
  });

  const selectedSystem = SYSTEM_OPTIONS.find((s) => s.value === targetSystem) ?? SYSTEM_OPTIONS[0]!;

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);
    if (!entitlementKey.trim() || !reason.trim()) {
      setFormError('Please provide both an entitlement name and a business justification.');
      return;
    }
    mutation.mutate({
      targetSystem,
      entitlementKey: entitlementKey.trim(),
      reason: reason.trim(),
    });
  };

  return (
    <div className="max-w-3xl space-y-6">
      <header>
        <h1 className="text-2xl font-bold text-primary-text">Request Access</h1>
        <p className="mt-1 text-sm text-secondary-text">
          Select an available TechNova resource or specify an entitlement. All requests require manager or HR approval before provisioning.
        </p>
      </header>

      {(catalogQuery.data?.length ?? 0) > 0 && (
        <section className="rounded-xl border border-border-light bg-surface p-5">
          <h2 className="text-sm font-semibold text-primary-text">Available Resource Catalog</h2>
          <div className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-2">
            {(catalogQuery.data ?? []).map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => {
                  setTargetSystem(item.targetSystem);
                  setEntitlementKey(item.entitlementKey);
                }}
                className="flex flex-col items-start rounded-lg border border-border-light bg-canvas/60 p-3 text-left transition-colors hover:border-accent-teal"
              >
                <span className="text-sm font-semibold text-primary-text">{item.displayName}</span>
                <span className="mt-0.5 text-xs text-secondary-text">
                  Policy: {item.policyName} •{' '}
                  {item.requiresApproval ? 'Approval required' : 'Auto-provisioned'}
                </span>
              </button>
            ))}
          </div>
        </section>
      )}

      <form
        onSubmit={handleSubmit}
        className="space-y-5 rounded-xl border border-border-light bg-surface p-6"
      >
        {formError && (
          <div
            role="alert"
            className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
          >
            {formError}
          </div>
        )}

        <div>
          <label
            htmlFor="emp-target-system"
            className="block text-sm font-semibold text-primary-text"
          >
            Target System
          </label>
          <select
            id="emp-target-system"
            value={targetSystem}
            onChange={(e) => setTargetSystem(e.target.value as EmployeePolicyApp)}
            className="mt-1.5 h-11 w-full rounded-lg border border-border-medium bg-surface px-3 text-sm text-primary-text focus:border-accent-teal focus:outline-none focus:ring-2 focus:ring-teal-soft"
          >
            {SYSTEM_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label
            htmlFor="emp-entitlement-key"
            className="block text-sm font-semibold text-primary-text"
          >
            Entitlement / Team / Role
          </label>
          <input
            id="emp-entitlement-key"
            type="text"
            value={entitlementKey}
            onChange={(e) => setEntitlementKey(e.target.value)}
            placeholder={selectedSystem.hint}
            maxLength={120}
            required
            className="mt-1.5 h-11 w-full rounded-lg border border-border-medium bg-surface px-3 text-sm text-primary-text focus:border-accent-teal focus:outline-none focus:ring-2 focus:ring-teal-soft"
          />
        </div>

        <div>
          <label htmlFor="emp-reason" className="block text-sm font-semibold text-primary-text">
            Business Justification
          </label>
          <textarea
            id="emp-reason"
            rows={4}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="Explain why you need this access and how long it is needed."
            maxLength={500}
            required
            className="mt-1.5 w-full rounded-lg border border-border-medium bg-surface p-3 text-sm text-primary-text focus:border-accent-teal focus:outline-none focus:ring-2 focus:ring-teal-soft"
          />
        </div>

        <div className="flex items-center justify-end gap-3">
          <Button
            type="button"
            variant="secondary"
            size="md"
            onClick={() => navigate('/employee/requests')}
          >
            Cancel
          </Button>
          <Button type="submit" variant="primary" size="md" isLoading={mutation.isPending}>
            Submit for Approval
          </Button>
        </div>
      </form>
    </div>
  );
}
