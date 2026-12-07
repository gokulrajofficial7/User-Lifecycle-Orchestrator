import { cn } from '@/lib/cn';

export type PillStatus =
  'provisioned' | 'pending_approval' | 'auto_revoking' | 'failed' | 'revoked' | 'syncing';

export interface PillProps {
  status: PillStatus;
  label?: string;
  className?: string;
}

interface PillStyleConfig {
  label: string;
  container: string;
  dot: string;
  pulse?: boolean;
}

const PILL_STYLES: Record<PillStatus, PillStyleConfig> = {
  provisioned: {
    label: 'Provisioned',
    container: 'bg-status-provisioned-bg text-status-provisioned-text',
    dot: 'bg-status-provisioned-dot',
  },
  pending_approval: {
    label: 'Pending Approval',
    container: 'bg-status-pending-bg text-status-pending-text',
    dot: 'bg-status-pending-dot',
  },
  auto_revoking: {
    label: 'Auto-Revoking',
    container: 'bg-status-revoking-bg text-status-revoking-text',
    dot: 'bg-status-revoking-dot',
    pulse: true,
  },
  failed: {
    label: 'Failed',
    container: 'bg-status-failed-bg text-status-failed-text',
    dot: 'bg-status-failed-dot',
  },
  revoked: {
    label: 'Revoked',
    container: 'bg-status-revoked-bg text-status-revoked-text',
    dot: 'bg-status-revoked-dot',
  },
  syncing: {
    label: 'Syncing',
    container: 'bg-status-syncing-bg text-status-syncing-text',
    dot: 'bg-status-syncing-dot',
    pulse: true,
  },
};

/**
 * Lifecycle status pill with semantic dot indicator and restrained pulse for active states.
 */
export function Pill({ status, label, className }: PillProps) {
  const config = PILL_STYLES[status];

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2 py-0.5 text-[0.8125rem] font-medium leading-4 tracking-[0.01em]',
        config.container,
        className,
      )}
    >
      <span
        aria-hidden="true"
        className={cn(
          'h-1.5 w-1.5 shrink-0 rounded-full',
          config.dot,
          config.pulse && 'animate-live-pulse',
        )}
      />
      <span>{label ?? config.label}</span>
    </span>
  );
}
