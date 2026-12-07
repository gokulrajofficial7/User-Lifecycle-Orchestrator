import { AnimatePresence, motion, useReducedMotion } from 'framer-motion';
import { AlertCircle, CheckCircle2, Info, X, AlertTriangle } from 'lucide-react';
import { cn } from '@/lib/cn';
import { REDUCED_TRANSITION, SPRING_SNAPPY } from '@/design-system/motion';
import { useToastStore, type ToastVariant } from './toastStore';

const VARIANT_ICON = {
  info: Info,
  success: CheckCircle2,
  warning: AlertTriangle,
  error: AlertCircle,
} as const;

const VARIANT_ICON_COLOR: Record<ToastVariant, string> = {
  info: 'text-ink',
  success: 'text-status-provisioned-text',
  warning: 'text-status-pending-text',
  error: 'text-status-failed-text',
};

/**
 * Floating glass toast notification stack.
 */
export function ToastContainer() {
  const toasts = useToastStore((s) => s.toasts);
  const dismiss = useToastStore((s) => s.dismiss);
  const shouldReduceMotion = useReducedMotion();

  const transition = shouldReduceMotion ? REDUCED_TRANSITION : SPRING_SNAPPY;

  return (
    <div
      aria-live="polite"
      aria-label="Notifications"
      className="pointer-events-none fixed bottom-4 right-4 z-50 flex w-full max-w-sm flex-col gap-2"
    >
      <AnimatePresence>
        {toasts.map((toast) => {
          const Icon = VARIANT_ICON[toast.variant];
          return (
            <motion.div
              key={toast.id}
              role="status"
              initial={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, y: 12, scale: 0.96 }}
              animate={shouldReduceMotion ? { opacity: 1 } : { opacity: 1, y: 0, scale: 1 }}
              exit={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, y: 8, scale: 0.96 }}
              transition={transition}
              className="glass pointer-events-auto flex items-start gap-3 rounded-md p-3.5 shadow-float"
            >
              <Icon
                className={cn('mt-0.5 h-4 w-4 shrink-0', VARIANT_ICON_COLOR[toast.variant])}
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="text-[0.8125rem] font-medium text-primary-text">{toast.title}</p>
                {toast.description && (
                  <p className="mt-0.5 text-[0.8125rem] leading-[18px] text-secondary-text">
                    {toast.description}
                  </p>
                )}
              </div>
              <button
                type="button"
                onClick={() => dismiss(toast.id)}
                aria-label="Dismiss notification"
                className="inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-sm text-secondary-text hover:bg-canvas hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              >
                <X className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </motion.div>
          );
        })}
      </AnimatePresence>
    </div>
  );
}
