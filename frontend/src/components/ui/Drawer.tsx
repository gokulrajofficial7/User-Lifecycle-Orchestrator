import React, { useEffect, useId, useRef } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion';
import { X } from 'lucide-react';
import { REDUCED_TRANSITION, SPRING_SURFACE } from '@/design-system/motion';

export interface DrawerProps {
  open: boolean;
  onClose: () => void;
  title: string;
  subtitle?: string;
  children: React.ReactNode;
  footer?: React.ReactNode;
}

/**
 * 520px slide-over detail drawer with Escape handling and spring motion.
 */
export function Drawer({ open, onClose, title, subtitle, children, footer }: DrawerProps) {
  const titleId = useId();
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;
  const shouldReduceMotion = useReducedMotion();

  useEffect(() => {
    if (!open) return;

    previousFocusRef.current = document.activeElement as HTMLElement | null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onCloseRef.current();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      const trigger = previousFocusRef.current;
      if (trigger && typeof trigger.focus === 'function') {
        requestAnimationFrame(() => trigger.focus());
      }
    };
  }, [open]);

  const transition = shouldReduceMotion ? REDUCED_TRANSITION : SPRING_SURFACE;

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-40 flex justify-end">
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={shouldReduceMotion ? REDUCED_TRANSITION : { duration: 0.18 }}
            onClick={onClose}
            className="bg-ink/25 fixed inset-0"
            aria-hidden="true"
          />
          <motion.aside
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            initial={shouldReduceMotion ? { opacity: 0 } : { x: '100%' }}
            animate={shouldReduceMotion ? { opacity: 1 } : { x: 0 }}
            exit={shouldReduceMotion ? { opacity: 0 } : { x: '100%' }}
            transition={transition}
            className="relative z-10 flex h-full w-drawer max-w-full flex-col border-l border-border-light bg-surface shadow-float"
          >
            <header className="flex items-start justify-between gap-4 border-b border-border-light px-5 py-4">
              <div className="min-w-0">
                <h2 id={titleId} className="truncate text-[1.125rem] font-bold text-primary-text">
                  {title}
                </h2>
                {subtitle && (
                  <p className="mt-[0.125rem] truncate text-[0.875rem] text-secondary-text">
                    {subtitle}
                  </p>
                )}
              </div>
              <button
                ref={closeButtonRef}
                type="button"
                onClick={onClose}
                aria-label="Close drawer"
                className="inline-flex h-[2.5rem] w-8 shrink-0 items-center justify-center rounded-sm text-secondary-text hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </header>

            <div className="flex-1 overflow-y-auto px-5 py-4">{children}</div>

            {footer && (
              <footer className="border-t border-border-light bg-canvas px-5 py-3">{footer}</footer>
            )}
          </motion.aside>
        </div>
      )}
    </AnimatePresence>
  );
}
