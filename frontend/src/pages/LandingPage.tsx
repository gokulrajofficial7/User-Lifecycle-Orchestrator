import { Link, Navigate } from 'react-router-dom';
import { getDefaultHomeRoute, useAuthStore } from '@/stores/authStore';
import {
  ArrowLeftRight,
  ArrowRight,
  Check,
  Clock,
  FileCode2,
  GitBranch,
  Hash,
  ListChecks,
  Lock,
  Mail,
  MessageSquare,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  UserCheck,
  UserMinus,
  UserPlus,
} from 'lucide-react';
import { OrchestratorLogo } from '@/components/brand/OrchestratorLogo';
import { OrchestratorNetworkDiagram } from '@/components/brand/OrchestratorNetworkDiagram';
import { UtilityBar } from '@/components/layout/UtilityBar';
import { TiltSurface } from '@/components/ui';
import { buttonLinkClasses } from '@/components/ui/buttonStyles';

const LIFECYCLE_STAGES = [
  {
    title: 'Joiner',
    icon: UserPlus,
    description:
      'Policies evaluate department, role, employment type, and location. Sensitive access waits for manager approval before tasks are queued.',
    bullets: [
      'Policies matched by department, role, and type',
      'Manager approval for sensitive or privileged rules',
      'Access grants tracked per target system',
    ],
  },
  {
    title: 'Mover',
    icon: ArrowLeftRight,
    description:
      'Role or department transitions are evaluated against active policies so new entitlements are scoped and stale access is flagged.',
    bullets: [
      'Policy evaluation for role and team transitions',
      'Manager review before elevated entitlements apply',
      'Rejected requests remain visible in audit history',
    ],
  },
  {
    title: 'Leaver',
    icon: UserMinus,
    description:
      'Offboarding queues revocation tasks across systems, supports expiry tracking, and records every step in the hash-chained audit log.',
    bullets: [
      'Automated revocation tasks on offboarding',
      'Expiry tracking for interns and contractors',
      'Failed tasks stay visible with explicit error codes',
    ],
  },
];

const CAPABILITIES = [
  {
    title: 'Dynamic policy engine',
    icon: FileCode2,
    description:
      'Rules are stored as structured JSON conditions on department, role, and employment type with dry-run simulation.',
  },
  {
    title: 'Manager approvals',
    icon: Check,
    description:
      'Single-use signed approval requests and RBAC-enforced manager inbox decisions before privileged access is granted.',
  },
  {
    title: 'Time-bound access',
    icon: Clock,
    description:
      'Interns and contractors carry explicit expiry dates so offboarding revocations can be scheduled and tracked.',
  },
  {
    title: 'Reliable provisioning',
    icon: RefreshCw,
    description:
      'Transactional task outbox records pending, completed, and dead-lettered connector tasks without silent failures.',
  },
  {
    title: 'Tamper-evident audit',
    icon: ListChecks,
    description:
      'Every state transition is SHA-256 hash-chained to the previous entry with canonical JSON and secret redaction.',
  },
  {
    title: 'Residue scan',
    icon: ShieldAlert,
    description:
      'Post-offboarding residue checks surface lingering entitlements so administrators can review and resolve them.',
  },
];

const INTEGRATIONS = [
  {
    name: 'GitHub',
    icon: GitBranch,
    description:
      'Team membership provisioning and revocation tasks (simulated or token-configured)',
  },
  {
    name: 'Discord',
    icon: MessageSquare,
    description: 'Server role assignment and removal tasks (simulated or bot-configured)',
  },
  {
    name: 'Email',
    icon: Mail,
    description: 'Approval notifications and contractor offboarding notices',
  },
  {
    name: 'Slack',
    icon: Hash,
    description: 'Operational alert notifications only; never modifies access grants',
  },
];

const SAMPLE_AUDIT_TRACE = [
  { seq: 'Entry #82', prev: '00a7e5d1', hash: '5be2a09c', label: 'JOINER_TRIGGERED' },
  { seq: 'Entry #83', prev: '5be2a09c', hash: '71c4d3ee', label: 'APPROVAL_DECIDED' },
  { seq: 'Entry #84', prev: '71c4d3ee', hash: 'c09a17b2', label: 'TASK_QUEUED' },
  { seq: 'Entry #85', prev: 'c09a17b2', hash: 'a91f3c07', label: 'PROVISIONING_DONE' },
];

/**
 * Public landing page at "/" using fluid rem scaling and .container-public (~84% viewport width).
 */
export function LandingPage() {
  const status = useAuthStore((s) => s.status);
  const user = useAuthStore((s) => s.user);
  if (status === 'authenticated') {
    return <Navigate to={getDefaultHomeRoute(user?.role)} replace />;
  }
  return (
    <div className="min-h-screen bg-canvas text-primary-text">
      <UtilityBar alignContainer />

      {/* Header */}
      <header className="bg-surface/95 sticky top-0 z-[20] border-b border-border-light backdrop-blur-sm">
        <div className="container-public flex h-[4rem] items-center justify-between gap-[1.5rem]">
          <div className="flex items-center gap-[2.5rem]">
            <Link
              to="/"
              className="rounded-[0.5rem] focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
              aria-label="Orchestrator home"
            >
              <OrchestratorLogo size={36} subtitle="User lifecycle console" />
            </Link>

            <nav
              aria-label="Landing navigation"
              className="hidden items-center gap-[1.5rem] md:flex"
            >
              <a
                href="#lifecycle"
                className="text-[0.9375rem] font-medium text-text-soft transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
              >
                Lifecycle
              </a>
              <a
                href="#features"
                className="text-[0.9375rem] font-medium text-text-soft transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
              >
                Features
              </a>
              <a
                href="#security"
                className="text-[0.9375rem] font-medium text-text-soft transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
              >
                Security
              </a>
              <a
                href="#integrations"
                className="text-[0.9375rem] font-medium text-text-soft transition-colors hover:text-primary-text focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft"
              >
                Integrations
              </a>
            </nav>
          </div>

          <Link
            to="/login"
            className={buttonLinkClasses(
              'secondary',
              'sm',
              'h-[2.75rem] rounded-[0.5rem] border-border-medium px-[1.25rem] text-[0.9375rem] font-medium',
            )}
          >
            Sign in
          </Link>
        </div>
      </header>

      <main>
        {/* Hero Section */}
        <section className="relative overflow-hidden border-b border-border-light bg-surface">
          <div
            className="dot-grid-masked pointer-events-none absolute inset-0"
            aria-hidden="true"
          />
          <div className="container-public relative py-[4.5rem] lg:py-[5rem]">
            <div className="grid grid-cols-1 items-center gap-[3rem] lg:grid-cols-12">
              <div className="lg:col-span-6">
                <h1 className="text-[2.75rem] font-bold leading-[1.04] tracking-[-0.01em] text-primary-text">
                  Access follows the employee, from the first day to the last.
                </h1>
                <p className="mt-[1.5rem] max-w-[36rem] text-[1.125rem] leading-[1.55] text-text-soft">
                  Orchestrator turns HR changes into policy-driven access changes across GitHub,
                  Discord, Email, and Slack, asks the manager before anything sensitive, and keeps a
                  tamper-evident record of every step.
                </p>

                <div className="mt-[2rem] flex flex-wrap items-center gap-[1rem]">
                  <Link to="/dashboard" className={buttonLinkClasses('primary', 'lg')}>
                    Open the console
                    <ArrowRight className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                  </Link>
                  <a href="#lifecycle" className={buttonLinkClasses('secondary', 'lg')}>
                    See how it works
                  </a>
                </div>

                <div className="mt-[1.5rem] flex flex-wrap items-center gap-x-[1.5rem] gap-y-[0.5rem] text-[0.9375rem] text-text-soft">
                  <span className="inline-flex items-center gap-[0.5rem]">
                    <ShieldCheck
                      className="h-[1rem] w-[1rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Signed manager approvals</span>
                  </span>
                  <span className="inline-flex items-center gap-[0.5rem]">
                    <Lock
                      className="h-[1rem] w-[1rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Employees never sign in</span>
                  </span>
                </div>
              </div>

              <div className="lg:col-span-6">
                <TiltSurface maxTiltDeg={2.5}>
                  <OrchestratorNetworkDiagram />
                </TiltSurface>
              </div>
            </div>
          </div>
        </section>

        {/* Lifecycle Stages */}
        <section id="lifecycle" className="border-b border-border-light bg-canvas py-[5rem]">
          <div className="container-public">
            <div className="max-w-[42rem]">
              <h2 className="text-[1.75rem] font-bold tracking-[-0.02em] text-primary-text sm:text-[2rem]">
                What happens to each person
              </h2>
              <p className="mt-[0.5rem] text-[1rem] text-text-soft">
                Three lifecycle events, one policy engine, one verifiable audit trail.
              </p>
            </div>

            <div className="mt-[2.5rem] grid grid-cols-1 gap-[1.5rem] md:grid-cols-3">
              {LIFECYCLE_STAGES.map((stage) => {
                const Icon = stage.icon;
                return (
                  <article
                    key={stage.title}
                    className="flex flex-col rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] shadow-xs"
                  >
                    <div className="flex items-center gap-[0.75rem]">
                      <span className="inline-flex h-[2.5rem] w-[2.5rem] items-center justify-center rounded-[0.5rem] bg-teal-soft text-teal-deep">
                        <Icon className="h-[1.25rem] w-[1.25rem]" aria-hidden="true" />
                      </span>
                      <h3 className="text-[1.625rem] font-bold text-primary-text">{stage.title}</h3>
                    </div>
                    <p className="mt-[1rem] text-[0.9688rem] leading-[1.55] text-text-soft">
                      {stage.description}
                    </p>
                    <ul className="mt-[1.25rem] space-y-[0.5rem] border-t border-border-light pt-[1rem] text-[0.9375rem] text-text-soft">
                      {stage.bullets.map((bullet) => (
                        <li key={bullet} className="flex items-start gap-[0.5rem]">
                          <Check
                            className="mt-[0.2rem] h-[1rem] w-[1rem] shrink-0 text-accent-teal"
                            aria-hidden="true"
                          />
                          <span>{bullet}</span>
                        </li>
                      ))}
                    </ul>
                  </article>
                );
              })}
            </div>
          </div>
        </section>

        {/* Capabilities Grid */}
        <section id="features" className="border-b border-border-light bg-surface py-[5rem]">
          <div className="container-public">
            <div className="max-w-[42rem]">
              <h2 className="text-[1.75rem] font-bold tracking-[-0.02em] text-primary-text sm:text-[2rem]">
                Built for access reviews and audits
              </h2>
              <p className="mt-[0.5rem] text-[1rem] text-text-soft">
                Everything an HR admin, manager, or evaluator inspects is persisted and explainable.
              </p>
            </div>

            <div className="mt-[2.5rem] grid grid-cols-1 gap-[1.25rem] sm:grid-cols-2 lg:grid-cols-3">
              {CAPABILITIES.map((cap) => {
                const Icon = cap.icon;
                return (
                  <article
                    key={cap.title}
                    className="rounded-[0.75rem] border border-border-light bg-surface p-[1.5rem] shadow-xs"
                  >
                    <div className="flex items-center gap-[0.75rem]">
                      <span className="inline-flex h-[2.25rem] w-[2.25rem] items-center justify-center rounded-[0.5rem] bg-sunken text-primary-text">
                        <Icon className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                      </span>
                      <h3 className="text-[1.125rem] font-bold text-primary-text">{cap.title}</h3>
                    </div>
                    <p className="mt-[0.75rem] text-[0.9375rem] leading-[1.5] text-text-soft">
                      {cap.description}
                    </p>
                  </article>
                );
              })}
            </div>
          </div>
        </section>

        {/* Audit Chain Section */}
        <section id="security" className="border-b border-border-light bg-canvas py-[5rem]">
          <div className="container-public">
            <div className="grid grid-cols-1 items-center gap-[2.5rem] rounded-[1rem] border border-border-light bg-surface p-[2rem] shadow-xs lg:grid-cols-12 lg:p-[2.5rem]">
              <div className="lg:col-span-5">
                <h2 className="text-[1.75rem] font-bold tracking-[-0.02em] text-primary-text">
                  Every decision leaves a trace
                </h2>
                <p className="mt-[0.75rem] text-[0.9375rem] leading-[1.55] text-text-soft">
                  Approvals, grants, revocations, and sign-in events are written to an append-only
                  log. Each entry hashes the canonical JSON payload together with the previous
                  entry&apos;s hash.
                </p>
                <ul className="mt-[1.25rem] space-y-[0.625rem] text-[0.9375rem] text-primary-text">
                  <li className="flex items-center gap-[0.625rem]">
                    <UserCheck
                      className="h-[1.125rem] w-[1.125rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Canonical JSON and UTC microsecond timestamps</span>
                  </li>
                  <li className="flex items-center gap-[0.625rem]">
                    <Lock
                      className="h-[1.125rem] w-[1.125rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Sensitive fields redacted before persistence</span>
                  </li>
                  <li className="flex items-center gap-[0.625rem]">
                    <ShieldCheck
                      className="h-[1.125rem] w-[1.125rem] shrink-0 text-accent-teal"
                      aria-hidden="true"
                    />
                    <span>Full chain verification via Audit Log</span>
                  </li>
                </ul>
              </div>

              <div className="lg:col-span-7">
                <div className="grid grid-cols-1 gap-[0.75rem] sm:grid-cols-2">
                  {SAMPLE_AUDIT_TRACE.map((item) => (
                    <div
                      key={item.seq}
                      className="rounded-[0.75rem] border border-border-light bg-canvas p-[1rem]"
                    >
                      <div className="flex items-center justify-between gap-[0.5rem]">
                        <span className="text-[0.875rem] font-semibold text-primary-text">
                          {item.seq}
                        </span>
                        <span className="rounded-[0.375rem] bg-status-provisioned-bg px-[0.5rem] py-[0.125rem] font-mono text-[0.8125rem] font-medium text-status-provisioned-text">
                          {item.label}
                        </span>
                      </div>
                      <dl className="mt-[0.75rem] space-y-[0.25rem] font-mono text-[0.8125rem]">
                        <div className="flex justify-between gap-[0.5rem]">
                          <dt className="text-secondary-text">previous</dt>
                          <dd className="text-primary-text">{item.prev}</dd>
                        </div>
                        <div className="flex justify-between gap-[0.5rem]">
                          <dt className="text-secondary-text">hash</dt>
                          <dd className="text-accent-teal">{item.hash}</dd>
                        </div>
                      </dl>
                    </div>
                  ))}
                </div>
                <div className="border-status-provisioned-dot/40 mt-[0.75rem] flex items-center gap-[0.5rem] rounded-[0.5rem] border bg-status-provisioned-bg px-[1rem] py-[0.625rem] text-[0.875rem] font-semibold text-status-provisioned-text">
                  <ShieldCheck className="h-[1.125rem] w-[1.125rem] shrink-0" aria-hidden="true" />
                  <span>SHA-256 hash chain verified across persisted entries</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* Integrations Section */}
        <section id="integrations" className="border-b border-border-light bg-surface py-[5rem]">
          <div className="container-public">
            <div className="max-w-[42rem]">
              <h2 className="text-[1.75rem] font-bold tracking-[-0.02em] text-primary-text sm:text-[2rem]">
                Connected to the tools your team uses
              </h2>
              <p className="mt-[0.5rem] text-[1rem] text-text-soft">
                Connectors clearly distinguish configured live execution from local simulated mode.
              </p>
            </div>

            <div className="mt-[2.5rem] grid grid-cols-1 gap-[1.25rem] sm:grid-cols-2 lg:grid-cols-4">
              {INTEGRATIONS.map((item) => {
                const Icon = item.icon;
                return (
                  <article
                    key={item.name}
                    className="rounded-[0.75rem] border border-border-light bg-canvas p-[1.5rem]"
                  >
                    <div className="flex items-center gap-[0.75rem]">
                      <span className="inline-flex h-[2.25rem] w-[2.25rem] items-center justify-center rounded-[0.5rem] bg-surface text-primary-text shadow-xs">
                        <Icon className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
                      </span>
                      <h3 className="text-[1.125rem] font-bold text-primary-text">{item.name}</h3>
                    </div>
                    <p className="mt-[0.75rem] text-[0.9375rem] leading-[1.45] text-text-soft">
                      {item.description}
                    </p>
                  </article>
                );
              })}
            </div>
          </div>
        </section>

        {/* Bottom CTA Band */}
        <section className="bg-accent-teal py-[3.5rem] text-white">
          <div className="container-public flex flex-col items-start justify-between gap-[1.5rem] sm:flex-row sm:items-center">
            <div>
              <h2 className="text-[1.75rem] font-bold tracking-[-0.02em]">
                See who has access, and why.
              </h2>
              <p className="mt-[0.375rem] text-[1rem] text-white/90">
                Sign in as an HR admin or manager to review people, approvals, and the audit log.
              </p>
            </div>
            <Link
              to="/dashboard"
              className="inline-flex h-[3rem] shrink-0 items-center gap-[0.5rem] rounded-[0.5rem] bg-surface px-[1.25rem] text-[0.9375rem] font-semibold text-teal-deep shadow-sm transition-colors hover:bg-teal-soft focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              <span>Open the console</span>
              <ArrowRight className="h-[1.125rem] w-[1.125rem]" aria-hidden="true" />
            </Link>
          </div>
        </section>
      </main>

      {/* Footer */}
      <footer className="bg-teal-deep py-[3.5rem] text-white/90">
        <div className="container-public">
          <div className="grid grid-cols-1 gap-[2rem] md:grid-cols-4">
            <div>
              <p className="text-[1.0625rem] font-bold text-white">Orchestrator</p>
              <p className="mt-[0.5rem] text-[0.9375rem] leading-[1.5] text-[#CBD5E1]">
                User lifecycle console for Joiner, Mover, and Leaver governance.
              </p>
            </div>
            <div>
              <p className="text-[0.9375rem] font-bold text-white">Product</p>
              <ul className="mt-[0.75rem] text-[0.9375rem] leading-[2.1rem] text-[#CBD5E1]">
                <li>
                  <Link to="/dashboard" className="hover:text-white">
                    Dashboard
                  </Link>
                </li>
                <li>
                  <Link to="/people" className="hover:text-white">
                    People
                  </Link>
                </li>
                <li>
                  <Link to="/policies" className="hover:text-white">
                    Policies
                  </Link>
                </li>
                <li>
                  <Link to="/audit" className="hover:text-white">
                    Audit log
                  </Link>
                </li>
              </ul>
            </div>
            <div>
              <p className="text-[0.9375rem] font-bold text-white">Operate</p>
              <ul className="mt-[0.75rem] text-[0.9375rem] leading-[2.1rem] text-[#CBD5E1]">
                <li>
                  <Link to="/approvals" className="hover:text-white">
                    Approvals
                  </Link>
                </li>
                <li>
                  <Link to="/access" className="hover:text-white">
                    Access &amp; Expiry
                  </Link>
                </li>
                <li>
                  <Link to="/integrations" className="hover:text-white">
                    Integrations
                  </Link>
                </li>
                <li>
                  <Link to="/reports" className="hover:text-white">
                    Reports
                  </Link>
                </li>
              </ul>
            </div>
            <div>
              <p className="text-[0.9375rem] font-bold text-white">Governance</p>
              <ul className="mt-[0.75rem] text-[0.9375rem] leading-[2.1rem] text-[#CBD5E1]">
                <li>
                  <Link to="/workflows" className="hover:text-white">
                    Workflows
                  </Link>
                </li>
                <li>
                  <Link to="/residue" className="hover:text-white">
                    Residue findings
                  </Link>
                </li>
                <li>
                  <Link to="/login" className="hover:text-white">
                    Sign in
                  </Link>
                </li>
              </ul>
            </div>
          </div>
          <div className="mt-[2.5rem] border-t border-white/15 pt-[1.5rem] text-[0.8125rem] text-[#CBD5E1]">
            User Lifecycle Orchestrator — Single-tenant HR Admin &amp; Manager Console.
          </div>
        </div>
      </footer>
    </div>
  );
}
