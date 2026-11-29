import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Pencil, Play, Plus, Power, RefreshCw } from 'lucide-react';
import { ApiError } from '@/api/client';
import { listPolicies, togglePolicy, type PolicyDto } from '@/api/policies';
import { PolicyFormDrawer } from '@/components/policies/PolicyFormDrawer';
import { Button, DataTable, EmptyState, Pill, useToastStore, type DataTableColumn } from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

/**
 * Policy Management page (GET/POST/PUT/toggle) + Dry-run Simulation tab.
 */
export function PoliciesPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);

  const activeTab = searchParams.get('tab') === 'simulate' ? 'simulate' : 'list';
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingPolicy, setEditingPolicy] = useState<PolicyDto | null>(null);

  const policiesQuery = useQuery({
    queryKey: ['policies'],
    queryFn: listPolicies,
  });

  const toggleMutation = useMutation({
    mutationFn: (id: number) => togglePolicy(id),
    onSuccess: async (updated) => {
      pushToast({
        variant: 'success',
        title: updated.enabled ? 'Policy enabled' : 'Policy disabled',
        description: `${updated.name} is now ${updated.enabled ? 'enabled' : 'disabled'}.`,
      });
      await queryClient.invalidateQueries({ queryKey: ['policies'] });
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Toggle failed',
        description: err instanceof ApiError ? err.message : 'Unable to toggle policy.',
      });
    },
  });

  const policies = policiesQuery.data ?? [];

  const columns: DataTableColumn<PolicyDto>[] = [
    {
      key: 'name',
      header: 'Policy',
      render: (p) => (
        <div>
          <p className="font-medium text-primary-text">{p.name}</p>
          <p className="font-mono text-[11px] text-secondary-text">
            v{p.version} · {p.actions.length} {p.actions.length === 1 ? 'action' : 'actions'}
          </p>
        </div>
      ),
    },
    {
      key: 'trigger',
      header: 'Trigger',
      render: (p) => (
        <span className="rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[11px] text-primary-text">
          {p.trigger}
        </span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      render: (p) => (
        <Pill
          status={p.enabled ? 'provisioned' : 'revoked'}
          label={p.enabled ? 'Enabled' : 'Disabled'}
        />
      ),
    },
    {
      key: 'priority',
      header: 'Priority',
      mono: true,
      render: (p) => <span className="tabular-nums">{p.priority}</span>,
    },
    {
      key: 'approval',
      header: 'Approval',
      render: (p) => (
        <span className="text-secondary-text">
          {p.requiresApproval ? `Required (${p.approver ?? 'MANAGER'})` : 'Automatic'}
        </span>
      ),
    },
    ...(isHrAdmin
      ? [
          {
            key: 'controls',
            header: 'Actions',
            align: 'right' as const,
            render: (p: PolicyDto) => (
              <div className="flex justify-end gap-1.5">
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label={`Edit ${p.name}`}
                  onClick={(e) => {
                    e.stopPropagation();
                    setEditingPolicy(p);
                    setDrawerOpen(true);
                  }}
                >
                  <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                  Edit
                </Button>
                <Button
                  variant="secondary"
                  size="sm"
                  aria-label={`${p.enabled ? 'Disable' : 'Enable'} ${p.name}`}
                  disabled={toggleMutation.isPending}
                  onClick={(e) => {
                    e.stopPropagation();
                    toggleMutation.mutate(p.id);
                  }}
                >
                  <Power className="h-3.5 w-3.5" aria-hidden="true" />
                  {p.enabled ? 'Disable' : 'Enable'}
                </Button>
              </div>
            ),
          },
        ]
      : []),
  ];

  const setTab = (tab: 'list' | 'simulate') => {
    const next = new URLSearchParams(searchParams);
    if (tab === 'simulate') next.set('tab', 'simulate');
    else next.delete('tab');
    setSearchParams(next);
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[20px] font-semibold tracking-[-0.02em] text-primary-text">
            Policies
          </h1>
          <p className="mt-0.5 text-[12px] text-secondary-text">
            Deterministic access rules evaluated for Joiner, Mover, and Leaver events.
          </p>
        </div>

        {isHrAdmin && (
          <Button
            variant="primary"
            size="sm"
            onClick={() => {
              setEditingPolicy(null);
              setDrawerOpen(true);
            }}
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            New policy
          </Button>
        )}
      </div>

      {/* Tabs */}
      <div role="tablist" aria-label="Policy views" className="flex gap-4 border-b border-border-light">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'list'}
          onClick={() => setTab('list')}
          className={cn(
            'border-b-2 pb-2.5 text-[13px] font-medium transition-colors',
            activeTab === 'list'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          Access policies
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'simulate'}
          onClick={() => setTab('simulate')}
          className={cn(
            'inline-flex items-center gap-1.5 border-b-2 pb-2.5 text-[13px] font-medium transition-colors',
            activeTab === 'simulate'
              ? 'border-status-syncing-text text-primary-text'
              : 'border-transparent text-secondary-text hover:text-primary-text',
          )}
        >
          <Play className="h-3.5 w-3.5" aria-hidden="true" />
          Dry-run simulation
        </button>
      </div>

      {activeTab === 'list' ? (
        <>
          {policiesQuery.isError && (
            <div
              role="alert"
              className="flex flex-wrap items-center justify-between gap-3 rounded-sm border border-status-failed-dot/30 bg-status-failed-bg px-4 py-3 text-[12px] text-status-failed-text"
            >
              <div className="flex items-center gap-2">
                <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>
                  {(policiesQuery.error as Error | null)?.message || 'Failed to load policies.'}
                </span>
              </div>
              <Button variant="secondary" size="sm" onClick={() => void policiesQuery.refetch()}>
                <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                Retry
              </Button>
            </div>
          )}

          <DataTable<PolicyDto>
            data={policies}
            columns={columns}
            rowKey={(p) => p.id}
            isLoading={policiesQuery.isLoading}
            emptyTitle="No access policies configured"
            emptyDescription="Create a policy to define automated Joiner, Mover, or Leaver rules."
            emptyAction={
              isHrAdmin ? (
                <Button
                  variant="primary"
                  size="sm"
                  onClick={() => {
                    setEditingPolicy(null);
                    setDrawerOpen(true);
                  }}
                >
                  <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                  New policy
                </Button>
              ) : undefined
            }
          />
        </>
      ) : (
        <EmptyState
          title="Dry-run simulation"
          description="Policy simulation panel will be wired in Module 8."
        />
      )}

      <PolicyFormDrawer
        open={drawerOpen}
        policy={editingPolicy}
        onClose={() => setDrawerOpen(false)}
      />
    </div>
  );
}
