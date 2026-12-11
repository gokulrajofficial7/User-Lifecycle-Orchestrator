import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  Pencil,
  Plus,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  ShieldOff,
  Trash2,
} from 'lucide-react';
import { ApiError } from '@/api/client';
import { triggerEmployeeLifecycle, listApprovals } from '@/api/approvals';
import { listAuditLogs } from '@/api/audit';
import {
  deleteEmployee,
  getEmployee,
  listEmployees,
  reactivateEmployee,
  suspendEmployee,
  type EmployeeDto,
} from '@/api/employees';
import { listAccessGrants, revokeAccessGrant, type AccessGrantDto } from '@/api/grants';
import type { PolicyTrigger } from '@/api/policies';
import { listProvisioningTasks } from '@/api/provisioning';
import { listManagers } from '@/api/users';
import { EmployeeFormDrawer } from '@/components/people/EmployeeFormDrawer';
import { useAuthStore } from '@/stores/authStore';
import {
  Button,
  ConfirmDialog,
  DataTable,
  Drawer,
  Pill,
  SearchInput,
  useToastStore,
  type DataTableColumn,
} from '@/components/ui';
import { formatEmploymentType, getInitials, mapEmployeeStatus } from '@/lib/employeeStatus';

/**
 * People Directory matching 04-people-with-drawer.png with real backend search, filters, pagination, and 520px drawer.
 */
export function PeoplePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const queryClient = useQueryClient();
  const pushToast = useToastStore((s) => s.push);
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';

  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [department, setDepartment] = useState('');
  const [employmentType, setEmploymentType] = useState('');
  const [statusFilter, setStatusFilter] = useState(() => searchParams.get('status') ?? '');
  const [locationFilter, setLocationFilter] = useState('');
  const [managerFilter, setManagerFilter] = useState('');
  const [selectedEmployee, setSelectedEmployee] = useState<EmployeeDto | null>(null);
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [revokeGrantTarget, setRevokeGrantTarget] = useState<AccessGrantDto | null>(null);
  const [securityDialogMode, setSecurityDialogMode] = useState<'suspend' | 'reactivate' | null>(
    null,
  );
  const [securityReason, setSecurityReason] = useState('');
  const [securityError, setSecurityError] = useState<string | null>(null);

  const securityMutation = useMutation({
    mutationFn: ({
      id,
      mode,
      reason,
    }: {
      id: number;
      mode: 'suspend' | 'reactivate';
      reason: string;
    }) => (mode === 'suspend' ? suspendEmployee(id, reason) : reactivateEmployee(id, reason)),
    onSuccess: async (updated, vars) => {
      pushToast({
        variant: 'success',
        title: vars.mode === 'suspend' ? 'Account suspended' : 'Account reactivated',
        description:
          vars.mode === 'suspend'
            ? `${updated.name}'s sessions were invalidated and access revocations queued.`
            : `${updated.name} can sign in again with fresh credentials.`,
      });
      setSelectedEmployee(updated);
      setSecurityDialogMode(null);
      setSecurityReason('');
      setSecurityError(null);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['employees'] }),
        queryClient.invalidateQueries({ queryKey: ['employee-drawer'] }),
        queryClient.invalidateQueries({ queryKey: ['grants'] }),
        queryClient.invalidateQueries({ queryKey: ['approvals'] }),
        queryClient.invalidateQueries({ queryKey: ['provisioning'] }),
      ]);
    },
    onError: (err) => {
      const msg =
        err instanceof ApiError ? err.message : 'Unable to update account security status.';
      setSecurityError(msg);
      pushToast({
        variant: 'error',
        title: 'Security update failed',
        description: msg,
      });
    },
  });

  const revokeGrantMutation = useMutation({
    mutationFn: (grantId: number) =>
      revokeAccessGrant(grantId, 'Revoked from employee details drawer'),
    onSuccess: async (updated) => {
      pushToast({
        variant: 'success',
        title: 'Revocation initiated',
        description: `${updated.targetSystem} (${updated.entitlementKey}) -> ${updated.revocationStatus ?? 'QUEUED'}`,
      });
      setRevokeGrantTarget(null);
      await queryClient.invalidateQueries({ queryKey: ['employee-drawer', 'grants'] });
      await queryClient.invalidateQueries({ queryKey: ['grants'] });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Access removal failed',
        description: err instanceof ApiError ? err.message : 'Unable to remove access.',
      });
      setRevokeGrantTarget(null);
    },
  });

  const managersQuery = useQuery({
    queryKey: ['users', 'managers'],
    queryFn: listManagers,
    enabled: isHrAdmin,
  });

  const employeesQuery = useQuery({
    queryKey: [
      'employees',
      { page, search, department, employmentType, statusFilter, locationFilter, managerFilter },
    ],
    queryFn: () =>
      listEmployees({
        page,
        size: 20,
        search,
        department,
        employmentType,
        status: statusFilter,
        location: locationFilter,
        managerId: managerFilter ? Number(managerFilter) : undefined,
      }),
  });

  const drawerEmployeeId = selectedEmployee?.id;
  const grantsQuery = useQuery({
    queryKey: ['employee-drawer', 'grants', drawerEmployeeId],
    queryFn: () => listAccessGrants({ employeeId: drawerEmployeeId }),
    enabled: Boolean(drawerEmployeeId),
  });
  const tasksQuery = useQuery({
    queryKey: ['employee-drawer', 'tasks', drawerEmployeeId],
    queryFn: () => listProvisioningTasks({ employeeId: drawerEmployeeId }),
    enabled: Boolean(drawerEmployeeId),
  });
  const approvalsQuery = useQuery({
    queryKey: ['employee-drawer', 'approvals', drawerEmployeeId],
    queryFn: () => listApprovals(),
    enabled: Boolean(drawerEmployeeId),
  });
  const activityQuery = useQuery({
    queryKey: ['employee-drawer', 'audit', selectedEmployee?.email],
    queryFn: () => listAuditLogs({ search: selectedEmployee?.email, size: 8 }),
    enabled: Boolean(drawerEmployeeId && isHrAdmin && selectedEmployee?.email),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteEmployee(id),
    onSuccess: async () => {
      pushToast({
        variant: 'success',
        title: 'Employee deleted',
        description: 'Draft employee record removed and audited.',
      });
      setConfirmDeleteOpen(false);
      setSelectedEmployee(null);
      await queryClient.invalidateQueries({ queryKey: ['employees'] });
      await queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => {
      const msg = err instanceof ApiError ? err.message : 'Unable to delete employee.';
      pushToast({ variant: 'error', title: 'Delete rejected', description: msg });
      setConfirmDeleteOpen(false);
    },
  });

  const triggerMutation = useMutation({
    mutationFn: ({ id, trigger }: { id: number; trigger: PolicyTrigger }) =>
      triggerEmployeeLifecycle(id, trigger),
    onSuccess: async (res) => {
      pushToast({
        variant: 'success',
        title: res.requiresApproval ? 'Approval requested' : 'Provisioning queued',
        description: `Plan v${res.planVersion} · Status: ${res.status}`,
      });
      setSelectedEmployee(null);
      await queryClient.invalidateQueries({ queryKey: ['employees'] });
      await queryClient.invalidateQueries({ queryKey: ['approvals'] });
      await queryClient.invalidateQueries({ queryKey: ['provisioning'] });
    },
    onError: (err) => {
      pushToast({
        variant: 'error',
        title: 'Lifecycle trigger failed',
        description: err instanceof ApiError ? err.message : 'Unable to trigger lifecycle.',
      });
    },
  });

  const employees = useMemo(
    () => employeesQuery.data?.content ?? [],
    [employeesQuery.data?.content],
  );
  const totalElements = employeesQuery.data?.totalElements;
  const totalPages = employeesQuery.data?.totalPages ?? 0;

  const employeeIdParam = searchParams.get('employeeId');
  useEffect(() => {
    if (!employeeIdParam) return;
    const numericId = Number(employeeIdParam);
    if (!Number.isFinite(numericId) || numericId <= 0) return;

    const existing = employees.find((emp) => emp.id === numericId);
    if (existing) {
      setSelectedEmployee(existing);
      return;
    }

    let cancelled = false;
    getEmployee(numericId)
      .then((emp) => {
        if (!cancelled) setSelectedEmployee(emp);
      })
      .catch(() => {
        // Ignore invalid or unauthorized deep-link IDs.
      });
    return () => {
      cancelled = true;
    };
  }, [employeeIdParam, employees]);

  const columns: DataTableColumn<EmployeeDto>[] = [
    {
      key: 'person',
      header: 'Person',
      render: (emp) => (
        <div className="flex items-center gap-2.5">
          <span className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-canvas font-mono text-[0.8125rem] font-medium text-secondary-text">
            {getInitials(emp.name)}
          </span>
          <div className="min-w-0">
            <p className="truncate font-medium text-primary-text">{emp.name}</p>
            <p className="truncate text-[0.8125rem] text-secondary-text">{emp.email}</p>
          </div>
        </div>
      ),
    },
    {
      key: 'role',
      header: 'Role',
      render: (emp) => (
        <div className="min-w-0">
          <p className="truncate text-primary-text">{emp.jobRole}</p>
          <p className="truncate text-[0.8125rem] text-secondary-text">{emp.department}</p>
        </div>
      ),
    },
    {
      key: 'type',
      header: 'Type',
      render: (emp) => (
        <span className="text-secondary-text">{formatEmploymentType(emp.employmentType)}</span>
      ),
    },
    {
      key: 'state',
      header: 'State',
      render: (emp) => {
        const mapped = mapEmployeeStatus(emp.status);
        return <Pill status={mapped.pillStatus} label={mapped.label} />;
      },
    },
    {
      key: 'manager',
      header: 'Manager',
      render: (emp) => <span className="text-secondary-text">{emp.managerName ?? '—'}</span>,
    },
  ];

  const handleOpenNew = () => {
    const next = new URLSearchParams(searchParams);
    next.set('new', '1');
    setSearchParams(next);
  };

  const selectedStatus = selectedEmployee ? mapEmployeeStatus(selectedEmployee.status) : null;
  const canDeleteSelected = selectedEmployee?.status === 'DRAFT';

  const isCreateMode = searchParams.get('new') === '1';
  const editIdParam = searchParams.get('edit');
  const editingEmployee = editIdParam
    ? (employees.find((e) => String(e.id) === editIdParam) ?? selectedEmployee)
    : null;
  const formOpen = isCreateMode || Boolean(editingEmployee);

  const closeFormDrawer = () => {
    const next = new URLSearchParams(searchParams);
    next.delete('new');
    next.delete('edit');
    setSearchParams(next);
  };

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">People</h1>
          <p className="mt-0.5 text-[0.8125rem] tabular-nums text-secondary-text">
            {totalElements !== undefined
              ? `${totalElements} ${totalElements === 1 ? 'employee' : 'employees'} in this workspace`
              : 'Employee lifecycle directory'}
          </p>
        </div>

        <Button variant="primary" size="sm" onClick={handleOpenNew}>
          <Plus className="h-3.5 w-3.5" aria-hidden="true" />
          New employee
        </Button>
      </div>

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-2.5">
        <SearchInput
          value={search}
          onChange={(val) => {
            setSearch(val);
            setPage(0);
          }}
          placeholder="Search name or email"
          aria-label="Search employees"
          className="w-full sm:w-64"
        />

        <input
          type="text"
          value={department}
          onChange={(e) => {
            setDepartment(e.target.value);
            setPage(0);
          }}
          placeholder="Department"
          aria-label="Filter by department"
          className="h-[2.5rem] w-full rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text placeholder:text-secondary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink sm:w-40"
        />

        <select
          value={employmentType}
          onChange={(e) => {
            setEmploymentType(e.target.value);
            setPage(0);
          }}
          aria-label="Filter by employment type"
          className="h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
        >
          <option value="">Type: Any</option>
          <option value="FULL_TIME">Full-time</option>
          <option value="INTERN">Intern</option>
          <option value="CONTRACTOR">Contractor</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value);
            setPage(0);
          }}
          aria-label="Filter by status"
          className="h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
        >
          <option value="">State: Any</option>
          <option value="DRAFT">Draft</option>
          <option value="PENDING_APPROVAL">Pending Approval</option>
          <option value="PROVISIONING">Provisioning</option>
          <option value="PROVISIONED">Provisioned</option>
          <option value="CHANGE_REQUIRES_REVIEW">Needs Review</option>
          <option value="PARTIAL_FAILURE">Partial Failure</option>
          <option value="SCHEDULED_REVOCATION">Scheduled Revocation</option>
          <option value="AUTO_REVOKING">Auto-Revoking</option>
          <option value="REVOKED">Revoked</option>
        </select>

        <input
          type="text"
          value={locationFilter}
          onChange={(e) => {
            setLocationFilter(e.target.value);
            setPage(0);
          }}
          placeholder="Location"
          aria-label="Filter by location"
          className="h-[2.5rem] w-full rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text placeholder:text-secondary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink sm:w-36"
        />

        {isHrAdmin && (
          <select
            value={managerFilter}
            onChange={(e) => {
              setManagerFilter(e.target.value);
              setPage(0);
            }}
            aria-label="Filter by manager"
            className="h-[2.5rem] rounded-sm border border-border-medium bg-surface px-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          >
            <option value="">Manager: Any</option>
            {(managersQuery.data ?? []).map((mgr) => (
              <option key={mgr.id} value={String(mgr.id)}>
                {mgr.name}
              </option>
            ))}
          </select>
        )}

        {(search ||
          department ||
          employmentType ||
          statusFilter ||
          locationFilter ||
          managerFilter) && (
          <Button
            variant="ghost"
            size="sm"
            onClick={() => {
              setSearch('');
              setDepartment('');
              setEmploymentType('');
              setStatusFilter('');
              setLocationFilter('');
              setManagerFilter('');
              setPage(0);
            }}
          >
            Clear filters
          </Button>
        )}
      </div>

      {/* Error */}
      {employeesQuery.isError && (
        <div
          role="alert"
          className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-sm border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {(employeesQuery.error as Error | null)?.message || 'Failed to load employees.'}
            </span>
          </div>
          <Button variant="secondary" size="sm" onClick={() => void employeesQuery.refetch()}>
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Retry
          </Button>
        </div>
      )}

      {/* Table */}
      <DataTable<EmployeeDto>
        data={employees}
        columns={columns}
        rowKey={(emp) => emp.id}
        isLoading={employeesQuery.isLoading}
        onRowClick={(emp) => setSelectedEmployee(emp)}
        emptyTitle="No employees match the current filters"
        emptyDescription="Adjust your search or create a new employee record."
        emptyAction={
          <Button variant="primary" size="sm" onClick={handleOpenNew}>
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            New employee
          </Button>
        }
      />

      {/* Pagination */}
      {totalPages > 1 && (
        <div className="flex items-center justify-between border-t border-border-light pt-3 text-[0.8125rem] text-secondary-text">
          <span className="tabular-nums">
            Page {page + 1} of {totalPages}
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="secondary"
              size="sm"
              disabled={page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              Previous
            </Button>
            <Button
              variant="secondary"
              size="sm"
              disabled={page + 1 >= totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Next
            </Button>
          </div>
        </div>
      )}

      {/* Employee Details Drawer */}
      <Drawer
        open={Boolean(selectedEmployee)}
        onClose={() => {
          setSelectedEmployee(null);
          if (searchParams.has('employeeId')) {
            const next = new URLSearchParams(searchParams);
            next.delete('employeeId');
            setSearchParams(next, { replace: true });
          }
        }}
        title={selectedEmployee?.name ?? ''}
        subtitle={
          selectedEmployee
            ? `${selectedEmployee.jobRole}, ${formatEmploymentType(selectedEmployee.employmentType)}`
            : undefined
        }
        footer={
          selectedEmployee && (
            <div className="flex w-full items-center justify-between gap-3">
              <Button
                variant="danger"
                size="sm"
                disabled={!canDeleteSelected}
                title={
                  canDeleteSelected
                    ? 'Delete draft employee'
                    : 'Only DRAFT employees can be deleted'
                }
                onClick={() => setConfirmDeleteOpen(true)}
              >
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                Delete
              </Button>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => {
                  const next = new URLSearchParams(searchParams);
                  next.set('edit', String(selectedEmployee.id));
                  setSearchParams(next);
                }}
              >
                <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                Edit details
              </Button>
            </div>
          )
        }
      >
        {selectedEmployee && (
          <div className="space-y-5">
            {selectedStatus && (
              <div className="flex flex-wrap items-center gap-3">
                <Pill status={selectedStatus.pillStatus} label={selectedStatus.label} />
                {selectedEmployee.accountSecurityStatus === 'SUSPENDED' && (
                  <Pill status="failed" label="Account Suspended" />
                )}
                <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
                  {selectedEmployee.employeeCode
                    ? `${selectedEmployee.employeeCode} · ID #${selectedEmployee.id}`
                    : `ID #${selectedEmployee.id}`}
                </span>
              </div>
            )}

            <dl className="grid grid-cols-2 gap-x-4 gap-y-3 rounded-md border border-border-light bg-canvas p-4 text-[0.8125rem]">
              <div>
                <dt className="text-secondary-text">Email</dt>
                <dd className="mt-0.5 font-medium text-primary-text">{selectedEmployee.email}</dd>
              </div>
              <div>
                <dt className="text-secondary-text">Department</dt>
                <dd className="mt-0.5 font-medium text-primary-text">
                  {selectedEmployee.department}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Location</dt>
                <dd className="mt-0.5 font-medium text-primary-text">
                  {selectedEmployee.location}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Manager</dt>
                <dd className="mt-0.5 font-medium text-primary-text">
                  {selectedEmployee.managerName ?? 'Unassigned'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">GitHub</dt>
                <dd className="mt-0.5 font-mono text-primary-text">
                  {selectedEmployee.githubUsername ?? '—'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Discord</dt>
                <dd className="mt-0.5 font-mono text-primary-text">
                  {selectedEmployee.discordId ?? '—'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Start date</dt>
                <dd className="mt-0.5 font-mono tabular-nums text-primary-text">
                  {selectedEmployee.startDate ?? '—'}
                </dd>
              </div>
              <div>
                <dt className="text-secondary-text">Expiry date</dt>
                <dd className="mt-0.5 font-mono tabular-nums text-primary-text">
                  {selectedEmployee.expiryDate ?? '—'}
                </dd>
              </div>
            </dl>

            <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem] text-secondary-text">
              <p className="font-medium text-primary-text">Lifecycle Actions</p>
              <p className="mt-1">
                Evaluate active policies for this employee and initiate approval or provisioning.
              </p>
              <div className="mt-3 flex flex-wrap gap-2">
                {(selectedEmployee.status === 'DRAFT' ||
                  selectedEmployee.status === 'PARTIAL_FAILURE') && (
                  <Button
                    variant="primary"
                    size="sm"
                    isLoading={triggerMutation.isPending}
                    onClick={() =>
                      triggerMutation.mutate({ id: selectedEmployee.id, trigger: 'JOINER' })
                    }
                  >
                    Trigger Joiner
                  </Button>
                )}
                {(selectedEmployee.status === 'PROVISIONED' ||
                  selectedEmployee.status === 'CHANGE_REQUIRES_REVIEW') && (
                  <Button
                    variant="secondary"
                    size="sm"
                    isLoading={triggerMutation.isPending}
                    onClick={() =>
                      triggerMutation.mutate({ id: selectedEmployee.id, trigger: 'MOVER' })
                    }
                  >
                    Trigger Mover
                  </Button>
                )}
                {selectedEmployee.status !== 'REVOKED' && (
                  <Button
                    variant="danger"
                    size="sm"
                    isLoading={triggerMutation.isPending}
                    onClick={() =>
                      triggerMutation.mutate({ id: selectedEmployee.id, trigger: 'LEAVER' })
                    }
                  >
                    Trigger Leaver
                  </Button>
                )}
              </div>
            </div>

            {/* Account Security Status & Emergency Controls */}
            <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem]">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="font-semibold text-primary-text">Account Security</p>
                <Pill
                  status={
                    selectedEmployee.accountSecurityStatus === 'SUSPENDED'
                      ? 'failed'
                      : 'provisioned'
                  }
                  label={
                    selectedEmployee.accountSecurityStatus === 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE'
                  }
                />
              </div>

              {selectedEmployee.accountSecurityStatus === 'SUSPENDED' ? (
                <div className="border-status-failed-dot/30 mt-2.5 space-y-2 rounded border bg-status-failed-bg p-3 text-status-failed-text">
                  <p className="font-medium">
                    Emergency suspension is active. All sessions are invalidated and provisioning is
                    blocked.
                  </p>
                  <p>
                    <span className="font-medium">Suspended by:</span>{' '}
                    {selectedEmployee.suspendedByName ?? 'HR Admin'}
                    {selectedEmployee.suspendedAt
                      ? ` (${new Date(selectedEmployee.suspendedAt).toLocaleString()})`
                      : ''}
                  </p>
                  {selectedEmployee.suspensionReason && (
                    <p>
                      <span className="font-medium">Reason:</span>{' '}
                      {selectedEmployee.suspensionReason}
                    </p>
                  )}
                </div>
              ) : (
                <div className="mt-2 text-secondary-text">
                  <p>Account authentication is active and permitted for authorized workflows.</p>
                  {selectedEmployee.reactivatedAt && (
                    <p className="mt-1">
                      Last reactivated by {selectedEmployee.reactivatedByName ?? 'HR Admin'} on{' '}
                      {new Date(selectedEmployee.reactivatedAt).toLocaleString()}
                      {selectedEmployee.reactivationReason
                        ? ` — ${selectedEmployee.reactivationReason}`
                        : ''}
                    </p>
                  )}
                </div>
              )}

              {isHrAdmin && (
                <div className="mt-3 flex flex-wrap gap-2">
                  {selectedEmployee.accountSecurityStatus === 'SUSPENDED' ? (
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={securityMutation.isPending}
                      onClick={() => {
                        setSecurityReason('');
                        setSecurityError(null);
                        setSecurityDialogMode('reactivate');
                      }}
                    >
                      <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                      Reactivate Account
                    </Button>
                  ) : (
                    <Button
                      variant="danger"
                      size="sm"
                      disabled={
                        securityMutation.isPending ||
                        selectedEmployee.email.toLowerCase() === (user?.email ?? '').toLowerCase()
                      }
                      title={
                        selectedEmployee.email.toLowerCase() === (user?.email ?? '').toLowerCase()
                          ? 'Administrators cannot suspend their own account'
                          : 'Emergency-suspend account and revoke all sessions'
                      }
                      onClick={() => {
                        setSecurityReason('');
                        setSecurityError(null);
                        setSecurityDialogMode('suspend');
                      }}
                    >
                      <ShieldAlert className="h-3.5 w-3.5" aria-hidden="true" />
                      Suspend Account
                    </Button>
                  )}
                </div>
              )}
            </div>

            {/* Access Grants Section */}
            <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem]">
              <p className="font-semibold text-primary-text">Access Grants</p>
              {grantsQuery.isLoading ? (
                <p className="mt-1.5 text-secondary-text">Loading grants...</p>
              ) : (grantsQuery.data?.length ?? 0) === 0 ? (
                <p className="mt-1.5 text-secondary-text">No access grants recorded.</p>
              ) : (
                <ul className="mt-2 space-y-2">
                  {(grantsQuery.data ?? []).map((g) => {
                    const revStatus = g.revocationStatus ?? 'NONE';
                    const canRevoke =
                      g.status !== 'REVOKED' &&
                      revStatus !== 'REQUESTED' &&
                      revStatus !== 'QUEUED' &&
                      revStatus !== 'EXECUTING';
                    return (
                      <li
                        key={g.id}
                        className="flex items-center justify-between gap-2 rounded border border-border-light bg-canvas px-3 py-2"
                      >
                        <div className="min-w-0">
                          <p className="truncate font-medium text-primary-text">
                            {g.targetSystem} · {g.entitlementKey}
                          </p>
                          <p className="text-[0.75rem] text-secondary-text">
                            Granted {new Date(g.grantedAt).toLocaleDateString()}
                            {revStatus !== 'NONE' ? ` · Revocation: ${revStatus}` : ''}
                          </p>
                        </div>
                        <div className="flex shrink-0 items-center gap-2">
                          <span className="rounded-full border border-border-light bg-surface px-2 py-0.5 text-[0.75rem] font-medium text-primary-text">
                            {g.status}
                          </span>
                          {canRevoke && (
                            <Button
                              variant="secondary"
                              size="sm"
                              aria-label={`Revoke ${g.targetSystem} ${g.entitlementKey}`}
                              onClick={() => setRevokeGrantTarget(g)}
                            >
                              <ShieldOff className="h-3 w-3" aria-hidden="true" />
                              Revoke
                            </Button>
                          )}
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>

            {/* Provisioning Tasks Section */}
            <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem]">
              <p className="font-semibold text-primary-text">Provisioning Tasks</p>
              {tasksQuery.isLoading ? (
                <p className="mt-1.5 text-secondary-text">Loading tasks...</p>
              ) : (tasksQuery.data?.length ?? 0) === 0 ? (
                <p className="mt-1.5 text-secondary-text">No provisioning tasks recorded.</p>
              ) : (
                <ul className="mt-2 space-y-2">
                  {(tasksQuery.data ?? []).map((t) => (
                    <li
                      key={t.id}
                      className="rounded border border-border-light bg-canvas px-3 py-2"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-medium text-primary-text">
                          {t.targetSystem} · {t.operation}
                        </span>
                        <span className="rounded-full border border-border-light bg-surface px-2 py-0.5 text-[0.75rem] font-medium text-primary-text">
                          {t.status}
                        </span>
                      </div>
                      <p className="mt-0.5 text-[0.75rem] text-secondary-text">
                        {t.entitlementKey} · Attempts: {t.attemptCount}
                        {t.errorMessage ? ` · ${t.errorMessage}` : ''}
                      </p>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {/* Approvals Section */}
            <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem]">
              <p className="font-semibold text-primary-text">Approvals</p>
              {approvalsQuery.isLoading ? (
                <p className="mt-1.5 text-secondary-text">Loading approvals...</p>
              ) : (
                (() => {
                  const empApprovals = (approvalsQuery.data ?? []).filter(
                    (a) => a.employeeId === selectedEmployee.id,
                  );
                  if (empApprovals.length === 0) {
                    return <p className="mt-1.5 text-secondary-text">No approval requests.</p>;
                  }
                  return (
                    <ul className="mt-2 space-y-2">
                      {empApprovals.map((a) => (
                        <li
                          key={a.id}
                          className="flex items-center justify-between gap-2 rounded border border-border-light bg-canvas px-3 py-2"
                        >
                          <div>
                            <p className="font-medium text-primary-text">
                              {a.lifecycleAction} · Plan v{a.planVersion}
                            </p>
                            {a.decisionReason && (
                              <p className="text-[0.75rem] text-secondary-text">
                                {a.decisionReason}
                              </p>
                            )}
                          </div>
                          <span className="rounded-full border border-border-light bg-surface px-2 py-0.5 text-[0.75rem] font-medium text-primary-text">
                            {a.status}
                          </span>
                        </li>
                      ))}
                    </ul>
                  );
                })()
              )}
            </div>

            {/* Activity / Audit Timeline (HR_ADMIN) */}
            {isHrAdmin && (
              <div className="rounded-md border border-border-light bg-surface p-4 text-[0.8125rem]">
                <p className="font-semibold text-primary-text">Recent Activity</p>
                {activityQuery.isLoading ? (
                  <p className="mt-1.5 text-secondary-text">Loading activity...</p>
                ) : (activityQuery.data?.content.length ?? 0) === 0 ? (
                  <p className="mt-1.5 text-secondary-text">No recent audit events.</p>
                ) : (
                  <ul className="mt-2 space-y-2">
                    {(activityQuery.data?.content ?? []).map((ev) => (
                      <li
                        key={ev.seq}
                        className="rounded border border-border-light bg-canvas px-3 py-2"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-medium text-primary-text">{ev.action}</span>
                          <span className="text-[0.8125rem] text-secondary-text">
                            {new Date(ev.createdAt).toLocaleString()}
                          </span>
                        </div>
                        <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
                          Actor: {ev.actor}
                        </p>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}
          </div>
        )}
      </Drawer>

      {/* Safe DRAFT Delete Confirmation */}
      <ConfirmDialog
        open={confirmDeleteOpen}
        onClose={() => setConfirmDeleteOpen(false)}
        onConfirm={() => {
          if (selectedEmployee) {
            deleteMutation.mutate(selectedEmployee.id);
          }
        }}
        title="Delete draft employee?"
        description={
          selectedEmployee
            ? `This will permanently delete ${selectedEmployee.name} (${selectedEmployee.email}) and record the deletion in the audit log.`
            : ''
        }
        confirmLabel="Delete employee"
        variant="danger"
        isLoading={deleteMutation.isPending}
      />

      <ConfirmDialog
        open={Boolean(revokeGrantTarget)}
        onClose={() => setRevokeGrantTarget(null)}
        onConfirm={() => {
          if (revokeGrantTarget) {
            revokeGrantMutation.mutate(revokeGrantTarget.id);
          }
        }}
        title="Revoke employee access?"
        description={
          revokeGrantTarget
            ? `Remove ${revokeGrantTarget.employeeName}'s access to ${revokeGrantTarget.targetSystem} (${revokeGrantTarget.entitlementKey}) via the outbox revocation workflow?`
            : ''
        }
        confirmLabel="Confirm Revocation"
        variant="danger"
        isLoading={revokeGrantMutation.isPending}
      />

      <ConfirmDialog
        open={securityDialogMode !== null}
        onClose={() => {
          setSecurityDialogMode(null);
          setSecurityError(null);
        }}
        onConfirm={() => {
          if (!selectedEmployee || !securityDialogMode || securityMutation.isPending) return;
          const trimmed = securityReason.trim();
          if (trimmed.length < 3) {
            setSecurityError('Please provide a reason (at least 3 characters).');
            return;
          }
          setSecurityError(null);
          securityMutation.mutate({
            id: selectedEmployee.id,
            mode: securityDialogMode,
            reason: trimmed,
          });
        }}
        title={
          securityDialogMode === 'suspend'
            ? 'Suspend Employee Account?'
            : 'Reactivate Employee Account?'
        }
        description={
          selectedEmployee
            ? securityDialogMode === 'suspend'
              ? `WARNING: Suspending ${selectedEmployee.name} (${selectedEmployee.email}) will immediately block application login, invalidate all existing JWT sessions, cancel pending provisioning, and queue external access revocations.`
              : `Reactivating ${selectedEmployee.name} (${selectedEmployee.email}) restores login eligibility. Previously invalidated tokens remain unusable, so the user must sign in again.`
            : ''
        }
        confirmLabel={
          securityDialogMode === 'suspend' ? 'Confirm Suspension' : 'Confirm Reactivation'
        }
        variant={securityDialogMode === 'suspend' ? 'danger' : 'primary'}
        isLoading={securityMutation.isPending}
      >
        <div className="space-y-1.5">
          <label
            htmlFor="account-security-reason"
            className="block text-[0.8125rem] font-medium text-primary-text"
          >
            {securityDialogMode === 'suspend' ? 'Suspension reason' : 'Reactivation reason'}{' '}
            <span className="text-status-failed-text">*</span>
          </label>
          <textarea
            id="account-security-reason"
            rows={2}
            value={securityReason}
            onChange={(e) => {
              setSecurityReason(e.target.value);
              if (securityError) setSecurityError(null);
            }}
            placeholder={
              securityDialogMode === 'suspend'
                ? 'Describe suspicious activity or emergency reason'
                : 'Explain why account access is being restored'
            }
            className="w-full rounded-sm border border-border-medium bg-surface p-2.5 text-[0.8125rem] text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          />
          {securityError && (
            <p role="alert" className="text-[0.8125rem] text-status-failed-text">
              {securityError}
            </p>
          )}
        </div>
      </ConfirmDialog>

      {/* Employee Create / Edit Form Drawer */}
      <EmployeeFormDrawer
        open={formOpen}
        employee={editingEmployee}
        onClose={closeFormDrawer}
        onSaved={(saved) => {
          if (selectedEmployee && selectedEmployee.id === saved.id) {
            setSelectedEmployee(saved);
          }
        }}
      />
    </div>
  );
}
