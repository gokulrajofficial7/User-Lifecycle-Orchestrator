import { Contrast } from 'lucide-react';
import { useUiPreferences, type TextScale } from '@/hooks/useUiPreferences';
import { cn } from '@/lib/cn';

const IS_TEST_ENV =
  import.meta.env.DEV ||
  import.meta.env.MODE === 'test' ||
  import.meta.env.VITE_APP_ENV !== 'production';

export interface UtilityBarProps {
  showEnvBanner?: boolean;
  alignContainer?: boolean;
}

const SCALE_OPTIONS: { value: TextScale; label: string; ariaLabel: string }[] = [
  { value: 'sm', label: 'A-', ariaLabel: 'Decrease text size' },
  { value: 'md', label: 'A', ariaLabel: 'Default text size' },
  { value: 'lg', label: 'A+', ariaLabel: 'Increase text size' },
];

/**
 * Top enterprise utility bar (3.125rem min-height), 1px divider, 0.25rem teal accent stripe,
 * and honest simulated-mode environment banner (2.0625rem).
 */
export function UtilityBar({ showEnvBanner = true, alignContainer = false }: UtilityBarProps) {
  const { textScale, setTextScale, highContrast, toggleHighContrast } = useUiPreferences();

  return (
    <div className="shrink-0">
      <div className="bg-teal-deep text-white">
        <div
          className={cn(
            'flex min-h-[3.125rem] flex-wrap items-center justify-between gap-x-[1.5rem] gap-y-[0.5rem] py-[0.375rem] text-[0.8125rem] font-semibold',
            alignContainer ? 'container-public' : 'px-[1.5rem] lg:px-[2rem]',
          )}
        >
          <span className="truncate">
            Orchestrator <span className="mx-[0.5rem] text-white/40">|</span> User lifecycle console
            for HR admins and managers
          </span>

          <div className="flex shrink-0 flex-wrap items-center gap-[1.5rem]">
            <div className="flex items-center gap-[0.625rem]" role="group" aria-label="Text size">
              <span className="text-[0.8125rem] font-medium text-white/90">Text size</span>
              <div className="inline-flex h-[2rem] items-center rounded-[0.375rem] border border-white/35 bg-white/5 p-[0.0625rem]">
                {SCALE_OPTIONS.map((opt) => (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => setTextScale(opt.value)}
                    aria-label={opt.ariaLabel}
                    aria-pressed={textScale === opt.value}
                    className={cn(
                      'inline-flex h-[1.875rem] min-w-[1.875rem] items-center justify-center rounded-[0.25rem] px-[0.375rem] text-[0.8125rem] font-semibold transition-colors',
                      'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white',
                      textScale === opt.value
                        ? 'bg-surface text-teal-deep'
                        : 'text-white hover:bg-white/15',
                    )}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>

            <button
              type="button"
              onClick={toggleHighContrast}
              aria-pressed={highContrast}
              aria-label={
                highContrast
                  ? 'High contrast mode enabled. Activate to switch to normal contrast.'
                  : 'High contrast mode disabled. Activate to enable high contrast.'
              }
              className={cn(
                'inline-flex h-[2rem] items-center gap-[0.5rem] rounded-[0.375rem] border px-[0.875rem] text-[0.8125rem] font-semibold transition-colors',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white',
                highContrast
                  ? 'border-white bg-surface text-teal-deep'
                  : 'border-white/40 text-white hover:bg-white/15',
              )}
            >
              <Contrast className="h-[0.9375rem] w-[0.9375rem]" aria-hidden="true" />
              <span>{highContrast ? 'Contrast: High' : 'Contrast'}</span>
            </button>
          </div>
        </div>
      </div>

      <div className="h-[1px] w-full bg-[#2F6B66]" aria-hidden="true" />
      <div className="h-[0.25rem] w-full bg-accent-teal" aria-hidden="true" />

      {showEnvBanner && IS_TEST_ENV && (
        <div
          role="status"
          className="ulo-env-banner flex min-h-[2.0625rem] items-center justify-center border-b border-[#FCD34D] bg-[#FEF3C7] px-[1rem] py-[0.25rem] text-center text-[0.8125rem] font-medium tracking-[0.01em] text-[#4A5259]"
        >
          TechNova Workspace&nbsp;&nbsp;&bull;&nbsp;&nbsp;Identity Lifecycle Management
        </div>
      )}
    </div>
  );
}
