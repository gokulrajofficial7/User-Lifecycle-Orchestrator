import { cn } from '@/lib/cn';

export interface SkeletonProps {
  className?: string;
}

/**
 * Neutral loading placeholder that respects prefers-reduced-motion.
 */
export function Skeleton({ className }: SkeletonProps) {
  return (
    <div
      aria-hidden="true"
      className={cn('animate-pulse rounded-sm bg-border-light/70', className)}
    />
  );
}

export interface SkeletonTextProps {
  lines?: number;
  className?: string;
}

/**
 * Multi-line text skeleton placeholder.
 */
export function SkeletonText({ lines = 3, className }: SkeletonTextProps) {
  return (
    <div className={cn('space-y-2', className)} aria-hidden="true">
      {Array.from({ length: lines }).map((_, idx) => (
        <Skeleton key={idx} className={cn('h-3', idx === lines - 1 ? 'w-2/3' : 'w-full')} />
      ))}
    </div>
  );
}
