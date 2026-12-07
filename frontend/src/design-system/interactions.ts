import { useCallback, useEffect, useRef, useState } from 'react';
import type React from 'react';

/**
 * Returns true when the user prefers reduced motion.
 */
export function isReducedMotionPreferred(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return false;
  }
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/**
 * Returns true when the primary input mechanism is a fine pointer (mouse/trackpad).
 */
export function hasFinePointer(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return false;
  }
  return window.matchMedia('(pointer: fine)').matches;
}

export interface MagneticOffset {
  x: number;
  y: number;
}

/**
 * Subtle bounded magnetic pointer response for eligible primary CTAs.
 * Automatically disabled for touch devices, reduced-motion users, and disabled controls.
 */
export function useMagneticHover(enabled: boolean, maxOffsetPx = 4) {
  const [offset, setOffset] = useState<MagneticOffset>({ x: 0, y: 0 });
  const rafRef = useRef<number | null>(null);

  const reset = useCallback(() => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    setOffset({ x: 0, y: 0 });
  }, []);

  useEffect(() => {
    if (!enabled) {
      reset();
    }
    return () => {
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
      }
    };
  }, [enabled, reset]);

  const onPointerMove = useCallback(
    (event: React.PointerEvent<HTMLElement>) => {
      if (!enabled || isReducedMotionPreferred() || !hasFinePointer()) return;
      if (event.pointerType === 'touch') return;

      const target = event.currentTarget;
      const rect = target.getBoundingClientRect();
      if (rect.width === 0 || rect.height === 0) return;

      const relX = (event.clientX - rect.left) / rect.width - 0.5;
      const relY = (event.clientY - rect.top) / rect.height - 0.5;
      const nextX = Math.max(-maxOffsetPx, Math.min(maxOffsetPx, relX * maxOffsetPx * 2));
      const nextY = Math.max(-maxOffsetPx, Math.min(maxOffsetPx, relY * maxOffsetPx * 2));

      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
      }
      rafRef.current = requestAnimationFrame(() => {
        setOffset({ x: Number(nextX.toFixed(2)), y: Number(nextY.toFixed(2)) });
      });
    },
    [enabled, maxOffsetPx],
  );

  return {
    offset,
    handlers: {
      onPointerMove,
      onPointerLeave: reset,
      onBlur: reset,
    },
  };
}
