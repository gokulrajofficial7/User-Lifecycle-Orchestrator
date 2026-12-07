import { useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ChevronDown, LogOut, ShieldCheck } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { logoutSession } from '@/api/auth';
import { ConfirmDialog } from '@/components/ui';
import { getInitials } from '@/lib/employeeStatus';
import { useAuthStore } from '@/stores/authStore';

function formatRoleLabel(role: string): string {
  switch (role) {
    case 'HR_ADMIN':
      return 'HR Admin';
    case 'MANAGER':
      return 'Manager';
    default:
      return role;
  }
}

/**
 * Clickable topbar operator account menu displaying live user identity, role,
 * workspace name, and logout confirmation flow.
 */
export function AccountMenu() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const clearAuth = useAuthStore((s) => s.logout);

  const containerRef = useRef<HTMLDivElement>(null);
  const [menuOpen, setMenuOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [signingOut, setSigningOut] = useState(false);

  useEffect(() => {
    if (!menuOpen) return;
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setMenuOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [menuOpen]);

  if (!user) return null;

  const firstName = user.name?.trim().split(/\s+/)[0] || 'Account';

  const handleConfirmLogout = async () => {
    setSigningOut(true);
    try {
      if (accessToken) {
        await logoutSession(accessToken);
      }
    } catch {
      // Best-effort revocation; local session and cache must still be cleared.
    } finally {
      queryClient.clear();
      clearAuth();
      setSigningOut(false);
      setConfirmOpen(false);
      setMenuOpen(false);
      navigate('/login', { replace: true });
    }
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        aria-expanded={menuOpen}
        aria-haspopup="menu"
        aria-label={`Account menu for ${user.name}`}
        onClick={() => setMenuOpen((prev) => !prev)}
        className="flex items-center gap-[0.5rem] rounded-[0.5rem] px-2 py-1 text-left transition-colors hover:bg-canvas focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
      >
        <span className="flex h-[2.25rem] w-[2.25rem] shrink-0 items-center justify-center rounded-full bg-teal-soft text-[0.8125rem] font-semibold text-accent-teal">
          {getInitials(user.name)}
        </span>
        <span className="hidden text-[0.9375rem] font-medium text-primary-text sm:inline">
          {firstName}
        </span>
        <ChevronDown className="hidden h-4 w-4 text-secondary-text sm:inline" aria-hidden="true" />
      </button>

      {menuOpen && (
        <div
          role="menu"
          aria-label="Account options"
          className="absolute right-0 top-[calc(100%+0.375rem)] z-50 w-[16.5rem] overflow-hidden rounded-[0.625rem] border border-border-light bg-surface shadow-lg"
        >
          <div className="border-b border-border-light px-4 py-3">
            <p className="truncate text-[0.875rem] font-semibold text-primary-text">{user.name}</p>
            <p className="truncate text-[0.75rem] text-secondary-text">{user.email}</p>
            <div className="mt-2 flex items-center justify-between gap-2 text-[0.75rem]">
              <span className="inline-flex items-center gap-1 rounded-full bg-teal-soft px-2 py-0.5 font-semibold text-accent-teal">
                <ShieldCheck className="h-3 w-3" aria-hidden="true" />
                {formatRoleLabel(user.role)}
              </span>
              <span className="font-medium text-secondary-text">TechNova</span>
            </div>
          </div>

          <div className="p-1.5">
            <button
              type="button"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setConfirmOpen(true);
              }}
              className="flex w-full items-center gap-2 rounded-[0.375rem] px-3 py-2 text-left text-[0.875rem] font-medium text-status-failed-text transition-colors hover:bg-status-failed-bg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-soft"
            >
              <LogOut className="h-4 w-4" aria-hidden="true" />
              <span>Logout</span>
            </button>
          </div>
        </div>
      )}

      <ConfirmDialog
        open={confirmOpen}
        onClose={() => {
          if (!signingOut) setConfirmOpen(false);
        }}
        onConfirm={handleConfirmLogout}
        title="Sign out of Orchestrator?"
        description="You will be signed out of TechNova and returned to the login screen."
        confirmLabel="Logout"
        cancelLabel="Cancel"
        variant="danger"
        isLoading={signingOut}
      />
    </div>
  );
}
