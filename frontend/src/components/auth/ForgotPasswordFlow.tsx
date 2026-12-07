import { useEffect, useState } from 'react';
import { AlertCircle, ArrowLeft, CheckCircle2, Eye, EyeOff, KeyRound, Mail } from 'lucide-react';
import {
  AuthApiError,
  completePasswordReset,
  requestPasswordReset,
  resendPasswordResetOtp,
  verifyPasswordResetOtp,
} from '@/api/auth';
import { Button } from '@/components/ui';
import { cn } from '@/lib/cn';

export interface ForgotPasswordFlowProps {
  initialEmail?: string;
  onBackToLogin: (email?: string) => void;
}

type RecoveryStep = 'request' | 'verify' | 'reset' | 'done';

const PASSWORD_POLICY_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,128}$/;

/**
 * Multi-step forgot-password flow backed by Email OTP endpoints:
 * 1) Request 6-digit OTP -> 2) Verify OTP (with 60s resend cooldown) -> 3) Set new password.
 */
export function ForgotPasswordFlow({ initialEmail = '', onBackToLogin }: ForgotPasswordFlowProps) {
  const [step, setStep] = useState<RecoveryStep>('request');
  const [email, setEmail] = useState(initialEmail);
  const [otp, setOtp] = useState('');
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);
  const [cooldownSeconds, setCooldownSeconds] = useState(0);
  const [infoMessage, setInfoMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    if (cooldownSeconds <= 0) return;
    const timer = window.setInterval(() => {
      setCooldownSeconds((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldownSeconds]);

  useEffect(() => {
    if (step !== 'done') return;
    const timer = window.setTimeout(() => {
      onBackToLogin(email.trim());
    }, 1800);
    return () => window.clearTimeout(timer);
  }, [step, email, onBackToLogin]);

  const handleRequestOtp = async (event: React.FormEvent) => {
    event.preventDefault();
    setErrorMessage(null);
    setInfoMessage(null);

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setErrorMessage('Enter a valid work email address.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await requestPasswordReset(trimmedEmail);
      setInfoMessage(
        res.message ||
          'If an account exists for that email, a 6-digit verification code has been sent.',
      );
      setCooldownSeconds(60);
      setOtp('');
      setStep('verify');
    } catch (err) {
      setErrorMessage(
        err instanceof AuthApiError
          ? err.message
          : 'Unable to send verification code right now. Please try again.',
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleResendOtp = async () => {
    if (cooldownSeconds > 0 || resending) return;
    setErrorMessage(null);
    setResending(true);
    try {
      const res = await resendPasswordResetOtp(email.trim());
      setInfoMessage(
        res.message ||
          'If an account exists for that email, a 6-digit verification code has been sent.',
      );
      setCooldownSeconds(60);
    } catch (err) {
      setErrorMessage(
        err instanceof AuthApiError ? err.message : 'Unable to resend code right now.',
      );
    } finally {
      setResending(false);
    }
  };

  const handleVerifyOtp = async (event: React.FormEvent) => {
    event.preventDefault();
    setErrorMessage(null);

    if (!/^\d{6}$/.test(otp)) {
      setErrorMessage('Enter the 6-digit verification code sent to your email.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await verifyPasswordResetOtp(email.trim(), otp);
      setResetToken(res.resetToken);
      setInfoMessage(null);
      setStep('reset');
    } catch (err) {
      setErrorMessage(
        err instanceof AuthApiError ? err.message : 'Invalid or expired verification code.',
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleResetPassword = async (event: React.FormEvent) => {
    event.preventDefault();
    setErrorMessage(null);

    if (!PASSWORD_POLICY_REGEX.test(newPassword)) {
      setErrorMessage(
        'Password must be at least 8 characters and include uppercase, lowercase, and a number.',
      );
      return;
    }
    if (newPassword !== confirmPassword) {
      setErrorMessage('New password and confirmation do not match.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await completePasswordReset(resetToken, newPassword, confirmPassword);
      setInfoMessage(res.message || 'Password updated successfully.');
      setStep('done');
    } catch (err) {
      setErrorMessage(
        err instanceof AuthApiError ? err.message : 'Unable to update password. Please retry.',
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-[1.25rem]">
      <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => onBackToLogin(email.trim())}
          className="inline-flex items-center gap-1.5 text-[0.875rem] font-semibold text-accent-teal hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to sign in
        </button>
        <span className="rounded-full bg-canvas px-2.5 py-0.5 text-[0.75rem] font-semibold text-secondary-text">
          {step === 'request'
            ? 'Step 1 of 3'
            : step === 'verify'
              ? 'Step 2 of 3'
              : step === 'reset'
                ? 'Step 3 of 3'
                : 'Completed'}
        </span>
      </div>

      <div>
        <h2 className="text-[1.75rem] font-bold tracking-[-0.02em] text-primary-text">
          {step === 'request' && 'Forgot password'}
          {step === 'verify' && 'Verify your email'}
          {step === 'reset' && 'Create new password'}
          {step === 'done' && 'Password updated'}
        </h2>
        <p className="mt-[0.375rem] text-[0.9375rem] text-secondary-text">
          {step === 'request' &&
            'Enter your TechNova work email to receive a 6-digit verification code.'}
          {step === 'verify' && `Enter the 6-digit code sent to ${email.trim()}.`}
          {step === 'reset' &&
            'Choose a strong password with at least 8 characters, uppercase, lowercase, and a number.'}
          {step === 'done' && 'Your password has been updated. Redirecting to sign in...'}
        </p>
      </div>

      {infoMessage && (
        <div
          role="status"
          className="border-accent-teal/30 bg-teal-soft/50 flex items-start gap-[0.625rem] rounded-[0.5rem] border px-[0.875rem] py-[0.75rem] text-[0.875rem] text-primary-text"
        >
          <Mail className="mt-0.5 h-4 w-4 shrink-0 text-accent-teal" aria-hidden="true" />
          <span>{infoMessage}</span>
        </div>
      )}

      {errorMessage && (
        <div
          role="alert"
          className="border-status-failed-dot/40 flex items-start gap-[0.625rem] rounded-[0.5rem] border bg-status-failed-bg px-[0.875rem] py-[0.75rem] text-[0.875rem] text-status-failed-text"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{errorMessage}</span>
        </div>
      )}

      {step === 'request' && (
        <form onSubmit={handleRequestOtp} noValidate className="space-y-[1.25rem]">
          <div className="space-y-[0.375rem]">
            <label
              htmlFor="recovery-email"
              className="block text-[0.875rem] font-semibold text-primary-text"
            >
              Work email
            </label>
            <input
              id="recovery-email"
              type="email"
              autoComplete="email"
              value={email}
              disabled={submitting}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="name@company.com"
              className={cn(
                'h-[3.375rem] w-full rounded-[0.5rem] border border-border-medium bg-surface px-[1rem] text-[1rem] text-primary-text placeholder:text-secondary-text',
                'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
              )}
            />
          </div>

          <Button
            type="submit"
            variant="primary"
            size="lg"
            isLoading={submitting}
            className="h-[3.25rem] w-full justify-center text-[1rem]"
          >
            Send verification code
          </Button>
        </form>
      )}

      {step === 'verify' && (
        <form onSubmit={handleVerifyOtp} noValidate className="space-y-[1.25rem]">
          <div className="space-y-[0.375rem]">
            <label
              htmlFor="recovery-otp"
              className="block text-[0.875rem] font-semibold text-primary-text"
            >
              6-digit verification code
            </label>
            <input
              id="recovery-otp"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              value={otp}
              disabled={submitting}
              onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
              placeholder="000000"
              className={cn(
                'h-[3.375rem] w-full rounded-[0.5rem] border border-border-medium bg-surface px-[1rem] text-center font-mono text-[1.25rem] tracking-[0.35em] text-primary-text placeholder:tracking-normal placeholder:text-secondary-text',
                'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
              )}
            />
          </div>

          <Button
            type="submit"
            variant="primary"
            size="lg"
            isLoading={submitting}
            className="h-[3.25rem] w-full justify-center text-[1rem]"
          >
            Verify code
          </Button>

          <div className="flex items-center justify-between text-[0.875rem]">
            <button
              type="button"
              onClick={() => {
                setErrorMessage(null);
                setInfoMessage(null);
                setStep('request');
              }}
              className="font-medium text-secondary-text hover:text-primary-text"
            >
              Use a different email
            </button>

            <button
              type="button"
              disabled={cooldownSeconds > 0 || resending}
              onClick={handleResendOtp}
              className="font-semibold text-accent-teal hover:underline disabled:cursor-not-allowed disabled:text-secondary-text disabled:no-underline"
            >
              {resending
                ? 'Sending...'
                : cooldownSeconds > 0
                  ? `Resend code in ${cooldownSeconds}s`
                  : 'Resend code'}
            </button>
          </div>
        </form>
      )}

      {step === 'reset' && (
        <form onSubmit={handleResetPassword} noValidate className="space-y-[1.25rem]">
          <div className="space-y-[0.375rem]">
            <label
              htmlFor="recovery-new-password"
              className="block text-[0.875rem] font-semibold text-primary-text"
            >
              New password
            </label>
            <div className="relative">
              <input
                id="recovery-new-password"
                type={showNewPassword ? 'text' : 'password'}
                autoComplete="new-password"
                value={newPassword}
                disabled={submitting}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder="At least 8 characters"
                className={cn(
                  'h-[3.375rem] w-full rounded-[0.5rem] border border-border-medium bg-surface pl-[1rem] pr-[3rem] text-[1rem] text-primary-text placeholder:text-secondary-text',
                  'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
                )}
              />
              <button
                type="button"
                aria-label={showNewPassword ? 'Hide password' : 'Show password'}
                onClick={() => setShowNewPassword((prev) => !prev)}
                className="absolute right-[0.5rem] top-1/2 flex h-[2.5rem] w-[2.5rem] -translate-y-1/2 items-center justify-center rounded-[0.375rem] text-secondary-text hover:bg-canvas hover:text-primary-text"
              >
                {showNewPassword ? (
                  <EyeOff className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                ) : (
                  <Eye className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                )}
              </button>
            </div>
          </div>

          <div className="space-y-[0.375rem]">
            <label
              htmlFor="recovery-confirm-password"
              className="block text-[0.875rem] font-semibold text-primary-text"
            >
              Confirm new password
            </label>
            <div className="relative">
              <input
                id="recovery-confirm-password"
                type={showConfirmPassword ? 'text' : 'password'}
                autoComplete="new-password"
                value={confirmPassword}
                disabled={submitting}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Re-enter your new password"
                className={cn(
                  'h-[3.375rem] w-full rounded-[0.5rem] border border-border-medium bg-surface pl-[1rem] pr-[3rem] text-[1rem] text-primary-text placeholder:text-secondary-text',
                  'hover:border-primary-text/50 focus-visible:border-accent-teal focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
                )}
              />
              <button
                type="button"
                aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                onClick={() => setShowConfirmPassword((prev) => !prev)}
                className="absolute right-[0.5rem] top-1/2 flex h-[2.5rem] w-[2.5rem] -translate-y-1/2 items-center justify-center rounded-[0.375rem] text-secondary-text hover:bg-canvas hover:text-primary-text"
              >
                {showConfirmPassword ? (
                  <EyeOff className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                ) : (
                  <Eye className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                )}
              </button>
            </div>
          </div>

          <Button
            type="submit"
            variant="primary"
            size="lg"
            isLoading={submitting}
            className="h-[3.25rem] w-full justify-center text-[1rem]"
          >
            <KeyRound className="h-4 w-4" aria-hidden="true" />
            Update password
          </Button>
        </form>
      )}

      {step === 'done' && (
        <div className="space-y-4">
          <div className="border-accent-teal/30 bg-teal-soft/40 flex items-center gap-2.5 rounded-[0.5rem] border p-4 text-[0.9375rem] font-medium text-primary-text">
            <CheckCircle2 className="h-5 w-5 shrink-0 text-accent-teal" aria-hidden="true" />
            <span>Password updated. You can now sign in with your new password.</span>
          </div>
          <Button
            type="button"
            variant="primary"
            size="lg"
            onClick={() => onBackToLogin(email.trim())}
            className="h-[3.25rem] w-full justify-center text-[1rem]"
          >
            Return to sign in
          </Button>
        </div>
      )}
    </div>
  );
}
