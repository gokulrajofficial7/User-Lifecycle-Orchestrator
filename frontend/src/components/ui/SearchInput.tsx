import React from 'react';
import { Search, X } from 'lucide-react';
import { cn } from '@/lib/cn';

export interface SearchInputProps extends Omit<
  React.InputHTMLAttributes<HTMLInputElement>,
  'onChange' | 'value'
> {
  value: string;
  onChange: (value: string) => void;
  shortcutHint?: string;
  onClear?: () => void;
}

/**
 * Accessible search input with clear button and optional keyboard shortcut hint.
 */
export const SearchInput = React.forwardRef<HTMLInputElement, SearchInputProps>(
  (
    {
      value,
      onChange,
      placeholder = 'Search...',
      shortcutHint,
      onClear,
      className,
      onKeyDown,
      'aria-label': ariaLabel = 'Search',
      ...props
    },
    ref,
  ) => {
    const handleClear = () => {
      onChange('');
      onClear?.();
    };

    const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
      if (event.key === 'Escape' && value) {
        event.preventDefault();
        handleClear();
      }
      onKeyDown?.(event);
    };

    return (
      <div className={cn('relative flex items-center', className)}>
        <Search
          className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-secondary-text"
          aria-hidden="true"
        />
        <input
          ref={ref}
          type="search"
          value={value}
          onChange={(e) => onChange(e.target.value)}
          onKeyDown={handleKeyDown}
          placeholder={placeholder}
          aria-label={ariaLabel}
          className={cn(
            'h-8 w-full rounded-sm border border-border-light bg-surface pl-8 pr-8 text-[13px] text-primary-text shadow-xs placeholder:text-secondary-text',
            'transition-colors focus:border-ink focus:outline-none focus:ring-2 focus:ring-ink/15',
            '[&::-webkit-search-cancel-button]:hidden',
          )}
          {...props}
        />
        {value ? (
          <button
            type="button"
            onClick={handleClear}
            aria-label="Clear search"
            className="absolute right-2 inline-flex h-5 w-5 items-center justify-center rounded-sm text-secondary-text hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          >
            <X className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        ) : (
          shortcutHint && (
            <kbd className="pointer-events-none absolute right-2 rounded border border-border-light bg-canvas px-1.5 py-0.5 font-mono text-[10px] font-medium text-secondary-text">
              {shortcutHint}
            </kbd>
          )
        )}
      </div>
    );
  },
);

SearchInput.displayName = 'SearchInput';
