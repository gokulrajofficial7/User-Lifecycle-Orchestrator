import { create } from 'zustand';

export type ToastVariant = 'info' | 'success' | 'warning' | 'error';

export interface ToastItem {
  id: string;
  title: string;
  description?: string;
  variant: ToastVariant;
}

interface ToastStore {
  toasts: ToastItem[];
  push: (toast: Omit<ToastItem, 'id'> & { durationMs?: number }) => string;
  dismiss: (id: string) => void;
  clear: () => void;
}

let toastCounter = 0;

/**
 * Zustand store for transient floating toast notifications.
 */
export const useToastStore = create<ToastStore>((set, get) => ({
  toasts: [],
  push: ({ durationMs = 4500, ...rest }) => {
    toastCounter += 1;
    const id = `toast-${toastCounter}`;
    set((state) => ({ toasts: [...state.toasts, { id, ...rest }] }));
    if (durationMs > 0) {
      setTimeout(() => {
        get().dismiss(id);
      }, durationMs);
    }
    return id;
  },
  dismiss: (id) => set((state) => ({ toasts: state.toasts.filter((t) => t.id !== id) })),
  clear: () => set({ toasts: [] }),
}));
