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
    <div className="grid min-h-screen bg-surface lg:grid-cols-12">
      {/* Left Hero Panel (Desktop) & Compact Top Brand Header (Mobile/Tablet) */}
      <section
        aria-label="Platform overview"
        className="relative flex flex-col justify-between overflow-hidden border-b border-border-light bg-canvas px-6 py-7 sm:px-10 sm:py-9 lg:col-span-6 lg:border-b-0 lg:border-r lg:px-14 lg:py-12 xl:col-span-7"
      >
        <div aria-hidden="true" className="dot-grid-masked pointer-events-none absolute inset-0" />

        <div className="relative z-10 mx-auto w-full max-w-[540px]">
          <Link
            to="/"
            className="inline-flex min-h-[24px] items-center rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal focus-visible:ring-offset-2"
          >
            <OrchestratorLogo size={28} />
          </Link>
        </div>

        <div className="relative z-10 mx-auto my-6 w-full max-w-[540px] space-y-4 lg:my-8 lg:space-y-6">
          <h1 className="font-serif text-[34px] font-normal leading-[1.08] tracking-[-0.02em] text-primary-text sm:text-[44px] lg:text-[52px]">
            Every identity. Accounted for.
          </h1>
          <p className="max-w-[48ch] text-[14px] leading-[22px] text-text-soft sm:text-[15px] lg:text-[16px] lg:leading-[25px]">
            Orchestrator turns HR changes into access changes. Joiners are provisioned, movers are
            re-scoped, leavers are revoked, and every step is written to a tamper-evident audit log.
          </p>
          <div className="hidden pt-2 lg:block">
            <OrchestratorNetworkDiagram compact showSubtitles={false} className="my-2 max-w-[440px]" />
          </div>
          <div className="flex flex-wrap items-center gap-2 pt-1 lg:hidden">
            {['GitHub', 'Discord', 'Email', 'Slack'].map((system) => (
              <span
                key={system}
                className="inline-flex items-center gap-1.5 rounded-full border border-border-light bg-surface px-2.5 py-1 text-xs font-medium text-text-soft"
              >
                <span className="h-1.5 w-1.5 rounded-full bg-accent-teal" aria-hidden="true" />
                {system}
              </span>
            ))}
          </div>
        </div>

        <p className="relative z-10 mx-auto hidden w-full max-w-[540px] text-[13px] text-secondary-text lg:block">
          Every access decision is recorded in a hash-chained audit log.
        </p>
      </section>

      {/* Right Sign-In Form Panel */}
      <main className="flex items-center justify-center bg-surface px-5 py-8 pb-[max(2rem,env(safe-area-inset-bottom))] sm:px-8 sm:py-12 lg:col-span-6 lg:px-12 xl:col-span-5">
        <div className="w-full max-w-[400px] space-y-6">
          <div className="space-y-1.5">
            <h2 className="text-[22px] font-semibold leading-[1.3] tracking-[-0.02em] text-primary-text sm:text-[24px]">
              Sign in
            </h2>
            <p className="text-sm text-text-soft">Use your work email to continue.</p>
          </div>

          {serverError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-sm border border-status-failed-dot/40 bg-status-failed-bg px-3.5 py-3 text-[13px] leading-[19px] text-status-failed-text"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{serverError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            <div className="space-y-1.5">
              <label
                htmlFor="login-email"
                className="block text-[13px] font-medium text-primary-text"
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
                  'h-11 w-full rounded-sm border bg-surface px-3.5 text-sm text-primary-text placeholder:text-secondary-text',
                  'hover:border-border-control focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                  'disabled:cursor-not-allowed disabled:opacity-50',
                  errors.email ? 'border-status-failed-dot' : 'border-border-medium',
                )}
                {...register('email')}
              />
              {errors.email && (
                <p id="login-email-error" role="alert" className="text-xs text-status-failed-text">
                  {errors.email.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="login-password"
                className="block text-[13px] font-medium text-primary-text"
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
                    'h-11 w-full rounded-sm border bg-surface pl-3.5 pr-11 text-sm text-primary-text placeholder:text-secondary-text',
                    'hover:border-border-control focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal',
                    'disabled:cursor-not-allowed disabled:opacity-50',
                    errors.password ? 'border-status-failed-dot' : 'border-border-medium',
                  )}
                  {...register('password')}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-1.5 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-sm text-secondary-text hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              </div>
              {errors.password && (
                <p id="login-password-error" role="alert" className="text-xs text-status-failed-text">
                  {errors.password.message}
                </p>
              )}
            </div>

            <label className="flex min-h-[24px] cursor-pointer items-center gap-2.5 py-1 text-[13px] text-primary-text">
              <input
                type="checkbox"
                disabled={isSubmitting}
                className="h-4 w-4 rounded border-border-control accent-accent-teal focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent-teal focus-visible:ring-offset-2"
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

          <div className="space-y-1.5 border-t border-border-light pt-4 text-[13px] leading-[19px] text-secondary-text">
            <p>Employees don&apos;t sign in here. Access is for HR admins and managers.</p>
            <p>Your session ends when you close this tab.</p>
          </div>
        </div>
      </main>
    </div>
  );
}
