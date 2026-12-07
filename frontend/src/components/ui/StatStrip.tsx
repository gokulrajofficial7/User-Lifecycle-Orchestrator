import { cn } from '@/lib/cn';

export interface StatItem {
  id?: string;
  label: string;
  value: string | number;
  delta?: string;
  mono?: boolean;
  onClick?: () => void;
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
    <dl className={cn('grid grid-cols-1 gap-[1rem] sm:grid-cols-2 lg:grid-cols-4', className)}>
      {items.map((item, index) => {
        const inner = (
          <>
            <dt className="text-[0.9375rem] font-medium text-text-soft">{item.label}</dt>
            <dd className="mt-[0.5rem] flex items-baseline gap-[0.5rem]">
              <span
                className={cn(
                  'text-[2.125rem] font-bold tabular-nums leading-[1.1] tracking-[-0.02em] text-primary-text',
                  item.mono && 'font-mono text-[1.875rem]',
                )}
              >
                {item.value}
              </span>
              {item.delta && (
                <span className="text-[0.8125rem] font-medium tabular-nums text-secondary-text">
                  {item.delta}
                </span>
              )}
            </dd>
          </>
        );

        if (item.onClick) {
          return (
            <button
              key={item.id ?? `${item.label}-${index}`}
              type="button"
              onClick={item.onClick}
              className="hover:border-accent-teal/50 flex min-h-[7.5rem] w-full flex-col justify-between rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] text-left shadow-xs transition-[border-color,box-shadow] duration-fast ease-standard hover:shadow-sm focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
            >
              {inner}
            </button>
          );
        }

        return (
          <div
            key={item.id ?? `${item.label}-${index}`}
            className="flex min-h-[7.5rem] flex-col justify-between rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] shadow-xs"
          >
            {inner}
          </div>
        );
      })}
    </dl>
  );
}
