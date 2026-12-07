import React from 'react';
import { cn } from '@/lib/cn';
import { Pill, type PillStatus } from './Pill';

export interface NodeProps {
  title: string;
  subtitle?: string;
  status: PillStatus;
  meta?: Array<{ label: string; value: string }>;
  selected?: boolean;
  onSelect?: () => void;
  className?: string;
}

const RAIL_COLORS: Record<PillStatus, string> = {
  provisioned: 'bg-status-provisioned-dot',
  pending_approval: 'bg-status-pending-dot',
  auto_revoking: 'bg-status-revoking-dot',
  failed: 'bg-status-failed-dot',
  revoked: 'bg-status-revoked-dot',
  syncing: 'bg-status-syncing-dot',
};

/**
 * 280px workflow node card with 4px left status rail and keyboard selection support.
 */
export function Node({
  title,
  subtitle,
  status,
  meta,
  selected = false,
  onSelect,
  className,
}: NodeProps) {
  const interactive = Boolean(onSelect);

  const handleKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (!onSelect) return;
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      onSelect();
    }
  };

  return (
    <div
      role={interactive ? 'button' : undefined}
      tabIndex={interactive ? 0 : undefined}
      aria-pressed={interactive ? selected : undefined}
      onClick={onSelect}
      onKeyDown={handleKeyDown}
      className={cn(
        'relative flex w-node overflow-hidden rounded-md border bg-surface text-left transition-shadow',
        selected ? 'border-ink shadow-md ring-1 ring-ink' : 'border-border-light shadow-sm',
        interactive &&
          'cursor-pointer hover:border-border-medium focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink focus-visible:ring-offset-2',
        className,
      )}
    >
      <div className={cn('w-1 shrink-0', RAIL_COLORS[status])} aria-hidden="true" />
      <div className="min-w-0 flex-1 p-3">
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            <p className="truncate text-[0.8125rem] font-semibold text-primary-text">{title}</p>
            {subtitle && (
              <p className="mt-0.5 truncate text-[0.8125rem] text-secondary-text">{subtitle}</p>
            )}
          </div>
          <Pill status={status} />
        </div>
        {meta && meta.length > 0 && (
          <dl className="mt-2.5 space-y-1 border-t border-border-light pt-2">
            {meta.map((entry) => (
              <div
                key={entry.label}
                className="flex items-center justify-between gap-2 text-[0.8125rem]"
              >
                <dt className="text-secondary-text">{entry.label}</dt>
                <dd className="truncate font-mono text-[0.8125rem] tabular-nums text-primary-text">
                  {entry.value}
                </dd>
              </div>
            ))}
          </dl>
        )}
      </div>
    </div>
  );
}
