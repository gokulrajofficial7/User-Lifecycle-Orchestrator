import { cn } from '@/lib/cn';

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger';
export type ButtonSize = 'sm' | 'md' | 'lg';

export const VARIANT_CLASSES: Record<ButtonVariant, string> = {
  primary:
    'bg-accent-teal text-white hover:bg-teal-hover shadow-xs border border-accent-teal enabled:hover:-translate-y-px enabled:hover:shadow-sm disabled:opacity-50',
  secondary:
    'bg-surface text-primary-text hover:bg-canvas border border-border-medium shadow-xs enabled:hover:-translate-y-px enabled:hover:border-primary-text/40 enabled:hover:shadow-sm disabled:opacity-50',
  ghost:
    'bg-transparent text-text-soft hover:text-primary-text hover:bg-canvas border border-transparent disabled:opacity-50',
  danger:
    'bg-[#B91C1C] text-white hover:bg-[#991B1B] border border-[#B91C1C] shadow-xs enabled:hover:-translate-y-px enabled:hover:shadow-sm disabled:opacity-50',
};

const LINK_VARIANT_CLASSES: Record<ButtonVariant, string> = {
  primary:
    'bg-accent-teal text-white hover:bg-teal-hover shadow-xs border border-accent-teal hover:-translate-y-px hover:shadow-sm active:translate-y-0 active:scale-[0.985] active:duration-press',
  secondary:
    'bg-surface text-primary-text hover:bg-canvas border border-border-medium shadow-xs hover:-translate-y-px hover:border-primary-text/40 hover:shadow-sm active:translate-y-0 active:scale-[0.985] active:duration-press',
  ghost:
    'bg-transparent text-text-soft hover:text-primary-text hover:bg-canvas border border-transparent active:scale-[0.985] active:duration-press',
  danger:
    'bg-[#B91C1C] text-white hover:bg-[#991B1B] border border-[#B91C1C] shadow-xs hover:-translate-y-px hover:shadow-sm active:translate-y-0 active:scale-[0.985] active:duration-press',
};

export const SIZE_CLASSES: Record<ButtonSize, string> = {
  sm: 'h-[2.5rem] px-[1rem] text-[0.875rem] gap-[0.375rem] rounded-[0.5rem]',
  md: 'h-[3rem] px-[1.125rem] text-[0.9375rem] gap-[0.5rem] rounded-[0.5rem]',
  lg: 'h-[3.375rem] px-[1.375rem] text-[0.9375rem] gap-[0.5rem] rounded-[0.5rem]',
};

export const BASE_BUTTON_CLASSES =
  'inline-flex items-center justify-center font-semibold transition-[color,background-color,border-color,box-shadow,transform] duration-fast ease-standard focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft select-none whitespace-nowrap';

/**
 * Returns Button styling classes for anchor/Link elements without nesting a button inside a link.
 */
export function buttonLinkClasses(
  variant: ButtonVariant = 'primary',
  size: ButtonSize = 'md',
  className?: string,
): string {
  return cn(BASE_BUTTON_CLASSES, LINK_VARIANT_CLASSES[variant], SIZE_CLASSES[size], className);
}
