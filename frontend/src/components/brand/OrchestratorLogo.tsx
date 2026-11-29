import { cn } from '@/lib/cn';

export interface OrchestratorLogoMarkProps {
  size?: number;
  className?: string;
}

/**
 * Scalable SVG brand mark for Orchestrator:
 * dark ink rounded-square, white orbit ring, teal central core, and white orbit satellite.
 */
export function OrchestratorLogoMark({ size = 28, className }: OrchestratorLogoMarkProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 32 32"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className={cn('shrink-0', className)}
    >
      <rect width="32" height="32" rx="7" className="fill-ink" />
      <circle cx="16" cy="16" r="8.25" className="stroke-surface" strokeWidth="2.4" />
      <circle cx="16" cy="16" r="3.6" className="fill-status-syncing-dot" />
      <circle cx="21.8" cy="10.2" r="2.1" className="fill-surface" />
    </svg>
  );
}

export interface OrchestratorLogoProps {
  size?: number;
  showWordmark?: boolean;
  subtitle?: string;
  className?: string;
}

/**
 * Orchestrator brand lockup pairing the scalable SVG mark with the wordmark.
 */
export function OrchestratorLogo({
  size = 28,
  showWordmark = true,
  subtitle,
  className,
}: OrchestratorLogoProps) {
  return (
    <span className={cn('inline-flex items-center gap-2.5', className)}>
      <OrchestratorLogoMark size={size} />
      {showWordmark && (
        <span className="min-w-0 leading-none">
          <span className="block truncate text-[14px] font-semibold tracking-[-0.02em] text-primary-text">
            Orchestrator
          </span>
          {subtitle && (
            <span className="mt-0.5 block truncate text-[11px] font-normal text-secondary-text">
              {subtitle}
            </span>
          )}
        </span>
      )}
    </span>
  );
}
