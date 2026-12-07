import type { ChartDatum } from './Charts';

const STATUS_META: Record<string, { label: string; color: string }> = {
  PROVISIONED: { label: 'Provisioned', color: 'var(--color-status-provisioned-dot)' },
  PARTIAL_FAILURE: { label: 'Partial failure', color: 'var(--color-status-failed-dot)' },
  PENDING_APPROVAL: { label: 'Pending approval', color: 'var(--color-status-pending-dot)' },
  PROVISIONING: { label: 'Provisioning', color: 'var(--color-status-syncing-dot)' },
  AUTO_REVOKING: { label: 'Auto-revoking', color: 'var(--color-status-revoking-dot)' },
  CHANGE_REQUIRES_REVIEW: { label: 'Needs review', color: 'var(--color-status-pending-dot)' },
  DRAFT: { label: 'Draft', color: 'var(--color-status-revoked-dot)' },
  REVOKED: { label: 'Revoked', color: 'var(--color-text-secondary)' },
};

const APPROVAL_META: Record<string, { label: string; color: string }> = {
  APPROVED: { label: 'Approved', color: 'var(--color-status-provisioned-dot)' },
  REJECTED: { label: 'Rejected', color: 'var(--color-status-failed-dot)' },
  PENDING: { label: 'Pending', color: 'var(--color-status-pending-dot)' },
  CANCELLED: { label: 'Cancelled', color: 'var(--color-status-revoked-dot)' },
};

const TASK_META: Record<string, { label: string; color: string }> = {
  DONE: { label: 'Done', color: 'var(--color-status-provisioned-dot)' },
  DEAD: { label: 'Dead', color: 'var(--color-status-failed-dot)' },
  PENDING: { label: 'Pending', color: 'var(--color-status-pending-dot)' },
  RETRYING: { label: 'Retrying', color: 'var(--color-status-syncing-dot)' },
  CANCELLED: { label: 'Cancelled', color: 'var(--color-status-revoked-dot)' },
};

const GRANT_META: Record<string, { label: string; color: string }> = {
  ACTIVE: { label: 'Active', color: 'var(--color-status-provisioned-dot)' },
  REVOKED: { label: 'Revoked', color: 'var(--color-status-revoked-dot)' },
  EXPIRED: { label: 'Expired', color: 'var(--color-status-pending-dot)' },
};

export function mapRecordToChartData(
  record: Record<string, number>,
  metaMap: Record<string, { label: string; color: string }>,
  fallbackColor = 'var(--color-accent-teal)',
): ChartDatum[] {
  return Object.entries(record)
    .sort(([, a], [, b]) => b - a)
    .map(([key, value]) => ({
      key,
      label: metaMap[key]?.label ?? key,
      value,
      color: metaMap[key]?.color ?? fallbackColor,
    }));
}

export function buildDepartmentChartData(record: Record<string, number>): ChartDatum[] {
  return Object.entries(record)
    .sort(([ka, a], [kb, b]) => b - a || ka.localeCompare(kb))
    .map(([dept, count]) => ({
      key: dept,
      label: dept,
      value: count,
      color: 'var(--color-accent-teal)',
    }));
}

export const EMPLOYEE_STATUS_META = STATUS_META;
export const APPROVAL_STATUS_META = APPROVAL_META;
export const TASK_STATUS_META = TASK_META;
export const GRANT_STATUS_META = GRANT_META;
