import { cn } from '@/lib/cn';

export interface OrchestratorLogoMarkProps {
  size?: number;
  className?: string;
}

/**
 * Official Orchestrator brand mark using the supplied Teal Electron Orbit artwork.
 */
export function OrchestratorLogoMark({ size = 28, className }: OrchestratorLogoMarkProps) {
  return (
    <img
      src="/orchestrator-icon.png"
      alt=""
      width={size}
      height={size}
      aria-hidden="true"
      draggable={false}
      style={{ width: size, height: size }}
      className={cn(
        'aspect-square shrink-0 select-none rounded-[22%] object-cover shadow-xs',
        className,
      )}
    />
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
          <span className="block truncate text-[1.0625rem] font-bold tracking-[-0.02em] text-primary-text">
            Orchestrator
          </span>
          {subtitle && (
            <span className="mt-[0.125rem] block truncate text-[0.8125rem] font-normal text-secondary-text">
              {subtitle}
            </span>
          )}
        </span>
      )}
    </span>
  );
}
