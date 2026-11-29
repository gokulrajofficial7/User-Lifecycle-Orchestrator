import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { AlertCircle, Eye, EyeOff } from 'lucide-react';
import { AuthApiError, loginWithCredentials } from '@/api/auth';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { OrchestratorNetworkDiagram } from '@/components/brand/OrchestratorNetworkDiagram';
import { Button } from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

const REMEMBERED_EMAIL_KEY = 'ulo_remembered_email';

const loginSchema = z.object({
  email: z.string().trim().min(1, 'Work email is required.').email('Enter a valid email address.'),
  password: z.string().min(1, 'Password is required.'),
  rememberEmail: z.boolean().optional(),
});

type LoginFormValues = z.infer<typeof loginSchema>;

interface LocationState {
  from?: { pathname?: string };
}

function getRememberedEmail(): string {
  try {
    return window.localStorage.getItem(REMEMBERED_EMAIL_KEY) ?? '';
  } catch {
    return '';
  }
}

/**
 * Split-screen enterprise login page matching 01-login.png with real JWT authentication.
 */
export function LoginPage() {
  const status = useAuthStore((s) => s.status);
  const setSession = useAuthStore((s) => s.setSession);
  const navigate = useNavigate();
  const location = useLocation();
  const [serverError, setServerError] = useState<string | null>(null);
  const [showPassword, setShowPassword] = useState(false);

  const initialEmail = getRememberedEmail();

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: initialEmail,
      password: '',
      rememberEmail: Boolean(initialEmail),
    },
  });

  if (status === 'authenticated') {
    const destination = (location.state as LocationState | null)?.from?.pathname || '/dashboard';
    return <Navigate to={destination} replace />;
  }

  const onSubmit = async (values: LoginFormValues) => {
    setServerError(null);
    try {
      const response = await loginWithCredentials({
        email: values.email,
        password: values.password,
      });
      try {
        if (values.rememberEmail) {
          window.localStorage.setItem(REMEMBERED_EMAIL_KEY, values.email.trim());
        } else {
          window.localStorage.removeItem(REMEMBERED_EMAIL_KEY);
        }
      } catch {
        // Ignore storage restrictions
      }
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

        <div className="relative z-10">
          <Link
            to="/"
            className="inline-flex rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
          >
            <OrchestratorLogo size={28} />
          </Link>
        </div>

        <div className="relative z-10 max-w-lg space-y-6">
          <h1 className="font-serif text-[48px] font-normal leading-[1.06] tracking-[-0.02em] text-primary-text">
            Every identity. Accounted for.
          </h1>
          <p className="text-[14px] leading-[22px] text-secondary-text">
            Orchestrator turns HR changes into access changes. Joiners are provisioned, movers are
            re-scoped, leavers are revoked, and every step is written to a tamper-evident audit log.
          </p>
          <OrchestratorNetworkDiagram compact showSubtitles={false} className="my-2" />
        </div>

        <p className="relative z-10 text-[12px] text-secondary-text">
          Every access decision is recorded in a hash-chained audit log.
        </p>
      </section>

      {/* Right Sign-In Form Panel */}
      <main className="flex items-center justify-center bg-surface px-6 py-12">
        <div className="w-full max-w-[360px] space-y-6">
          <div className="space-y-1.5">
            <div className="mb-5 lg:hidden">
              <Link
                to="/"
                className="inline-flex rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
              >
                <OrchestratorLogo size={26} />
              </Link>
            </div>
            <h2 className="text-[22px] font-semibold tracking-[-0.02em] text-primary-text">
              Sign in
            </h2>
            <p className="text-[13px] text-secondary-text">Use your work email to continue.</p>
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
                disabled={isSubmitting}
                placeholder="name@company.com"
                aria-invalid={Boolean(errors.email)}
                aria-describedby={errors.email ? 'login-email-error' : undefined}
                className={cn(
                  'h-9 w-full rounded-sm border bg-surface px-3 text-[13px] text-primary-text placeholder:text-secondary-text',
                  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-status-syncing-text',
                  'disabled:cursor-not-allowed disabled:opacity-50',
                  errors.email ? 'border-status-failed-dot' : 'border-border-medium',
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
              <div className="relative">
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  disabled={isSubmitting}
                  placeholder="Enter your password"
                  aria-invalid={Boolean(errors.password)}
                  aria-describedby={errors.password ? 'login-password-error' : undefined}
                  className={cn(
                    'h-9 w-full rounded-sm border bg-surface pl-3 pr-9 text-[13px] text-primary-text placeholder:text-secondary-text',
                    'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-status-syncing-text',
                    'disabled:cursor-not-allowed disabled:opacity-50',
                    errors.password ? 'border-status-failed-dot' : 'border-border-medium',
                  )}
                  {...register('password')}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-2 top-1/2 -translate-y-1/2 rounded-sm p-1 text-secondary-text hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              </div>
              {errors.password && (
                <p id="login-password-error" className="text-[12px] text-status-failed-text">
                  {errors.password.message}
                </p>
              )}
            </div>

            <label className="flex cursor-pointer items-center gap-2 text-[12px] text-primary-text">
              <input
                type="checkbox"
                disabled={isSubmitting}
                className="h-3.5 w-3.5 rounded border-border-medium accent-status-syncing-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
                {...register('rememberEmail')}
              />
              <span>Remember my email</span>
            </label>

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

          <div className="space-y-1.5 border-t border-border-light pt-4 text-[12px] leading-[18px] text-secondary-text">
            <p>
              Employees don&apos;t sign in here. Access is for HR admins and managers.
            </p>
            <p>Your session ends when you close this tab.</p>
          </div>
        </div>
      </main>
    </div>
  );
}
