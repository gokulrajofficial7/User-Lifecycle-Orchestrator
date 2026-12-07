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
          className="pointer-events-none absolute left-[0.875rem] h-[1.125rem] w-[1.125rem] text-secondary-text"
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
            'h-[3rem] w-full rounded-[0.5rem] border border-border-medium bg-surface pl-[2.5rem] pr-[2.5rem] text-[0.9375rem] text-primary-text shadow-xs placeholder:text-secondary-text',
            'transition-[border-color,box-shadow] duration-fast ease-standard focus:border-accent-teal focus:outline-none focus:ring-[3px] focus:ring-teal-soft',
            '[&::-webkit-search-cancel-button]:hidden',
          )}
          {...props}
        />
        {value ? (
          <button
            type="button"
            onClick={handleClear}
            aria-label="Clear search"
            className="absolute right-2 inline-flex h-5 w-5 items-center justify-center rounded-sm text-secondary-text transition-colors duration-fast ease-standard hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal"
          >
            <X className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        ) : (
          shortcutHint && (
            <kbd className="pointer-events-none absolute right-[0.625rem] rounded border border-border-light bg-canvas px-[0.375rem] py-[0.125rem] font-mono text-[0.8125rem] font-medium text-secondary-text">
              {shortcutHint}
            </kbd>
          )
        )}
      </div>
    );
  },
);

SearchInput.displayName = 'SearchInput';
