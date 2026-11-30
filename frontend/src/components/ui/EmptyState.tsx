import React from 'react';
import { Inbox } from 'lucide-react';
import { cn } from '@/lib/cn';

export interface EmptyStateProps {
  icon?: React.ReactNode;
  title: string;
  description?: string;
  action?: React.ReactNode;
  headingLevel?: 'h1' | 'h2' | 'h3';
  className?: string;
}

/**
 * Centered empty state for tables, panels, and filtered views.
 */
export function EmptyState({
  icon,
  title,
  description,
  action,
  headingLevel = 'h3',
  className,
}: EmptyStateProps) {
  const HeadingTag = headingLevel;
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center rounded-md border border-dashed border-border-medium bg-surface px-6 py-12 text-center',
        className,
      )}
    >
      <div
        className="flex h-10 w-10 items-center justify-center rounded-md border border-border-light bg-canvas text-secondary-text"
        aria-hidden="true"
      >
        {icon ?? <Inbox className="h-5 w-5" />}
      </div>
      <HeadingTag className="mt-3 text-[13px] font-semibold text-primary-text">{title}</HeadingTag>
      {description && (
        <p className="mt-1 max-w-sm text-[12px] leading-[18px] text-secondary-text">
          {description}
        </p>
      )}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}
