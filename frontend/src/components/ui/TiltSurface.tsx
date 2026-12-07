import React, { useCallback, useRef, useState } from 'react';
import { hasFinePointer, isReducedMotionPreferred } from '@/design-system/interactions';
import { cn } from '@/lib/cn';

export interface TiltSurfaceProps {
  children: React.ReactNode;
  maxTiltDeg?: number;
  disabled?: boolean;
  className?: string;
}

/**
 * Restrained 3D perspective tilt wrapper for visual hero and showcase surfaces.
 * Automatically disabled for touch pointers and prefers-reduced-motion users.
 */
export function TiltSurface({
  children,
  maxTiltDeg = 3,
  disabled = false,
  className,
}: TiltSurfaceProps) {
  const [tilt, setTilt] = useState({ rotateX: 0, rotateY: 0 });
  const rafRef = useRef<number | null>(null);

  const reset = useCallback(() => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    setTilt({ rotateX: 0, rotateY: 0 });
  }, []);

  const handlePointerMove = useCallback(
    (event: React.PointerEvent<HTMLDivElement>) => {
      if (disabled || isReducedMotionPreferred() || !hasFinePointer()) return;
      if (event.pointerType === 'touch') return;

      const rect = event.currentTarget.getBoundingClientRect();
      if (rect.width === 0 || rect.height === 0) return;

      const px = (event.clientX - rect.left) / rect.width - 0.5;
      const py = (event.clientY - rect.top) / rect.height - 0.5;

      const rotateY = Number((px * maxTiltDeg * 2).toFixed(2));
      const rotateX = Number((-py * maxTiltDeg * 2).toFixed(2));

      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
      }
      rafRef.current = requestAnimationFrame(() => {
        setTilt({ rotateX, rotateY });
      });
    },
    [disabled, maxTiltDeg],
  );

  const isTilted = tilt.rotateX !== 0 || tilt.rotateY !== 0;

  return (
    <div
      onPointerMove={handlePointerMove}
      onPointerLeave={reset}
      style={{
        transform: isTilted
          ? `perspective(960px) rotateX(${tilt.rotateX}deg) rotateY(${tilt.rotateY}deg)`
          : 'perspective(960px) rotateX(0deg) rotateY(0deg)',
        transition: isTilted
          ? 'transform 80ms cubic-bezier(0.2, 0, 0.38, 0.9)'
          : 'transform 220ms cubic-bezier(0.2, 0, 0.38, 0.9)',
      }}
      className={cn('will-change-transform', className)}
    >
      {children}
    </div>
  );
}
