import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, RefreshCw, ShieldAlert, ShieldCheck } from 'lucide-react';
import { listAuditLogs, verifyAuditChain, type AuditLogEntryDto } from '@/api/audit';
import { Button, DataTable, SearchInput, Skeleton, type DataTableColumn } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

function formatPrettyJson(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

function shortHash(hash: string): string {
  if (hash.length <= 14) return hash;
  return `${hash.slice(0, 8)}...${hash.slice(-4)}`;
}

/**
 * Audit Log view modeled after 25-audit-log-verified.png, backed by real
 * GET /api/v1/audit/verify and GET /api/v1/audit/logs for HR_ADMIN operators.
 */
export function AuditPage() {
  const user = useAuthStore((s) => s.user);
  const isHrAdmin = user?.role === 'HR_ADMIN';

  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [actionFilter, setActionFilter] = useState('');
  const [selectedEntry, setSelectedEntry] = useState<AuditLogEntryDto | null>(null);

  const verifyQuery = useQuery({
    queryKey: ['audit', 'verify'],
    queryFn: verifyAuditChain,
    enabled: isHrAdmin,
  });

  const logsQuery = useQuery({
    queryKey: ['audit', 'logs', { page, search, actionFilter }],
    queryFn: () => listAuditLogs({ page, size: 15, action: actionFilter, search }),
    enabled: isHrAdmin,
  });

  const data = verifyQuery.data;
  const entries = logsQuery.data?.content ?? [];
  const activeEntry = selectedEntry ?? entries[0] ?? null;

  const columns: DataTableColumn<AuditLogEntryDto>[] = [
    {
      key: 'seq',
      header: 'Entry',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-primary-text">
          #{row.seq}
        </span>
      ),
    },
    {
      key: 'createdAt',
      header: 'Time (UTC)',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] tabular-nums text-secondary-text">
          {row.createdAt.replace('T', ' ').slice(0, 19)}
        </span>
      ),
    },
    {
      key: 'actor',
      header: 'Actor',
      render: (row) => <span className="text-[0.8125rem] text-primary-text">{row.actor}</span>,
    },
    {
      key: 'action',
      header: 'Action',
      render: (row) => (
        <span className="inline-flex items-center rounded-sm border border-border-light bg-canvas px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-primary-text">
          {row.action}
        </span>
      ),
    },
    {
      key: 'entity',
      header: 'Entity',
      render: (row) => (
        <span className="text-[0.8125rem] text-primary-text">
          {row.entityType} <span className="font-mono text-secondary-text">#{row.entityId}</span>
        </span>
      ),
    },
    {
      key: 'hash',
      header: 'Hash',
      mono: true,
      render: (row) => (
        <span className="font-mono text-[0.8125rem] text-accent-teal">{shortHash(row.hash)}</span>
      ),
    },
  ];

  return (
    <div className="w-full space-y-5">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-[2rem] font-bold tracking-[-0.02em] text-primary-text">Audit Log</h1>
          <p className="mt-0.5 text-[0.8125rem] text-secondary-text">
            Every state change is recorded. Each entry includes the hash of the one before it.
          </p>
        </div>

        {isHrAdmin && (
          <Button
            variant="secondary"
            size="sm"
            isLoading={verifyQuery.isFetching || logsQuery.isFetching}
            onClick={() => {
              void verifyQuery.refetch();
              void logsQuery.refetch();
            }}
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Verify again
          </Button>
        )}
      </div>

      {/* Live Hash-Chain Verification Banner */}
      {!isHrAdmin ? (
        <div className="flex items-start gap-3 rounded-md border border-border-light bg-surface px-4 py-3.5 shadow-xs">
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-secondary-text" aria-hidden="true" />
          <div className="text-[0.8125rem]">
            <p className="font-semibold text-primary-text">
              Cryptographic chain verification requires HR_ADMIN
            </p>
            <p className="mt-0.5 text-secondary-text">
              Signed-in role <span className="font-mono">{user?.role ?? 'UNKNOWN'}</span> can view
              lifecycle governance status, while full ledger inspection is restricted to HR
              administrators.
            </p>
          </div>
        </div>
      ) : (
        <>
          {verifyQuery.isLoading ? (
            <div className="rounded-md border border-border-light bg-surface p-4 shadow-xs">
              <Skeleton className="h-10 w-full" />
            </div>
          ) : verifyQuery.isError ? (
            <div
              role="alert"
              className="border-status-failed-dot/30 flex flex-wrap items-center justify-between gap-3 rounded-md border bg-status-failed-bg px-4 py-3 text-[0.8125rem] text-status-failed-text"
            >
              <div className="flex items-center gap-2">
                <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>
                  {(verifyQuery.error as Error | null)?.message ||
                    'Unable to verify audit hash chain.'}
                </span>
              </div>
              <Button variant="secondary" size="sm" onClick={() => void verifyQuery.refetch()}>
                Retry
              </Button>
            </div>
          ) : data?.valid ? (
            <div className="border-status-provisioned-dot/35 bg-status-provisioned-bg/60 flex flex-wrap items-center justify-between gap-3 rounded-md border px-4 py-3.5 shadow-xs">
              <div className="flex items-start gap-3">
                <ShieldCheck
                  className="mt-0.5 h-5 w-5 shrink-0 text-status-provisioned-text"
                  aria-hidden="true"
                />
                <div className="text-[0.8125rem]">
                  <p className="font-semibold text-status-provisioned-text">Chain verified</p>
                  <p className="mt-0.5 text-primary-text">
                    <span className="font-mono tabular-nums">{data.totalEntries}</span> entries
                    checked{data.message ? ` — ${data.message}` : ', no broken links.'}
                  </p>
                </div>
              </div>
              <span className="rounded-full bg-surface px-2.5 py-1 font-mono text-[0.8125rem] font-medium text-status-provisioned-text shadow-xs">
                SHA-256 linked
              </span>
            </div>
          ) : (
            <div
              role="alert"
              className="border-status-failed-dot/40 flex flex-wrap items-center justify-between gap-3 rounded-md border bg-status-failed-bg px-4 py-3.5 text-[0.8125rem] text-status-failed-text shadow-xs"
            >
              <div className="flex items-start gap-3">
                <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
                <div>
                  <p className="font-semibold">Chain verification failed</p>
                  <p className="mt-0.5">
                    {data?.message || 'Hash mismatch detected.'}
                    {data?.firstBrokenSeq !== null && data?.firstBrokenSeq !== undefined
                      ? ` First broken sequence: #${data.firstBrokenSeq}.`
                      : ''}
                  </p>
                </div>
              </div>
            </div>
          )}

          {/* Filter toolbar */}
          <div className="flex flex-wrap items-center gap-3">
            <SearchInput
              value={search}
              onChange={(val) => {
                setSearch(val);
                setPage(0);
              }}
              placeholder="Search actor, action, or entity..."
              className="w-full sm:w-72"
            />
            <select
              aria-label="Filter by audit action"
              value={actionFilter}
              onChange={(e) => {
                setActionFilter(e.target.value);
                setPage(0);
              }}
              className="focus:ring-accent-teal/15 h-[2.5rem] rounded-sm border border-border-control bg-surface px-2.5 text-[0.8125rem] text-primary-text focus:border-accent-teal focus:outline-none focus:ring-2"
            >
              <option value="">Action: Any</option>
              <option value="AUTH_LOGIN_SUCCESS">AUTH_LOGIN_SUCCESS</option>
              <option value="EMPLOYEE_CREATED">EMPLOYEE_CREATED</option>
              <option value="APPROVAL_PENDING">APPROVAL_PENDING</option>
              <option value="APPROVAL_APPROVED">APPROVAL_APPROVED</option>
              <option value="APPROVAL_REJECTED">APPROVAL_REJECTED</option>
              <option value="DEMO_USER_SEEDED">DEMO_USER_SEEDED</option>
            </select>
          </div>

          {/* Persisted Audit Log Table */}
          <DataTable
            columns={columns}
            data={entries}
            rowKey={(row) => String(row.seq)}
            isLoading={logsQuery.isLoading}
            onRowClick={(row) => setSelectedEntry(row)}
            emptyTitle="No audit entries match"
            emptyDescription="Adjust the search or action filter to inspect persisted ledger records."
          />

          {/* Pagination */}
          {logsQuery.data && logsQuery.data.totalPages > 1 && (
            <div className="flex items-center justify-between text-[0.8125rem] text-secondary-text">
              <span>
                Page {logsQuery.data.page + 1} of {logsQuery.data.totalPages} (
                {logsQuery.data.totalElements} entries)
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </Button>
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={page + 1 >= logsQuery.data.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </Button>
              </div>
            </div>
          )}

          {/* Selected Entry Inspector (25-audit-log-verified.png bottom panel) */}
          {activeEntry && (
            <section className="rounded-md border border-border-light bg-surface p-5 shadow-xs">
              <div className="flex flex-wrap items-center gap-2.5">
                <h2 className="text-[0.875rem] font-semibold text-primary-text">
                  Entry #{activeEntry.seq}
                </h2>
                <span className="rounded-sm bg-status-provisioned-bg px-2 py-0.5 font-mono text-[0.8125rem] font-medium text-status-provisioned-text">
                  {data?.valid ? 'Hash verified' : 'Recorded'}
                </span>
                <span className="font-mono text-[0.8125rem] text-secondary-text">
                  {activeEntry.action} · {activeEntry.entityType} #{activeEntry.entityId}
                </span>
              </div>

              <div className="mt-4 grid grid-cols-1 gap-5 lg:grid-cols-12">
                <div className="lg:col-span-7">
                  <p className="mb-1.5 text-[0.8125rem] font-medium text-secondary-text">
                    Canonical payload (secrets redacted before storing)
                  </p>
                  <pre className="overflow-x-auto rounded-md bg-ink p-4 font-mono text-[0.8125rem] leading-5 text-teal-soft">
                    {formatPrettyJson(activeEntry.payloadJson)}
                  </pre>
                </div>

                <dl className="space-y-3 text-[0.8125rem] lg:col-span-5">
                  <div>
                    <dt className="text-secondary-text">Actor</dt>
                    <dd className="mt-0.5 font-mono text-primary-text">{activeEntry.actor}</dd>
                  </div>
                  <div>
                    <dt className="text-secondary-text">Created at (UTC)</dt>
                    <dd className="mt-0.5 font-mono tabular-nums text-primary-text">
                      {activeEntry.createdAt}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-secondary-text">Previous hash</dt>
                    <dd className="mt-0.5 break-all font-mono text-[0.8125rem] text-secondary-text">
                      {activeEntry.prevHash}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-secondary-text">This hash</dt>
                    <dd className="mt-0.5 break-all font-mono text-[0.8125rem] text-accent-teal">
                      {activeEntry.hash}
                    </dd>
                  </div>
                </dl>
              </div>
            </section>
          )}
        </>
      )}
    </div>
  );
}
