import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import {
  AlertCircle,
  Clock,
  Eye,
  EyeOff,
  Lock,
  ShieldCheck,
  Unplug,
  UserCheck,
} from 'lucide-react';
import { AuthApiError, loginWithCredentials } from '@/api/auth';
import { ForgotPasswordFlow } from '@/components/auth/ForgotPasswordFlow';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { OrchestratorNetworkDiagram } from '@/components/brand/OrchestratorNetworkDiagram';
import { UtilityBar } from '@/components/layout/UtilityBar';
import { Button, TiltSurface } from '@/components/ui';
import { cn } from '@/lib/cn';
import { getDefaultHomeRoute, useAuthStore } from '@/stores/authStore';

const loginSchema = z.object({
  email: z.string().trim().min(1, 'Work email is required.').email('Enter a valid email address.'),
  password: z.string().min(1, 'Password is required.'),
});

type LoginFormValues = z.infer<typeof loginSchema>;

interface LocationState {
  from?: { pathname?: string };
}

type ErrorKind = 'credentials' | 'rate_limit' | 'unreachable' | 'generic';

interface LoginErrorState {
  kind: ErrorKind;
  title: string;
  detail: string;
}

/**
 * Full-viewport fluid split-screen enterprise login page with real JWT authentication
 * and distinct 401 / 429 / unreachable feedback states.
 */
export function LoginPage() {
  const status = useAuthStore((s) => s.status);
  const user = useAuthStore((s) => s.user);
  const logoutNonce = useAuthStore((s) => s.logoutNonce);
  const setSession = useAuthStore((s) => s.setSession);
  const navigate = useNavigate();
  const location = useLocation();
  const formRef = useRef<HTMLFormElement>(null);
  const [serverError, setServerError] = useState<LoginErrorState | null>(null);
  const [rateLimitSeconds, setRateLimitSeconds] = useState(0);
  const [showPassword, setShowPassword] = useState(false);
  const [recoveryOpen, setRecoveryOpen] = useState(false);

  const {
    register,
    handleSubmit,
    setError,
    getValues,
    setValue,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: '',
      password: '',
    },
  });

  useEffect(() => {
    try {
      window.localStorage.removeItem('ulo_remembered_email');
    } catch {
      // Ignore storage access errors
    }
    if (status !== 'authenticated') {
      reset({ email: '', password: '' });
      formRef.current?.reset();
      setShowPassword(false);
      setServerError(null);
      setRecoveryOpen(false);
    }
  }, [logoutNonce, status, reset]);

  useEffect(() => {
    if (rateLimitSeconds <= 0) return;
    const timer = window.setInterval(() => {
      setRateLimitSeconds((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [rateLimitSeconds]);

  if (status === 'authenticated') {
    const rawFrom = (location.state as LocationState | null)?.from?.pathname;
    const fallback = getDefaultHomeRoute(user?.role);
    const destination =
      rawFrom &&
      ((user?.role === 'EMPLOYEE' && rawFrom.startsWith('/employee')) ||
        (user?.role !== 'EMPLOYEE' && !rawFrom.startsWith('/employee')))
        ? rawFrom
        : fallback;
    return <Navigate to={destination} replace />;
  }

  const onSubmit = async (values: LoginFormValues) => {
    if (isSubmitting || rateLimitSeconds > 0) return;
    setServerError(null);

    try {
      const response = await loginWithCredentials({
        email: values.email,
        password: values.password,
      });
      setSession(response.accessToken, response.user);
      reset({ email: '', password: '' });
      formRef.current?.reset();
      const rawFrom = (location.state as LocationState | null)?.from?.pathname;
      const fallback = getDefaultHomeRoute(response.user.role);
      const destination =
        rawFrom &&
        ((response.user.role === 'EMPLOYEE' && rawFrom.startsWith('/employee')) ||
          (response.user.role !== 'EMPLOYEE' && !rawFrom.startsWith('/employee')))
          ? rawFrom
          : fallback;
      navigate(destination, { replace: true });
    } catch (error) {
      setValue('password', '');
      if (error instanceof AuthApiError) {
        if (error.fieldErrors) {
          for (const [field, message] of Object.entries(error.fieldErrors)) {
            if (field === 'email' || field === 'password') {
              setError(field, { type: 'server', message });
            }
          }
        }
        if (
          error.status === 0 ||
          error.status === 502 ||
          error.status === 503 ||
          error.status === 504
        ) {
          setServerError({
            kind: 'unreachable',
            title: 'Cannot reach the server',
            detail: 'Check that the backend is running, then try again.',
          });
        } else if (error.status >= 500) {
          setServerError({
            kind: 'generic',
            title: 'Server error',
            detail: error.message || 'An internal server error occurred. Please try again.',
          });
        } else if (error.status === 429) {
          setRateLimitSeconds(60);
          setServerError({
            kind: 'rate_limit',
            title: 'Too many sign-in attempts',
            detail: 'Wait 60 seconds, then try again.',
          });
        } else if (error.status === 401) {
          setServerError({
            kind: 'credentials',
            title: 'Invalid credentials',
            detail: 'Check your email and password and try again.',
          });
        } else {
          setServerError({
            kind: 'generic',
            title: 'Sign-in failed',
            detail: error.message,
          });
        }
        return;
      }
      setServerError({
        kind: 'generic',
        title: 'Sign-in failed',
        detail: 'Unexpected error while signing in.',
      });
    }
  };

  const isRateLimited = rateLimitSeconds > 0;
  const hasCredentialError = serverError?.kind === 'credentials';

  return (
    <div className="flex min-h-[100svh] min-h-screen flex-col bg-canvas text-primary-text">
      <UtilityBar alignContainer />

      <div className="grid flex-1 lg:grid-cols-12">
        {/* Left Hero Panel */}
        <section
          aria-label="Platform overview"
          className="relative flex flex-col justify-between overflow-hidden border-b border-border-light bg-sunken px-[clamp(1.5rem,5vw,5rem)] py-[2.5rem] lg:col-span-6 lg:border-b-0 lg:border-r lg:py-[3rem]"
        >
          <div
            aria-hidden="true"
            className="dot-grid-masked pointer-events-none absolute inset-0"
          />

          <div className="relative z-10 w-full">
            <Link
              to="/"
              className="inline-flex items-center rounded-[0.5rem] focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
            >
              <OrchestratorLogo size={48} />
            </Link>
          </div>

          <div className="relative z-10 my-[2rem] w-full space-y-[1.25rem]">
            <h1 className="text-[2.25rem] font-bold leading-[1.04] tracking-[-0.02em] text-primary-text sm:text-[2.75rem] lg:text-[3.25rem]">
              Every identity.
              <br />
              Accounted for.
            </h1>
            <p className="max-w-[34rem] text-[1.0625rem] leading-[1.55] text-text-soft lg:text-[1.125rem]">
              Orchestrator turns HR changes into access changes. Joiners are provisioned, movers are
              re-scoped, leavers are revoked, and every step is written to a tamper-evident audit
              log.
            </p>
            <div className="hidden pt-[0.5rem] lg:block">
              <TiltSurface maxTiltDeg={2.5} className="w-full max-w-[34rem]">
                <OrchestratorNetworkDiagram compact showSubtitles={false} />
              </TiltSurface>
            </div>
          </div>

          <ul className="relative z-10 hidden space-y-[0.5rem] text-[0.9375rem] text-text-soft lg:block">
            <li className="flex items-center gap-[0.625rem]">
              <ShieldCheck
                className="h-[1.125rem] w-[1.125rem] text-accent-teal"
                aria-hidden="true"
              />
              <span>Every access decision is recorded in a SHA-256 hash-chained audit log.</span>
            </li>
            <li className="flex items-center gap-[0.625rem]">
              <UserCheck
                className="h-[1.125rem] w-[1.125rem] text-accent-teal"
                aria-hidden="true"
              />
              <span>Role-separated workspace for HR admins, managers, and employees.</span>
            </li>
          </ul>
        </section>

        {/* Right Sign-In Card Panel */}
        <main className="flex items-center justify-center bg-canvas px-[1.5rem] py-[2.5rem] pb-[max(2rem,env(safe-area-inset-bottom))] lg:col-span-6 lg:px-[3rem]">
          <div className="w-full max-w-[36rem] rounded-[0.75rem] border border-border-light bg-surface p-[2rem] shadow-md sm:p-[2.5rem]">
            {recoveryOpen ? (
              <ForgotPasswordFlow
                initialEmail={getValues('email')}
                onBackToLogin={(updatedEmail) => {
                  setRecoveryOpen(false);
                  if (updatedEmail) {
                    setValue('email', updatedEmail);
                  }
                }}
              />
            ) : (
              <>
                <div className="space-y-[0.375rem]">
                  <h2 className="text-[2rem] font-bold leading-[1.2] tracking-[-0.02em] text-primary-text">
                    Sign in
                  </h2>
                  <p className="text-[0.9375rem] text-text-soft">
                    Use your work email to continue.
                  </p>
                </div>

                {serverError && (
                  <div
                    role="alert"
                    className={cn(
                      'mt-[1.25rem] flex items-start gap-[0.75rem] rounded-[0.5rem] border px-[1rem] py-[0.875rem] text-[0.9375rem]',
                      serverError.kind === 'rate_limit'
                        ? 'border-status-pending-dot/50 bg-status-pending-bg text-status-pending-text'
                        : 'border-status-failed-dot/40 bg-status-failed-bg text-status-failed-text',
                    )}
                  >
                    {serverError.kind === 'rate_limit' ? (
                      <Clock
                        className="mt-[0.125rem] h-[1.125rem] w-[1.125rem] shrink-0"
                        aria-hidden="true"
                      />
                    ) : serverError.kind === 'unreachable' ? (
                      <Unplug
                        className="mt-[0.125rem] h-[1.125rem] w-[1.125rem] shrink-0"
                        aria-hidden="true"
                      />
                    ) : (
                      <AlertCircle
                        className="mt-[0.125rem] h-[1.125rem] w-[1.125rem] shrink-0"
                        aria-hidden="true"
                      />
                    )}
                    <div className="min-w-0">
                      <p className="font-semibold">{serverError.title}</p>
                      <p className="text-[0.8125rem] opacity-90">
                        {serverError.kind === 'rate_limit' && isRateLimited
                          ? `Wait ${rateLimitSeconds} seconds, then try again.`
                          : serverError.detail}
                      </p>
                    </div>
                  </div>
                )}

                <form
                  ref={formRef}
                  key={logoutNonce}
                  autoComplete="off"
                  onSubmit={handleSubmit(onSubmit)}
                  noValidate
                  className="mt-[1.5rem] space-y-[1.25rem]"
                >
                  <div className="space-y-[0.375rem]">
                    <label
                      htmlFor="login-email"
                      className="block text-[0.875rem] font-semibold text-primary-text"
                    >
                      Work email
                    </label>
                    <input
                      id="login-email"
                      type="email"
                      autoComplete="username"
                      disabled={isSubmitting || isRateLimited}
                      placeholder="name@company.com"
                      aria-invalid={Boolean(errors.email || hasCredentialError)}
                      aria-describedby={errors.email ? 'login-email-error' : undefined}
                      className={cn(
                        'h-[3.375rem] w-full rounded-[0.5rem] border bg-surface px-[1rem] text-[1rem] text-primary-text placeholder:text-secondary-text',
                        'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
                        'disabled:cursor-not-allowed disabled:opacity-50',
                        errors.email || hasCredentialError
                          ? 'border-[#B91C1C]'
                          : 'border-border-medium',
                      )}
                      {...register('email')}
                    />
                    {errors.email && (
                      <p
                        id="login-email-error"
                        aria-live="polite"
                        className="text-[0.8125rem] font-semibold text-status-failed-text"
                      >
                        {errors.email.message}
                      </p>
                    )}
                  </div>

                  <div className="space-y-[0.375rem]">
                    <div className="flex items-center justify-between gap-2">
                      <label
                        htmlFor="login-password"
                        className="block text-[0.875rem] font-semibold text-primary-text"
                      >
                        Password
                      </label>
                      <button
                        type="button"
                        onClick={() => {
                          setServerError(null);
                          setRecoveryOpen(true);
                        }}
                        className="rounded text-[0.8125rem] font-semibold text-accent-teal hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-soft"
                      >
                        Forgot password?
                      </button>
                    </div>
                    <div className="relative">
                      <input
                        id="login-password"
                        type={showPassword ? 'text' : 'password'}
                        autoComplete="off"
                        disabled={isSubmitting || isRateLimited}
                        placeholder="Enter your password"
                        aria-invalid={Boolean(errors.password || hasCredentialError)}
                        aria-describedby={errors.password ? 'login-password-error' : undefined}
                        className={cn(
                          'h-[3.375rem] w-full rounded-[0.5rem] border bg-surface pl-[1rem] pr-[3rem] text-[1rem] text-primary-text placeholder:text-secondary-text',
                          'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
                          'disabled:cursor-not-allowed disabled:opacity-50',
                          errors.password || hasCredentialError
                            ? 'border-[#B91C1C]'
                            : 'border-border-medium',
                        )}
                        {...register('password')}
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((prev) => !prev)}
                        aria-label={showPassword ? 'Hide password' : 'Show password'}
                        className="absolute right-[0.375rem] top-1/2 flex h-[2.5rem] w-[2.5rem] -translate-y-1/2 items-center justify-center rounded-[0.5rem] text-secondary-text hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
                      >
                        {showPassword ? (
                          <EyeOff className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                        ) : (
                          <Eye className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                        )}
                      </button>
                    </div>
                    {errors.password && (
                      <p
                        id="login-password-error"
                        aria-live="polite"
                        className="text-[0.8125rem] font-semibold text-status-failed-text"
                      >
                        {errors.password.message}
                      </p>
                    )}
                  </div>

                  <Button
                    type="submit"
                    variant="primary"
                    size="lg"
                    magnetic
                    isLoading={isSubmitting}
                    disabled={isRateLimited}
                    className="h-[3.5rem] w-full text-[1rem] font-semibold"
                  >
                    {isRateLimited
                      ? `Try again in ${rateLimitSeconds}s`
                      : isSubmitting
                        ? 'Signing in...'
                        : 'Sign in'}
                  </Button>
                </form>

                <div className="mt-[1.5rem] space-y-[0.5rem] border-t border-border-light pt-[1.25rem] text-[0.8125rem] text-secondary-text">
                  <p className="flex items-center gap-[0.5rem]">
                    <UserCheck
                      className="h-[1rem] w-[1rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>
                      Role-isolated console for HR admins, managers, and employees.
                    </span>
                  </p>
                  <p className="flex items-center gap-[0.5rem]">
                    <Lock
                      className="h-[1rem] w-[1rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Your session ends when you close this tab.</span>
                  </p>
                </div>
              </>
            )}
          </div>
        </main>
      </div>
    </div>
  );
}
