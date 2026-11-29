import { useState } from 'react';
import { ShieldCheck, Plus } from 'lucide-react';
import {
  Button,
  ConfirmDialog,
  DataTable,
  Drawer,
  EmptyState,
  Node,
  Pill,
  SearchInput,
  Skeleton,
  SkeletonText,
  StatStrip,
  ToastContainer,
  useToastStore,
  type DataTableColumn,
  type PillStatus,
} from '@/components/ui';

interface DemoRow {
  id: string;
  employee: string;
  system: string;
  status: PillStatus;
  updatedAt: string;
}

const DEMO_ROWS: DemoRow[] = [
  {
    id: 'GR-1042',
    employee: 'Elena Rostova',
    system: 'GitHub',
    status: 'provisioned',
    updatedAt: '2026-11-29 14:12',
  },
  {
    id: 'GR-1043',
    employee: 'Marcus Vance',
    system: 'Slack',
    status: 'pending_approval',
    updatedAt: '2026-11-29 14:18',
  },
  {
    id: 'GR-1044',
    employee: 'Priya Nair',
    system: 'Discord',
    status: 'auto_revoking',
    updatedAt: '2026-11-29 14:21',
  },
];

const COLUMNS: Array<DataTableColumn<DemoRow>> = [
  {
    key: 'id',
    header: 'Grant ID',
    mono: true,
    sortValue: (r) => r.id,
    render: (r) => r.id,
  },
  {
    key: 'employee',
    header: 'Employee',
    sortValue: (r) => r.employee,
    render: (r) => <span className="font-medium">{r.employee}</span>,
  },
  {
    key: 'system',
    header: 'System',
    sortValue: (r) => r.system,
    render: (r) => r.system,
  },
  {
    key: 'status',
    header: 'Status',
    render: (r) => <Pill status={r.status} />,
  },
  {
    key: 'updatedAt',
    header: 'Updated',
    mono: true,
    align: 'right',
    sortValue: (r) => r.updatedAt,
    render: (r) => r.updatedAt,
  },
];

/**
 * Dev-only design system showcase for inspecting tokens and all 11 UI primitives.
 */
export function DesignSystemShowcasePage() {
  const [search, setSearch] = useState('');
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [selectedNode, setSelectedNode] = useState<string>('github');
  const pushToast = useToastStore((s) => s.push);

  const filteredRows = DEMO_ROWS.filter(
    (r) =>
      r.employee.toLowerCase().includes(search.toLowerCase()) ||
      r.id.toLowerCase().includes(search.toLowerCase()),
  );

  return (
    <div className="min-h-screen bg-canvas p-8 text-primary-text">
      <div className="mx-auto max-w-5xl space-y-8">
        <header className="border-b border-border-light pb-4">
          <p className="font-mono text-[11px] uppercase tracking-[0.06em] text-secondary-text">
            Dev Only · Design System
          </p>
          <h1 className="mt-1 text-[22px] font-semibold tracking-[-0.02em]">
            ULO Design System Showcase
          </h1>
        </header>

        <section className="space-y-3">
          <h2 className="text-[14px] font-semibold">1. StatStrip</h2>
          <StatStrip
            items={[
              { label: 'Active Employees', value: 1284, delta: '+12 this week' },
              { label: 'Pending Approvals', value: 14 },
              { label: 'Provisioned Grants', value: 4920, mono: true },
              { label: 'Residue Findings', value: 3 },
            ]}
          />
        </section>

        <section className="space-y-3">
          <h2 className="text-[14px] font-semibold">2. Buttons &amp; 3. Status Pills</h2>
          <div className="flex flex-wrap items-center gap-3 rounded-md border border-border-light bg-surface p-4">
            <Button variant="primary" leftIcon={<Plus className="h-3.5 w-3.5" />}>
              Primary Action
            </Button>
            <Button variant="secondary" onClick={() => setDrawerOpen(true)}>
              Open Drawer
            </Button>
            <Button
              variant="ghost"
              onClick={() =>
                pushToast({
                  title: 'Synced',
                  description: 'Audit chain verified.',
                  variant: 'success',
                })
              }
            >
              Trigger Toast
            </Button>
            <Button variant="danger" onClick={() => setConfirmOpen(true)}>
              Revoke Access
            </Button>
            <Button isLoading>Provisioning</Button>
          </div>
          <div className="flex flex-wrap items-center gap-2 rounded-md border border-border-light bg-surface p-4">
            <Pill status="provisioned" />
            <Pill status="pending_approval" />
            <Pill status="auto_revoking" />
            <Pill status="failed" />
            <Pill status="revoked" />
            <Pill status="syncing" />
          </div>
        </section>

        <section className="space-y-3">
          <h2 className="text-[14px] font-semibold">4. SearchInput &amp; 5. DataTable</h2>
          <div className="max-w-xs">
            <SearchInput
              value={search}
              onChange={setSearch}
              placeholder="Filter by employee or ID..."
              shortcutHint="/"
            />
          </div>
          <DataTable
            columns={COLUMNS}
            data={filteredRows}
            rowKey={(r) => r.id}
            onRowClick={() => setDrawerOpen(true)}
            emptyTitle="No matching grants"
            emptyDescription="Try clearing the search query."
          />
        </section>

        <section className="space-y-3">
          <h2 className="text-[14px] font-semibold">6. Workflow Nodes (280px, 4px rail)</h2>
          <div className="dot-grid-masked flex flex-wrap gap-4 rounded-md border border-border-light bg-surface p-6">
            <Node
              title="GitHub Organization"
              subtitle="engineering-core"
              status="provisioned"
              selected={selectedNode === 'github'}
              onSelect={() => setSelectedNode('github')}
              meta={[
                { label: 'Role', value: 'member' },
                { label: 'Grant', value: 'GR-1042' },
              ]}
            />
            <Node
              title="Slack Workspace"
              subtitle="#eng-platform"
              status="syncing"
              selected={selectedNode === 'slack'}
              onSelect={() => setSelectedNode('slack')}
              meta={[
                { label: 'Seat', value: 'standard' },
                { label: 'Latency', value: '140ms' },
              ]}
            />
          </div>
        </section>

        <section className="grid gap-4 md:grid-cols-2">
          <div className="space-y-3">
            <h2 className="text-[14px] font-semibold">7. Skeleton</h2>
            <div className="rounded-md border border-border-light bg-surface p-4">
              <Skeleton className="mb-3 h-5 w-1/3" />
              <SkeletonText lines={3} />
            </div>
          </div>
          <div className="space-y-3">
            <h2 className="text-[14px] font-semibold">8. EmptyState</h2>
            <EmptyState
              icon={<ShieldCheck className="h-5 w-5" />}
              title="No access residue detected"
              description="All offboarded accounts have zero orphaned entitlements."
              action={
                <Button variant="secondary" size="sm">
                  Run Scan
                </Button>
              }
            />
          </div>
        </section>
      </div>

      <Drawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title="Grant Inspection"
        subtitle="520px slide-over drawer"
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setDrawerOpen(false)}>
              Close
            </Button>
          </div>
        }
      >
        <p className="text-[13px] text-secondary-text">
          Press Escape or click Close to dismiss this drawer.
        </p>
      </Drawer>

      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        onConfirm={() => {
          setConfirmOpen(false);
          pushToast({ title: 'Revocation queued', variant: 'warning' });
        }}
        title="Revoke all active grants?"
        description="This immediately queues deprovisioning across GitHub, Discord, Email, and Slack."
        confirmLabel="Revoke Grants"
        variant="danger"
      />

      <ToastContainer />
    </div>
  );
}
