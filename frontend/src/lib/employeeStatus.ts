import type { PillStatus } from '@/components/ui';

export type BackendEmployeeStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'PROVISIONING'
  | 'PROVISIONED'
  | 'CHANGE_REQUIRES_REVIEW'
  | 'PARTIAL_FAILURE'
  | 'SCHEDULED_REVOCATION'
  | 'AUTO_REVOKING'
  | 'REVOKED';

export interface EmployeeStatusDisplay {
  pillStatus: PillStatus;
  label: string;
}

const STATUS_MAP: Record<string, EmployeeStatusDisplay> = {
  DRAFT: { pillStatus: 'revoked', label: 'Draft' },
  PENDING_APPROVAL: { pillStatus: 'pending_approval', label: 'Pending Approval' },
  PROVISIONING: { pillStatus: 'syncing', label: 'Provisioning' },
  PROVISIONED: { pillStatus: 'provisioned', label: 'Provisioned' },
  CHANGE_REQUIRES_REVIEW: { pillStatus: 'pending_approval', label: 'Needs Review' },
  PARTIAL_FAILURE: { pillStatus: 'failed', label: 'Partial Failure' },
  SCHEDULED_REVOCATION: { pillStatus: 'pending_approval', label: 'Scheduled Revocation' },
  AUTO_REVOKING: { pillStatus: 'auto_revoking', label: 'Auto-Revoking' },
  REVOKED: { pillStatus: 'revoked', label: 'Revoked' },
};

export function mapEmployeeStatus(status: string): EmployeeStatusDisplay {
  return STATUS_MAP[status] ?? { pillStatus: 'revoked', label: status };
}

export function formatEmploymentType(type: string): string {
  switch (type) {
    case 'FULL_TIME':
      return 'Full-time';
    case 'INTERN':
      return 'Intern';
    case 'CONTRACTOR':
      return 'Contractor';
    default:
      return type;
  }
}

export function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const first = parts[0];
  if (!first) return '?';
  if (parts.length === 1) return first.slice(0, 2).toUpperCase();
  const last = parts[parts.length - 1] ?? first;
  return ((first[0] ?? '') + (last[0] ?? '')).toUpperCase();
}
