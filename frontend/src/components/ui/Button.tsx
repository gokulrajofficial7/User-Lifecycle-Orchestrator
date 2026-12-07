import React, { useCallback, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { isReducedMotionPreferred, useMagneticHover } from '@/design-system/interactions';
import { cn } from '@/lib/cn';
import {
  BASE_BUTTON_CLASSES,
  SIZE_CLASSES,
  VARIANT_CLASSES,
  type ButtonSize,
  type ButtonVariant,
} from './buttonStyles';

export type { ButtonSize, ButtonVariant };

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  isLoading?: boolean;
  magnetic?: boolean;
  ripple?: boolean;
  leftIcon?: React.ReactNode;
  rightIcon?: React.ReactNode;
}

interface RippleWave {
  id: number;
  x: number;
  y: number;
  size: number;
}

/**
 * Primary action button component with accessible focus ring, optional magnetic hover,
 * contained click ripple, and loading state.
 */
export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  (
    {
      variant = 'primary',
      size = 'md',
      isLoading = false,
      magnetic = false,
      ripple = true,
      leftIcon,
      rightIcon,
      disabled,
      className,
      children,
      type = 'button',
      style,
      onPointerDown,
      onPointerMove,
      onPointerLeave,
      onBlur,
      ...props
    },
    ref,
  ) => {
    const isDisabled = Boolean(disabled || isLoading);
    const allowMagnetic = Boolean(magnetic && !isDisabled && variant !== 'danger');
    const allowRipple = Boolean(ripple && !isDisabled && variant !== 'ghost');
    const [ripples, setRipples] = useState<RippleWave[]>([]);
    const { offset, handlers } = useMagneticHover(allowMagnetic, 4);

    const handlePointerDown = useCallback(
      (event: React.PointerEvent<HTMLButtonElement>) => {
        onPointerDown?.(event);
        if (!allowRipple || isReducedMotionPreferred()) return;
        const rect = event.currentTarget.getBoundingClientRect();
        const waveSize = Math.max(rect.width, rect.height);
        const x = event.clientX ? event.clientX - rect.left : rect.width / 2;
        const y = event.clientY ? event.clientY - rect.top : rect.height / 2;
        const id = Date.now() + Math.random();
        setRipples((prev) => [...prev.slice(-2), { id, x, y, size: waveSize }]);
      },
      [allowRipple, onPointerDown],
    );

    const handlePointerMove = useCallback(
      (event: React.PointerEvent<HTMLButtonElement>) => {
        handlers.onPointerMove(event);
        onPointerMove?.(event);
      },
      [handlers, onPointerMove],
    );

    const handlePointerLeave = useCallback(
      (event: React.PointerEvent<HTMLButtonElement>) => {
        handlers.onPointerLeave();
        onPointerLeave?.(event);
      },
      [handlers, onPointerLeave],
    );

    const handleBlur = useCallback(
      (event: React.FocusEvent<HTMLButtonElement>) => {
        handlers.onBlur();
        onBlur?.(event);
      },
      [handlers, onBlur],
    );

    const magneticStyle =
      allowMagnetic && (offset.x !== 0 || offset.y !== 0)
        ? { ...style, transform: `translate3d(${offset.x}px, ${offset.y}px, 0)` }
        : style;

    return (
      <button
        ref={ref}
        type={type}
        disabled={isDisabled}
        aria-busy={isLoading || undefined}
        style={magneticStyle}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerLeave={handlePointerLeave}
        onBlur={handleBlur}
        className={cn(
          'relative overflow-hidden',
          BASE_BUTTON_CLASSES,
          'enabled:active:translate-y-0 enabled:active:scale-[0.985] enabled:active:duration-press disabled:pointer-events-none',
          VARIANT_CLASSES[variant],
          SIZE_CLASSES[size],
          className,
        )}
        {...props}
      >
        {ripples.map((wave) => (
          <span
            key={wave.id}
            aria-hidden="true"
            className="ulo-ripple"
            style={{
              left: wave.x,
              top: wave.y,
              width: wave.size,
              height: wave.size,
            }}
            onAnimationEnd={() => setRipples((prev) => prev.filter((item) => item.id !== wave.id))}
          />
        ))}
        {isLoading ? (
          <Loader2 className="relative z-10 h-3.5 w-3.5 animate-spin" aria-hidden="true" />
        ) : (
          leftIcon && (
            <span className="relative z-10 inline-flex shrink-0 items-center" aria-hidden="true">
              {leftIcon}
            </span>
          )
        )}
        <span className="relative z-10 inline-flex items-center gap-1.5">{children}</span>
        {!isLoading && rightIcon && (
          <span className="relative z-10 inline-flex shrink-0 items-center" aria-hidden="true">
            {rightIcon}
          </span>
        )}
      </button>
    );
  },
);

Button.displayName = 'Button';
