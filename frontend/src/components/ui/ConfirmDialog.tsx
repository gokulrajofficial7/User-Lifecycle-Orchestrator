import { useEffect, useId, useRef, type ReactNode } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion';
import { AlertTriangle } from 'lucide-react';
import { Button } from './Button';
import { REDUCED_TRANSITION, SPRING_SNAPPY } from '@/design-system/motion';

export interface ConfirmDialogProps {
  open: boolean;
  onClose: () => void;
  onConfirm: () => void;
  title: string;
  description: string;
  confirmLabel?: string;
  cancelLabel?: string;
  variant?: 'primary' | 'danger';
  isLoading?: boolean;
  children?: ReactNode;
}

/**
 * Accessible confirmation modal dialog with Escape-to-cancel and reduced-motion support.
 */
export function ConfirmDialog({
  open,
  onClose,
  onConfirm,
  title,
  description,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  variant = 'primary',
  isLoading = false,
  children,
}: ConfirmDialogProps) {
  const titleId = useId();
  const descriptionId = useId();
  const cancelRef = useRef<HTMLButtonElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);
  const onCloseRef = useRef(onClose);
  const isLoadingRef = useRef(isLoading);
  onCloseRef.current = onClose;
  isLoadingRef.current = isLoading;
  const shouldReduceMotion = useReducedMotion();

  useEffect(() => {
    if (!open) return;

    previousFocusRef.current = document.activeElement as HTMLElement | null;
    cancelRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !isLoadingRef.current) {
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

  const transition = shouldReduceMotion ? REDUCED_TRANSITION : SPRING_SNAPPY;

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={shouldReduceMotion ? REDUCED_TRANSITION : { duration: 0.15 }}
            onClick={() => !isLoading && onClose()}
            className="bg-ink/30 fixed inset-0 backdrop-blur-[1px]"
            aria-hidden="true"
          />
          <motion.div
            role="alertdialog"
            aria-modal="true"
            aria-labelledby={titleId}
            aria-describedby={descriptionId}
            initial={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, scale: 0.96, y: 8 }}
            animate={shouldReduceMotion ? { opacity: 1 } : { opacity: 1, scale: 1, y: 0 }}
            exit={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, scale: 0.96, y: 8 }}
            transition={transition}
            className="relative z-10 w-full max-w-md rounded-md border border-border-light bg-surface p-5 shadow-float"
          >
            <div className="flex items-start gap-3">
              {variant === 'danger' && (
                <div
                  className="flex h-[2.5rem] w-8 shrink-0 items-center justify-center rounded-sm bg-status-failed-bg text-status-failed-text"
                  aria-hidden="true"
                >
                  <AlertTriangle className="h-4 w-4" />
                </div>
              )}
              <div className="min-w-0 flex-1">
                <h2 id={titleId} className="text-[0.875rem] font-semibold text-primary-text">
                  {title}
                </h2>
                <p
                  id={descriptionId}
                  className="mt-1.5 text-[0.8125rem] leading-[19px] text-secondary-text"
                >
                  {description}
                </p>
                {children && <div className="mt-3">{children}</div>}
              </div>
            </div>
            <div className="mt-5 flex items-center justify-end gap-2">
              <Button ref={cancelRef} variant="secondary" onClick={onClose} disabled={isLoading}>
                {cancelLabel}
              </Button>
              <Button variant={variant} onClick={onConfirm} isLoading={isLoading}>
                {confirmLabel}
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
