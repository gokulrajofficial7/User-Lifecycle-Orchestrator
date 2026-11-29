import { Link } from 'react-router-dom';
import { ArrowLeftRight, ShieldCheck, UserMinus, UserPlus } from 'lucide-react';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { OrchestratorNetworkDiagram } from '@/components/brand/OrchestratorNetworkDiagram';
import { Button } from '@/components/ui';

const LIFECYCLE_STAGES = [
  {
    title: 'Joiner',
    icon: UserPlus,
    description:
      'Policies evaluate department, role, employment type, and location. Sensitive access waits for manager approval before provisioning.',
  },
  {
    title: 'Mover',
    icon: ArrowLeftRight,
    description:
      'Role or department transitions are simulated against active policies so new entitlements are scoped and stale access is flagged.',
  },
  {
    title: 'Leaver',
    icon: UserMinus,
    description:
      'Scheduled offboarding tracks revocation status, detects access residue, and records every lifecycle event in the hash-chained audit log.',
  },
];

/**
 * Public landing page at "/" matching the Orchestrator reference composition.
 */
export function LandingPage() {
  return (
    <div className="min-h-screen bg-canvas text-primary-text">
      {/* Header */}
      <header className="border-b border-border-light bg-surface">
        <div className="mx-auto flex h-14 max-w-[1200px] items-center justify-between px-6">
          <Link
            to="/"
            className="rounded-sm focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            aria-label="Orchestrator home"
          >
            <OrchestratorLogo size={26} />
          </Link>

          <nav aria-label="Landing navigation" className="hidden items-center gap-7 md:flex">
            <a
              href="#lifecycle"
              className="text-[13px] font-medium text-secondary-text transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            >
              Lifecycle
            </a>
            <a
              href="#policies"
              className="text-[13px] font-medium text-secondary-text transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            >
              Policies
            </a>
            <a
              href="#audit-trail"
              className="text-[13px] font-medium text-secondary-text transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            >
              Audit trail
            </a>
            <a
              href="#documentation"
              className="text-[13px] font-medium text-secondary-text transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ink"
            >
              Documentation
            </a>
          </nav>

          <Link to="/login">
            <Button variant="secondary" size="sm">
              Sign in
            </Button>
          </Link>
        </div>
      </header>

      {/* Hero Section */}
      <main>
        <section className="relative overflow-hidden border-b border-border-light bg-canvas">
          <div
            className="dot-grid-masked pointer-events-none absolute inset-0"
            aria-hidden="true"
          />
          <div className="relative mx-auto max-w-[1200px] px-6 py-16 md:py-20">
            <div className="grid grid-cols-1 items-center gap-12 lg:grid-cols-12">
              <div className="lg:col-span-6">
                <h1 className="font-serif text-[44px] leading-[1.06] tracking-[-0.02em] text-primary-text sm:text-[52px]">
                  Access follows the employee, from the first day to the last.
                </h1>
                <p className="mt-5 max-w-[500px] text-[14px] leading-6 text-secondary-text">
                  Orchestrator turns HR changes into real access changes on GitHub and Discord, asks
                  the manager before anything sensitive, and keeps a tamper-evident record of every
                  step.
                </p>

                <div className="mt-7 flex flex-wrap items-center gap-3">
                  <Link to="/dashboard">
                    <Button variant="primary" size="lg">
                      Open the console
                    </Button>
                  </Link>
                  <a href="#lifecycle">
                    <Button variant="secondary" size="lg">
                      How it works
                    </Button>
                  </a>
                </div>

                <p className="mt-4 text-[12px] text-secondary-text">
                  Single tenant. HR admins and managers sign in; employees never do.
                </p>
              </div>

              <div className="lg:col-span-6">
                <OrchestratorNetworkDiagram />
              </div>
            </div>

            {/* Lifecycle 3-column strip */}
            <div
              id="lifecycle"
              className="mt-14 grid grid-cols-1 divide-y divide-border-light rounded-md border border-border-light bg-surface shadow-xs md:grid-cols-3 md:divide-x md:divide-y-0"
            >
              {LIFECYCLE_STAGES.map((stage) => {
                const Icon = stage.icon;
                return (
                  <div key={stage.title} className="p-6">
                    <div className="flex items-center gap-2.5">
                      <span className="inline-flex h-7 w-7 items-center justify-center rounded-sm bg-status-syncing-bg text-status-syncing-text">
                        <Icon className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <h2 className="text-[14px] font-semibold text-primary-text">{stage.title}</h2>
                    </div>
                    <p className="mt-3 text-[13px] leading-5 text-secondary-text">
                      {stage.description}
                    </p>
                  </div>
                );
              })}
            </div>
          </div>
        </section>

        {/* Governance & Documentation anchors */}
        <section className="mx-auto max-w-[1200px] px-6 py-12">
          <div className="grid grid-cols-1 gap-6 md:grid-cols-3">
            <div
              id="policies"
              className="rounded-md border border-border-light bg-surface p-5 shadow-xs"
            >
              <h2 className="text-[14px] font-semibold text-primary-text">
                Deterministic Policy Engine
              </h2>
              <p className="mt-2 text-[13px] leading-5 text-secondary-text">
                Evaluate <code className="font-mono text-[12px]">ALL</code> and{' '}
                <code className="font-mono text-[12px]">ANY</code> rules over department, role,
                employment type, and location with dry-run simulation before any change runs.
              </p>
            </div>

            <div
              id="audit-trail"
              className="rounded-md border border-border-light bg-surface p-5 shadow-xs"
            >
              <div className="flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 text-status-syncing-text" aria-hidden="true" />
                <h2 className="text-[14px] font-semibold text-primary-text">
                  Hash-Chained Audit Trail
                </h2>
              </div>
              <p className="mt-2 text-[13px] leading-5 text-secondary-text">
                Every authentication, employee, manager, and policy event is canonicalized,
                secret-redacted, and linked via SHA-256 microsecond UTC hashes.
              </p>
            </div>

            <div
              id="documentation"
              className="rounded-md border border-border-light bg-surface p-5 shadow-xs"
            >
              <h2 className="text-[14px] font-semibold text-primary-text">
                Role-Based Console Access
              </h2>
              <p className="mt-2 text-[13px] leading-5 text-secondary-text">
                HR admins manage policies, managers, and organization-wide records. Managers view
                only their assigned team members. Employees are lifecycle subjects only.
              </p>
            </div>
          </div>
        </section>
      </main>
    </div>
  );
}
