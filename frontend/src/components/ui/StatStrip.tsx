import { cn } from '@/lib/cn';

export interface StatItem {
  id?: string;
  label: string;
  value: string | number;
  delta?: string;
  mono?: boolean;
}

export interface StatStripProps {
  items: StatItem[];
  className?: string;
}

/**
 * Compact horizontal metric strip with crisp 1px dividers and tabular numerals.
 */
export function StatStrip({ items, className }: StatStripProps) {
  return (
    <dl
      className={cn(
        'grid grid-cols-2 divide-y divide-border-light rounded-md border border-border-light bg-surface shadow-xs sm:auto-cols-fr sm:grid-flow-col sm:divide-x sm:divide-y-0',
        className,
      )}
    >
      {items.map((item, index) => (
        <div key={item.id ?? `${item.label}-${index}`} className="px-4 py-3">
          <dt className="text-[11px] font-medium uppercase tracking-[0.04em] text-secondary-text">
            {item.label}
          </dt>
          <dd className="mt-1 flex items-baseline gap-2">
            <span
              className={cn(
                'text-[20px] font-semibold tabular-nums leading-6 tracking-[-0.02em] text-primary-text',
                item.mono && 'font-mono text-[18px]',
              )}
            >
              {item.value}
            </span>
            {item.delta && (
              <span className="text-[11px] font-medium tabular-nums text-secondary-text">
                {item.delta}
              </span>
            )}
          </dd>
        </div>
      ))}
    </dl>
  );
}
