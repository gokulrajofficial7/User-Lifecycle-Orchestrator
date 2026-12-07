import React, { useState } from 'react';
import { cn } from '@/lib/cn';

export interface ChartDatum {
  key: string;
  label: string;
  value: number;
  color: string;
}

export interface ChartCardProps {
  title: string;
  subtitle?: string;
  children: React.ReactNode;
  className?: string;
}

/**
 * Consistent enterprise chart card shell that responds to normal and high-contrast themes.
 */
export function ChartCard({ title, subtitle, children, className }: ChartCardProps) {
  return (
    <section
      className={cn(
        'flex flex-col rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] shadow-xs',
        className,
      )}
    >
      <div className="mb-[1.25rem]">
        <h3 className="text-[1.125rem] font-bold text-primary-text">{title}</h3>
        {subtitle && (
          <p className="mt-[0.25rem] text-[0.8125rem] text-secondary-text">{subtitle}</p>
        )}
      </div>
      <div className="flex flex-1 flex-col justify-between">{children}</div>
    </section>
  );
}

export interface DoughnutChartProps {
  items: ChartDatum[];
  centerTotal: number;
  centerLabel: string;
  ariaLabel: string;
}

/**
 * Accessible SVG doughnut chart with center total, hover readout, and tabular legend.
 */
export function DoughnutChart({ items, centerTotal, centerLabel, ariaLabel }: DoughnutChartProps) {
  const [hoveredKey, setHoveredKey] = useState<string | null>(null);
  const nonZero = items.filter((item) => item.value > 0);
  const sum = nonZero.reduce((acc, item) => acc + item.value, 0);

  if (sum === 0) {
    return (
      <div className="flex min-h-[12rem] items-center justify-center rounded-[0.5rem] border border-dashed border-border-light bg-canvas px-[1rem] py-[2rem] text-center text-[0.875rem] text-secondary-text">
        No records available for this breakdown.
      </div>
    );
  }

  const size = 164;
  const strokeWidth = 22;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  let cumulative = 0;

  const activeItem = hoveredKey ? nonZero.find((d) => d.key === hoveredKey) : null;

  return (
    <div className="flex flex-col items-center gap-[1.25rem]">
      <div className="relative flex items-center justify-center">
        <svg
          width={size}
          height={size}
          viewBox={`0 0 ${size} ${size}`}
          role="img"
          aria-label={ariaLabel}
          className="overflow-visible"
        >
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke="var(--color-surface-sunken)"
            strokeWidth={strokeWidth}
          />
          {nonZero.map((item) => {
            const fraction = item.value / sum;
            const dashLength = fraction * circumference;
            const dashOffset = -cumulative * circumference;
            cumulative += fraction;
            const isHovered = hoveredKey === item.key;

            return (
              <circle
                key={item.key}
                cx={size / 2}
                cy={size / 2}
                r={radius}
                fill="none"
                stroke={item.color}
                strokeWidth={isHovered ? strokeWidth + 3 : strokeWidth}
                strokeDasharray={`${dashLength} ${circumference - dashLength}`}
                strokeDashoffset={dashOffset}
                transform={`rotate(-90 ${size / 2} ${size / 2})`}
                onMouseEnter={() => setHoveredKey(item.key)}
                onMouseLeave={() => setHoveredKey(null)}
                className="cursor-pointer transition-[stroke-width] duration-fast ease-standard"
              >
                <title>{`${item.label}: ${item.value} (${Math.round(fraction * 100)}%)`}</title>
              </circle>
            );
          })}
        </svg>

        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center text-center">
          <span className="text-[1.875rem] font-bold tabular-nums leading-none text-primary-text">
            {activeItem ? activeItem.value : centerTotal}
          </span>
          <span className="mt-[0.25rem] max-w-[6.5rem] truncate text-[0.8125rem] font-medium text-secondary-text">
            {activeItem ? activeItem.label : centerLabel}
          </span>
        </div>
      </div>

      <ul className="w-full space-y-[0.5rem]" aria-label={`${ariaLabel} legend`}>
        {items.map((item) => (
          <li
            key={item.key}
            onMouseEnter={() => setHoveredKey(item.key)}
            onMouseLeave={() => setHoveredKey(null)}
            className={cn(
              'flex items-center justify-between gap-[0.75rem] rounded-[0.375rem] px-[0.375rem] py-[0.125rem] text-[0.875rem] transition-colors',
              hoveredKey === item.key && 'bg-canvas',
            )}
          >
            <span className="flex min-w-0 items-center gap-[0.5rem]">
              <span
                aria-hidden="true"
                className="h-[0.625rem] w-[0.625rem] shrink-0 rounded-full"
                style={{ backgroundColor: item.color }}
              />
              <span className="truncate text-text-soft">{item.label}</span>
            </span>
            <span className="font-mono font-semibold tabular-nums text-primary-text">
              {item.value}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}

export interface HorizontalBarChartProps {
  items: ChartDatum[];
  ariaLabel: string;
}

/**
 * Responsive horizontal bar chart with full labels, tracks, and exact tabular counts.
 */
export function HorizontalBarChart({ items, ariaLabel }: HorizontalBarChartProps) {
  if (items.length === 0) {
    return (
      <div className="flex min-h-[12rem] items-center justify-center rounded-[0.5rem] border border-dashed border-border-light bg-canvas px-[1rem] py-[2rem] text-center text-[0.875rem] text-secondary-text">
        No records available for this breakdown.
      </div>
    );
  }

  const maxVal = Math.max(...items.map((i) => i.value), 1);

  return (
    <div role="img" aria-label={ariaLabel} className="space-y-[0.875rem]">
      {items.map((item) => {
        const pct = Math.max(item.value > 0 ? 4 : 0, Math.round((item.value / maxVal) * 100));
        return (
          <div key={item.key} className="space-y-[0.375rem]" title={`${item.label}: ${item.value}`}>
            <div className="flex items-center justify-between gap-[0.75rem] text-[0.875rem]">
              <span className="truncate font-medium text-primary-text" title={item.label}>
                {item.label}
              </span>
              <span className="shrink-0 font-mono font-semibold tabular-nums text-primary-text">
                {item.value}
              </span>
            </div>
            <div className="h-[0.625rem] w-full overflow-hidden rounded-full bg-[var(--color-chart-track)]">
              <div
                className="h-full rounded-full transition-[width] duration-panel ease-standard"
                style={{ width: `${pct}%`, backgroundColor: item.color }}
              />
            </div>
          </div>
        );
      })}
    </div>
  );
}

export interface VerticalBarChartProps {
  items: ChartDatum[];
  ariaLabel: string;
}

/**
 * Clean vertical bar chart for compact categorical comparisons (e.g., policy triggers).
 */
export function VerticalBarChart({ items, ariaLabel }: VerticalBarChartProps) {
  if (items.length === 0) {
    return (
      <div className="flex min-h-[12rem] items-center justify-center rounded-[0.5rem] border border-dashed border-border-light bg-canvas px-[1rem] py-[2rem] text-center text-[0.875rem] text-secondary-text">
        No records available for this breakdown.
      </div>
    );
  }

  const maxVal = Math.max(...items.map((i) => i.value), 1);

  return (
    <div
      role="img"
      aria-label={ariaLabel}
      className="flex min-h-[12.5rem] items-end justify-around gap-[1rem] pt-[1rem]"
    >
      {items.map((item) => {
        const heightPct =
          item.value > 0 ? Math.max(10, Math.round((item.value / maxVal) * 100)) : 0;
        return (
          <div
            key={item.key}
            className="flex flex-1 flex-col items-center gap-[0.5rem]"
            title={`${item.label}: ${item.value}`}
          >
            <span className="font-mono text-[0.875rem] font-bold tabular-nums text-primary-text">
              {item.value}
            </span>
            <div className="flex h-[8rem] w-full max-w-[3.5rem] items-end overflow-hidden rounded-[0.375rem] bg-[var(--color-chart-track)] p-[0.125rem]">
              <div
                className="w-full rounded-[0.25rem] transition-[height] duration-panel ease-standard"
                style={{
                  height: `${heightPct}%`,
                  backgroundColor: item.color,
                }}
              />
            </div>
            <span className="text-center text-[0.8125rem] font-medium text-text-soft">
              {item.label}
            </span>
          </div>
        );
      })}
    </div>
  );
}

export interface OutcomeStackedCardProps {
  tasks: ChartDatum[];
  totalTasks: number;
  connectorsReal: number;
  connectorsSimulated: number;
}

/**
 * Segmented task outcome bar paired with truthful real vs simulated connector counts.
 */
export function OutcomeStackedCard({
  tasks,
  totalTasks,
  connectorsReal,
  connectorsSimulated,
}: OutcomeStackedCardProps) {
  const nonZero = tasks.filter((t) => t.value > 0);
  const sum = nonZero.reduce((acc, t) => acc + t.value, 0);
  const totalConnectors = connectorsReal + connectorsSimulated;

  return (
    <div className="flex h-full flex-col justify-between gap-[1.25rem]">
      <div className="space-y-[0.75rem]">
        <div className="flex items-center justify-between text-[0.875rem] font-medium text-text-soft">
          <span>{`Task outcomes (${totalTasks})`}</span>
        </div>

        {sum === 0 ? (
          <div className="rounded-[0.5rem] border border-dashed border-border-light bg-canvas px-[1rem] py-[1.25rem] text-center text-[0.875rem] text-secondary-text">
            No provisioning tasks recorded.
          </div>
        ) : (
          <div
            role="img"
            aria-label={`Provisioning task outcomes across ${totalTasks} tasks`}
            className="flex h-[1.5rem] w-full gap-[0.25rem] overflow-hidden rounded-[0.375rem] bg-sunken p-[0.125rem]"
          >
            {nonZero.map((t) => (
              <div
                key={t.key}
                title={`${t.label}: ${t.value}`}
                className="h-full rounded-[0.25rem]"
                style={{
                  width: `${(t.value / sum) * 100}%`,
                  backgroundColor: t.color,
                }}
              />
            ))}
          </div>
        )}

        <ul className="space-y-[0.5rem]">
          {tasks.map((t) => (
            <li
              key={t.key}
              className="flex items-center justify-between gap-[0.75rem] text-[0.875rem]"
            >
              <span className="flex items-center gap-[0.5rem]">
                <span
                  aria-hidden="true"
                  className="h-[0.625rem] w-[0.625rem] rounded-full"
                  style={{ backgroundColor: t.color }}
                />
                <span className="text-text-soft">{t.label}</span>
              </span>
              <span className="font-mono font-semibold tabular-nums text-primary-text">
                {t.value}
              </span>
            </li>
          ))}
        </ul>
      </div>

      <div className="space-y-[0.5rem] border-t border-border-light pt-[1rem]">
        <p className="text-[0.875rem] font-medium text-text-soft">
          {`Connector mode (${totalConnectors} connectors)`}
        </p>
        <div className="border-status-pending-dot/40 flex items-center justify-between gap-[0.5rem] rounded-[0.5rem] border bg-status-pending-bg px-[0.75rem] py-[0.5rem] text-[0.8125rem] font-semibold text-status-pending-text">
          <span>{`Simulated ${connectorsSimulated}`}</span>
          <span>{`Real ${connectorsReal}`}</span>
        </div>
        <p className="text-[0.8125rem] text-secondary-text">
          Simulated execution does not alter external GitHub, Discord, Email, or Slack accounts.
        </p>
      </div>
    </div>
  );
}
