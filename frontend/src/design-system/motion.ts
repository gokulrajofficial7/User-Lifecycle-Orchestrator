import type { Transition } from 'framer-motion';

/**
 * Crisp spring preset (stiffness 400, damping 30) for micro-interactions and toasts.
 */
export const SPRING_SNAPPY: Transition = {
  type: 'spring',
  stiffness: 400,
  damping: 30,
};

/**
 * Smooth spring preset (stiffness 260, damping 26) for drawers and modal surfaces.
 */
export const SPRING_SURFACE: Transition = {
  type: 'spring',
  stiffness: 260,
  damping: 26,
};

/**
 * Instant transition used when prefers-reduced-motion is enabled.
 */
export const REDUCED_TRANSITION: Transition = {
  duration: 0.01,
};
