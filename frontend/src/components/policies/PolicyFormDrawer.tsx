import { useEffect, useState } from 'react';
import { Plus, Trash2, AlertCircle } from 'lucide-react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '@/api/client';
import {
  createPolicy,
  updatePolicy,
  type PolicyActionDto,
  type PolicyActionType,
  type PolicyApp,
  type PolicyConditionDto,
  type PolicyDto,
  type PolicyField,
  type PolicyOperator,
  type PolicyRequestPayload,
  type PolicyTrigger,
} from '@/api/policies';
import { Button, Drawer, useToastStore } from '@/components/ui';

interface EditableCondition {
  group: 'all' | 'any';
  field: PolicyField;
  op: PolicyOperator;
  valueText: string;
}

interface EditableAction {
  app: PolicyApp;
  type: PolicyActionType;
  paramKey: string;
  paramValue: string;
}

export interface PolicyFormDrawerProps {
  open: boolean;
  policy: PolicyDto | null;
  onClose: () => void;
}

const DEFAULT_PARAM_KEY: Record<PolicyActionType, string> = {
  ADD_TO_TEAM: 'teamSlug',
  REMOVE_FROM_TEAM: 'teamSlug',
  ASSIGN_ROLE: 'roleId',
  REMOVE_ROLE: 'roleId',
  KICK: '',
  SEND_EMAIL: 'template',
  NOTIFY: 'channel',
};

/**
 * 520px Drawer for creating and editing access policies matching the backend PolicyRequest contract.
 */
export function PolicyFormDrawer({ open, policy, onClose }: PolicyFormDrawerProps) {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const [name, setName] = useState('');
  const [trigger, setTrigger] = useState<PolicyTrigger>('JOINER');
  const [priority, setPriority] = useState('1');
  const [requiresApproval, setRequiresApproval] = useState(true);
  const [approver, setApprover] = useState('MANAGER');
  const [defaultExpiryDays, setDefaultExpiryDays] = useState('');
  const [enabled, setEnabled] = useState(true);
  const [conditions, setConditions] = useState<EditableCondition[]>([]);
  const [actions, setActions] = useState<EditableAction[]>([
    { app: 'GITHUB', type: 'ADD_TO_TEAM', paramKey: 'teamSlug', paramValue: '' },
  ]);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setErrorMsg(null);
    if (policy) {
      setName(policy.name);
      setTrigger(policy.trigger);
      setPriority(String(policy.priority));
      setRequiresApproval(policy.requiresApproval);
      setApprover(policy.approver ?? 'MANAGER');
      setDefaultExpiryDays(policy.defaultExpiryDays ? String(policy.defaultExpiryDays) : '');
      setEnabled(policy.enabled);

      const allConds: EditableCondition[] = (policy.conditions?.all ?? []).map((c) => ({
        group: 'all',
        field: c.field,
        op: c.op,
        valueText: Array.isArray(c.value) ? c.value.join(', ') : c.value,
      }));
      const anyConds: EditableCondition[] = (policy.conditions?.any ?? []).map((c) => ({
        group: 'any',
        field: c.field,
        op: c.op,
        valueText: Array.isArray(c.value) ? c.value.join(', ') : c.value,
      }));
      setConditions([...allConds, ...anyConds]);

      const mappedActions: EditableAction[] =
        policy.actions.length > 0
          ? policy.actions.map((a) => {
              const firstEntry = a.params ? Object.entries(a.params)[0] : undefined;
              return {
                app: a.app,
                type: a.type,
                paramKey: firstEntry?.[0] ?? DEFAULT_PARAM_KEY[a.type] ?? '',
                paramValue: firstEntry?.[1] ?? '',
              };
            })
          : [{ app: 'GITHUB', type: 'ADD_TO_TEAM', paramKey: 'teamSlug', paramValue: '' }];
      setActions(mappedActions);
    } else {
      setName('');
      setTrigger('JOINER');
      setPriority('1');
      setRequiresApproval(true);
      setApprover('MANAGER');
      setDefaultExpiryDays('');
      setEnabled(true);
      setConditions([]);
      setActions([{ app: 'GITHUB', type: 'ADD_TO_TEAM', paramKey: 'teamSlug', paramValue: '' }]);
    }
  }, [open, policy]);

  const saveMutation = useMutation({
    mutationFn: (payload: PolicyRequestPayload) =>
      policy ? updatePolicy(policy.id, payload) : createPolicy(payload),
    onSuccess: async (saved) => {
      pushToast({
        variant: 'success',
        title: policy ? 'Policy updated' : 'Policy created',
        description: `${saved.name} (v${saved.version}) saved.`,
      });
      await queryClient.invalidateQueries({ queryKey: ['policies'] });
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.message : 'Unable to save policy.');
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);

    if (!name.trim()) {
      setErrorMsg('Policy name is required.');
      return;
    }
    const parsedPriority = Number(priority);
    if (!Number.isInteger(parsedPriority) || parsedPriority < 0) {
      setErrorMsg('Priority must be a non-negative integer.');
      return;
    }
    const parsedExpiry = defaultExpiryDays.trim() ? Number(defaultExpiryDays) : null;
    if (parsedExpiry !== null && (!Number.isInteger(parsedExpiry) || parsedExpiry < 1)) {
      setErrorMsg('Default expiry days must be at least 1.');
      return;
    }
    if (actions.length === 0) {
      setErrorMsg('At least one action is required.');
      return;
    }

    const allList: PolicyConditionDto[] = [];
    const anyList: PolicyConditionDto[] = [];
    for (const cond of conditions) {
      const trimmed = cond.valueText.trim();
      if (!trimmed) {
        setErrorMsg(`Condition value for ${cond.field} cannot be empty.`);
        return;
      }
      const value =
        cond.op === 'IN'
          ? trimmed
              .split(',')
              .map((v) => v.trim())
              .filter(Boolean)
          : trimmed;
      if (cond.op === 'IN' && Array.isArray(value) && value.length === 0) {
        setErrorMsg(`Operator IN requires at least one comma-separated value.`);
        return;
      }
      const dto: PolicyConditionDto = { field: cond.field, op: cond.op, value };
      if (cond.group === 'all') allList.push(dto);
      else anyList.push(dto);
    }

    const actionDtos: PolicyActionDto[] = actions.map((a) => ({
      app: a.app,
      type: a.type,
      params:
        a.paramKey.trim() && a.paramValue.trim()
          ? { [a.paramKey.trim()]: a.paramValue.trim() }
          : {},
    }));

    const payload: PolicyRequestPayload = {
      name: name.trim(),
      trigger,
      conditions: { all: allList, any: anyList },
      actions: actionDtos,
      requiresApproval,
      approver: approver.trim() || 'MANAGER',
      defaultExpiryDays: parsedExpiry,
      priority: parsedPriority,
      enabled,
      version: policy ? policy.version : null,
    };

    saveMutation.mutate(payload);
  };

  return (
    <Drawer
      open={open}
      onClose={onClose}
      title={policy ? `Edit policy` : 'New access policy'}
      subtitle={
        policy
          ? `Editing "${policy.name}" (version ${policy.version})`
          : 'Define trigger, conditions, and actions for lifecycle evaluation.'
      }
      footer={
        <div className="flex w-full justify-end gap-2">
          <Button variant="secondary" size="sm" onClick={onClose} disabled={saveMutation.isPending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="policy-form"
            variant="primary"
            size="sm"
            isLoading={saveMutation.isPending}
          >
            {policy ? 'Save policy' : 'Create policy'}
          </Button>
        </div>
      }
    >
      <form id="policy-form" onSubmit={handleSubmit} className="space-y-5">
        {errorMsg && (
          <div
            role="alert"
            className="border-status-failed-dot/30 flex items-start gap-2 rounded-sm border bg-status-failed-bg px-3 py-2.5 text-[0.8125rem] text-status-failed-text"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{errorMsg}</span>
          </div>
        )}

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div className="space-y-1 sm:col-span-2">
            <label
              htmlFor="pol-name"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Policy name
            </label>
            <input
              id="pol-name"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. Engineering Joiner Baseline"
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="pol-trigger"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Trigger
            </label>
            <select
              id="pol-trigger"
              value={trigger}
              onChange={(e) => setTrigger(e.target.value as PolicyTrigger)}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            >
              <option value="JOINER">JOINER</option>
              <option value="MOVER">MOVER</option>
              <option value="LEAVER">LEAVER</option>
            </select>
          </div>

          <div className="space-y-1">
            <label
              htmlFor="pol-priority"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Priority
            </label>
            <input
              id="pol-priority"
              type="number"
              min={0}
              value={priority}
              onChange={(e) => setPriority(e.target.value)}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="pol-expiry"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Default expiry (days)
            </label>
            <input
              id="pol-expiry"
              type="number"
              min={1}
              value={defaultExpiryDays}
              onChange={(e) => setDefaultExpiryDays(e.target.value)}
              placeholder="Optional"
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 font-mono text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="pol-approver"
              className="block text-[0.8125rem] font-medium text-primary-text"
            >
              Approver
            </label>
            <input
              id="pol-approver"
              type="text"
              value={approver}
              onChange={(e) => setApprover(e.target.value)}
              className="h-[2.75rem] w-full rounded-sm border border-border-medium bg-surface px-3 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            />
          </div>

          <div className="flex items-center gap-6 sm:col-span-2">
            <label className="flex cursor-pointer items-center gap-2 text-[0.8125rem] text-primary-text">
              <input
                type="checkbox"
                checked={requiresApproval}
                onChange={(e) => setRequiresApproval(e.target.checked)}
                className="h-3.5 w-3.5 rounded border-border-medium accent-status-syncing-text"
              />
              <span>Requires approval</span>
            </label>

            <label className="flex cursor-pointer items-center gap-2 text-[0.8125rem] text-primary-text">
              <input
                type="checkbox"
                checked={enabled}
                onChange={(e) => setEnabled(e.target.checked)}
                className="h-3.5 w-3.5 rounded border-border-medium accent-status-syncing-text"
              />
              <span>Enabled</span>
            </label>
          </div>
        </div>

        {/* Conditions */}
        <div className="space-y-2.5 border-t border-border-light pt-4">
          <div className="flex items-center justify-between">
            <h3 className="text-[0.8125rem] font-semibold text-primary-text">Conditions</h3>
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={() =>
                setConditions((prev) => [
                  ...prev,
                  { group: 'all', field: 'department', op: 'EQ', valueText: '' },
                ])
              }
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Add condition
            </Button>
          </div>

          {conditions.length === 0 && (
            <p className="text-[0.8125rem] text-secondary-text">
              Empty conditions match all subjects for this trigger.
            </p>
          )}

          {conditions.map((cond, idx) => (
            <div
              key={idx}
              className="grid grid-cols-12 items-center gap-1.5 rounded-sm border border-border-light bg-canvas p-2"
            >
              <select
                aria-label={`Condition ${idx + 1} group`}
                value={cond.group}
                onChange={(e) =>
                  setConditions((prev) =>
                    prev.map((c, i) =>
                      i === idx ? { ...c, group: e.target.value as 'all' | 'any' } : c,
                    ),
                  )
                }
                className="col-span-2 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-1.5 text-[0.8125rem]"
              >
                <option value="all">ALL</option>
                <option value="any">ANY</option>
              </select>

              <select
                aria-label={`Condition ${idx + 1} field`}
                value={cond.field}
                onChange={(e) =>
                  setConditions((prev) =>
                    prev.map((c, i) =>
                      i === idx ? { ...c, field: e.target.value as PolicyField } : c,
                    ),
                  )
                }
                className="col-span-3 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-1.5 text-[0.8125rem]"
              >
                <option value="department">department</option>
                <option value="role">role</option>
                <option value="employmentType">employmentType</option>
                <option value="location">location</option>
              </select>

              <select
                aria-label={`Condition ${idx + 1} operator`}
                value={cond.op}
                onChange={(e) =>
                  setConditions((prev) =>
                    prev.map((c, i) =>
                      i === idx ? { ...c, op: e.target.value as PolicyOperator } : c,
                    ),
                  )
                }
                className="col-span-2 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-1.5 text-[0.8125rem]"
              >
                <option value="EQ">EQ</option>
                <option value="NEQ">NEQ</option>
                <option value="IN">IN</option>
                <option value="CONTAINS">CONTAINS</option>
              </select>

              <input
                aria-label={`Condition ${idx + 1} value`}
                type="text"
                value={cond.valueText}
                onChange={(e) =>
                  setConditions((prev) =>
                    prev.map((c, i) => (i === idx ? { ...c, valueText: e.target.value } : c)),
                  )
                }
                placeholder={cond.op === 'IN' ? 'A, B' : 'Value'}
                className="col-span-4 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2 text-[0.8125rem]"
              />

              <button
                type="button"
                aria-label={`Remove condition ${idx + 1}`}
                onClick={() => setConditions((prev) => prev.filter((_, i) => i !== idx))}
                className="col-span-1 inline-flex h-[2.5rem] items-center justify-center rounded-sm text-secondary-text hover:text-status-failed-text"
              >
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>
          ))}
        </div>

        {/* Actions */}
        <div className="space-y-2.5 border-t border-border-light pt-4">
          <div className="flex items-center justify-between">
            <h3 className="text-[0.8125rem] font-semibold text-primary-text">Actions</h3>
            <Button
              type="button"
              variant="secondary"
              size="sm"
              onClick={() =>
                setActions((prev) => [
                  ...prev,
                  { app: 'SLACK', type: 'NOTIFY', paramKey: 'channel', paramValue: '' },
                ])
              }
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Add action
            </Button>
          </div>

          {actions.map((act, idx) => (
            <div
              key={idx}
              className="grid grid-cols-12 items-center gap-1.5 rounded-sm border border-border-light bg-canvas p-2"
            >
              <select
                aria-label={`Action ${idx + 1} app`}
                value={act.app}
                onChange={(e) =>
                  setActions((prev) =>
                    prev.map((a, i) =>
                      i === idx ? { ...a, app: e.target.value as PolicyApp } : a,
                    ),
                  )
                }
                className="col-span-3 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-1.5 text-[0.8125rem]"
              >
                <option value="GITHUB">GITHUB</option>
                <option value="DISCORD">DISCORD</option>
                <option value="EMAIL">EMAIL</option>
                <option value="SLACK">SLACK</option>
              </select>

              <select
                aria-label={`Action ${idx + 1} type`}
                value={act.type}
                onChange={(e) => {
                  const nextType = e.target.value as PolicyActionType;
                  setActions((prev) =>
                    prev.map((a, i) =>
                      i === idx
                        ? { ...a, type: nextType, paramKey: DEFAULT_PARAM_KEY[nextType] ?? '' }
                        : a,
                    ),
                  );
                }}
                className="col-span-4 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-1.5 text-[0.8125rem]"
              >
                <option value="ADD_TO_TEAM">ADD_TO_TEAM</option>
                <option value="REMOVE_FROM_TEAM">REMOVE_FROM_TEAM</option>
                <option value="ASSIGN_ROLE">ASSIGN_ROLE</option>
                <option value="REMOVE_ROLE">REMOVE_ROLE</option>
                <option value="KICK">KICK</option>
                <option value="SEND_EMAIL">SEND_EMAIL</option>
                <option value="NOTIFY">NOTIFY</option>
              </select>

              <input
                aria-label={`Action ${idx + 1} parameter`}
                type="text"
                value={act.paramValue}
                onChange={(e) =>
                  setActions((prev) =>
                    prev.map((a, i) => (i === idx ? { ...a, paramValue: e.target.value } : a)),
                  )
                }
                placeholder={act.paramKey || 'optional'}
                className="col-span-4 h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2 font-mono text-[0.8125rem]"
              />

              <button
                type="button"
                aria-label={`Remove action ${idx + 1}`}
                disabled={actions.length <= 1}
                onClick={() => setActions((prev) => prev.filter((_, i) => i !== idx))}
                className="col-span-1 inline-flex h-[2.5rem] items-center justify-center rounded-sm text-secondary-text hover:text-status-failed-text disabled:opacity-40"
              >
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>
          ))}
        </div>
      </form>
    </Drawer>
  );
}
