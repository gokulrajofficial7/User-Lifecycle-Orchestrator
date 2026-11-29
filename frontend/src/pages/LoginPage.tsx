import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { AlertCircle, Shield } from 'lucide-react';
import { AuthApiError, loginWithCredentials } from '@/api/auth';
import { ConnectorMarks } from '@/components/auth/ConnectorMarks';
import { Button } from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

const loginSchema = z.object({
  email: z.string().trim().min(1, 'Work email is required.').email('Enter a valid email address.'),
  password: z.string().min(1, 'Password is required.'),
});

type LoginFormValues = z.infer<typeof loginSchema>;

interface LocationState {
  from?: { pathname?: string };
}

/**
 * Split-screen enterprise login page with real JWT authentication.
 */
export function LoginPage() {
  const status = useAuthStore((s) => s.status);
  const setSession = useAuthStore((s) => s.setSession);
  const navigate = useNavigate();
  const location = useLocation();
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: '',
      password: '',
    },
  });

  if (status === 'authenticated') {
    const destination = (location.state as LocationState | null)?.from?.pathname || '/dashboard';
    return <Navigate to={destination} replace />;
  }

  const onSubmit = async (values: LoginFormValues) => {
    setServerError(null);
    try {
      const response = await loginWithCredentials(values);
      setSession(response.accessToken, response.user);
      const destination = (location.state as LocationState | null)?.from?.pathname || '/dashboard';
      navigate(destination, { replace: true });
    } catch (error) {
      if (error instanceof AuthApiError) {
        if (error.fieldErrors) {
          for (const [field, message] of Object.entries(error.fieldErrors)) {
            if (field === 'email' || field === 'password') {
              setError(field, { type: 'server', message });
            }
          }
        }
        setServerError(error.message);
        return;
      }
      setServerError('Unexpected error while signing in.');
    }
  };

  return (
    <div className="grid min-h-screen bg-surface lg:grid-cols-2">
      {/* Left Hero Panel */}
      <section
        aria-label="Platform overview"
        className="relative hidden flex-col justify-between overflow-hidden border-r border-border-light bg-canvas p-12 lg:flex"
      >
        <div aria-hidden="true" className="dot-grid-masked pointer-events-none absolute inset-0" />
        <div className="relative z-10 flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-sm bg-ink text-surface shadow-xs">
            <Shield className="h-4 w-4" aria-hidden="true" />
          </div>
          <span className="text-[14px] font-semibold tracking-[-0.01em] text-primary-text">
            User Lifecycle Orchestrator
          </span>
        </div>

        <div className="relative z-10 max-w-lg space-y-6">
          <h1 className="font-serif text-[48px] font-normal leading-[1.06] tracking-[-0.02em] text-primary-text">
            Every identity. Accounted for.
          </h1>
          <p className="text-[14px] leading-[22px] text-secondary-text">
            Deterministic Joiner, Mover, and Leaver governance across your core engineering and
            communication systems — with tamper-evident audit trails and automated residue
            detection.
          </p>
          <ConnectorMarks />
        </div>

        <div className="relative z-10 flex items-center gap-4 border-t border-border-light pt-5 font-mono text-[11px] tabular-nums text-secondary-text">
          <span>HR_ADMIN &amp; MANAGER ACCESS</span>
          <span aria-hidden="true">·</span>
          <span>RFC 7807 VERIFIED AUTH</span>
        </div>
      </section>

      {/* Right Sign-In Form Panel */}
      <main className="flex items-center justify-center bg-surface px-6 py-12">
        <div className="w-full max-w-[360px] space-y-6">
          <div className="space-y-1.5">
            <div className="mb-4 flex items-center gap-2 lg:hidden">
              <div className="flex h-7 w-7 items-center justify-center rounded-sm bg-ink text-surface">
                <Shield className="h-4 w-4" aria-hidden="true" />
              </div>
              <span className="text-[13px] font-semibold text-primary-text">
                User Lifecycle Orchestrator
              </span>
            </div>
            <h2 className="text-[20px] font-semibold tracking-[-0.02em] text-primary-text">
              Sign in to ULO
            </h2>
            <p className="text-[13px] text-secondary-text">
              Enter your operator credentials to access lifecycle operations.
            </p>
          </div>

          {serverError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-sm border border-status-failed-dot/30 bg-status-failed-bg px-3.5 py-2.5 text-[12px] leading-[18px] text-status-failed-text"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{serverError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            <div className="space-y-1.5">
              <label
                htmlFor="login-email"
                className="block text-[12px] font-medium text-primary-text"
              >
                Work email
              </label>
              <input
                id="login-email"
                type="email"
                autoComplete="email"
                placeholder="operator@company.com"
                aria-invalid={Boolean(errors.email)}
                aria-describedby={errors.email ? 'login-email-error' : undefined}
                className={cn(
                  'h-9 w-full rounded-sm border bg-surface px-3 text-[13px] text-primary-text shadow-xs placeholder:text-secondary-text',
                  'focus:border-ink focus:outline-none focus:ring-2 focus:ring-ink/15',
                  errors.email ? 'border-status-failed-dot' : 'border-border-light',
                )}
                {...register('email')}
              />
              {errors.email && (
                <p id="login-email-error" className="text-[12px] text-status-failed-text">
                  {errors.email.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="login-password"
                className="block text-[12px] font-medium text-primary-text"
              >
                Password
              </label>
              <input
                id="login-password"
                type="password"
                autoComplete="current-password"
                placeholder="••••••••••••"
                aria-invalid={Boolean(errors.password)}
                aria-describedby={errors.password ? 'login-password-error' : undefined}
                className={cn(
                  'h-9 w-full rounded-sm border bg-surface px-3 text-[13px] text-primary-text shadow-xs placeholder:text-secondary-text',
                  'focus:border-ink focus:outline-none focus:ring-2 focus:ring-ink/15',
                  errors.password ? 'border-status-failed-dot' : 'border-border-light',
                )}
                {...register('password')}
              />
              {errors.password && (
                <p id="login-password-error" className="text-[12px] text-status-failed-text">
                  {errors.password.message}
                </p>
              )}
            </div>

            <Button
              type="submit"
              variant="primary"
              size="lg"
              isLoading={isSubmitting}
              className="w-full"
            >
              {isSubmitting ? 'Signing in...' : 'Sign in'}
            </Button>
          </form>
        </div>
      </main>
    </div>
  );
}
