import { Mail } from 'lucide-react';
import { OrchestratorLogoMark } from '@/components/brand/OrchestratorLogo';
import { cn } from '@/lib/cn';

export interface OrchestratorNetworkDiagramProps {
  compact?: boolean;
  showSubtitles?: boolean;
  className?: string;
}

interface SystemNode {
  name: string;
  subtitle: string;
  positionClass: string;
  dotPositionClass: string;
  icon: React.ReactNode;
}

const SYSTEM_NODES: SystemNode[] = [
  {
    name: 'GitHub',
    subtitle: 'Teams, repos',
    positionClass: 'left-0 top-0',
    dotPositionClass: 'left-[28%] top-[28%]',
    icon: (
      <svg viewBox="0 0 24 24" fill="currentColor" className="h-4 w-4" aria-hidden="true">
        <path d="M12 2C6.477 2 2 6.484 2 12.017c0 4.425 2.865 8.18 6.839 9.504.5.092.682-.217.682-.483 0-.237-.008-.868-.013-1.703-2.782.605-3.369-1.343-3.369-1.343-.454-1.158-1.11-1.466-1.11-1.466-.908-.62.069-.608.069-.608 1.003.07 1.53 1.032 1.53 1.032.892 1.53 2.341 1.088 2.91.832.092-.647.35-1.088.636-1.338-2.22-.253-4.555-1.113-4.555-4.951 0-1.093.39-1.988 1.029-2.688-.103-.253-.446-1.272.098-2.65 0 0 .84-.27 2.75 1.026A9.564 9.564 0 0112 6.844c.85.004 1.705.115 2.504.337 1.909-1.296 2.747-1.027 2.747-1.027.546 1.379.202 2.398.1 2.651.64.7 1.028 1.595 1.028 2.688 0 3.848-2.339 4.695-4.566 4.943.359.309.678.92.678 1.855 0 1.338-.012 2.419-.012 2.747 0 .268.18.58.688.482A10.019 10.019 0 0022 12.017C22 6.484 17.522 2 12 2z" />
      </svg>
    ),
  },
  {
    name: 'Discord',
    subtitle: 'Roles, invites',
    positionClass: 'right-0 top-0',
    dotPositionClass: 'right-[28%] top-[28%]',
    icon: (
      <svg viewBox="0 0 24 24" fill="currentColor" className="h-4 w-4" aria-hidden="true">
        <path d="M20.317 4.37a19.791 19.791 0 00-4.885-1.515.074.074 0 00-.079.037c-.21.375-.444.864-.608 1.25a18.27 18.27 0 00-5.487 0 12.64 12.64 0 00-.617-1.25.077.077 0 00-.079-.037A19.736 19.736 0 003.677 4.37a.07.07 0 00-.032.027C.533 9.046-.32 13.58.099 18.057a.082.082 0 00.031.057 19.9 19.9 0 005.993 3.03.078.078 0 00.084-.028c.462-.63.874-1.295 1.226-1.994.021-.041.001-.09-.041-.106a13.107 13.107 0 01-1.872-.892.077.077 0 01-.008-.128 10.2 10.2 0 00.372-.292.074.074 0 01.077-.01c3.928 1.793 8.18 1.793 12.062 0a.074.074 0 01.078.01c.12.098.246.198.373.292a.077.077 0 01-.006.127 12.299 12.299 0 01-1.873.892.077.077 0 00-.041.107c.36.698.772 1.362 1.225 1.993a.076.076 0 00.084.028 19.839 19.839 0 006.002-3.03.077.077 0 00.032-.054c.5-5.177-.838-9.674-3.549-13.66a.061.061 0 00-.031-.028zM8.02 15.33c-1.183 0-2.157-1.085-2.157-2.419 0-1.333.956-2.419 2.157-2.419 1.21 0 2.176 1.096 2.157 2.42 0 1.333-.956 2.418-2.157 2.418zm7.975 0c-1.183 0-2.157-1.085-2.157-2.419 0-1.333.955-2.419 2.157-2.419 1.21 0 2.176 1.096 2.157 2.42 0 1.333-.946 2.418-2.157 2.418z" />
      </svg>
    ),
  },
  {
    name: 'Email',
    subtitle: 'Approvals, notices',
    positionClass: 'bottom-0 left-0',
    dotPositionClass: 'bottom-[28%] left-[28%]',
    icon: <Mail className="h-4 w-4" aria-hidden="true" />,
  },
  {
    name: 'Slack',
    subtitle: 'Notifications',
    positionClass: 'bottom-0 right-0',
    dotPositionClass: 'bottom-[28%] right-[28%]',
    icon: (
      <svg viewBox="0 0 24 24" fill="currentColor" className="h-4 w-4" aria-hidden="true">
        <path d="M5.042 15.165a2.528 2.528 0 01-2.52 2.523A2.528 2.528 0 010 15.165a2.527 2.527 0 012.522-2.52h2.52v2.52zm1.271 0a2.527 2.527 0 012.521-2.52 2.527 2.527 0 012.521 2.52v6.313A2.528 2.528 0 018.834 24a2.528 2.528 0 01-2.521-2.522v-6.313zM8.834 5.042a2.528 2.528 0 01-2.521-2.52A2.528 2.528 0 018.834 0a2.528 2.528 0 012.521 2.522v2.52H8.834zm0 1.271a2.528 2.528 0 012.521 2.521 2.528 2.528 0 01-2.521 2.521H2.522A2.528 2.528 0 010 8.834a2.528 2.528 0 012.522-2.521h6.312zm10.122 2.521a2.528 2.528 0 012.522-2.521A2.528 2.528 0 0124 8.834a2.528 2.528 0 01-2.522 2.521h-2.522V8.834zm-1.268 0a2.528 2.528 0 01-2.523 2.521 2.527 2.527 0 01-2.52-2.521V2.522A2.527 2.527 0 0115.165 0a2.528 2.528 0 012.523 2.522v6.312zm-2.523 10.122a2.528 2.528 0 012.523 2.522A2.528 2.528 0 0115.165 24a2.527 2.527 0 01-2.52-2.522v-2.522h2.52zm0-1.268a2.527 2.527 0 01-2.52-2.523 2.526 2.526 0 012.52-2.52h6.313A2.527 2.527 0 0124 15.165a2.528 2.528 0 01-2.522 2.523h-6.313z" />
      </svg>
    ),
  },
];

/**
 * Radial connected-systems diagram used on the landing hero and login left panel.
 */
export function OrchestratorNetworkDiagram({
  compact = false,
  showSubtitles = true,
  className,
}: OrchestratorNetworkDiagramProps) {
  return (
    <div
      className={cn(
        'relative mx-auto w-full select-none',
        compact ? 'h-[240px] max-w-[340px]' : 'h-[280px] max-w-[420px]',
        className,
      )}
      aria-label="Orchestrator connected systems architecture"
    >
      {/* Dashed connector lines */}
      <svg
        viewBox="0 0 400 260"
        fill="none"
        className="pointer-events-none absolute inset-0 h-full w-full"
        aria-hidden="true"
      >
        <line
          x1="76"
          y1="48"
          x2="200"
          y2="130"
          className="stroke-border-medium"
          strokeWidth="1.25"
          strokeDasharray="4 4"
        />
        <line
          x1="324"
          y1="48"
          x2="200"
          y2="130"
          className="stroke-border-medium"
          strokeWidth="1.25"
          strokeDasharray="4 4"
        />
        <line
          x1="76"
          y1="212"
          x2="200"
          y2="130"
          className="stroke-border-medium"
          strokeWidth="1.25"
          strokeDasharray="4 4"
        />
        <line
          x1="324"
          y1="212"
          x2="200"
          y2="130"
          className="stroke-border-medium"
          strokeWidth="1.25"
          strokeDasharray="4 4"
        />
      </svg>

      {/* Teal connector dots */}
      {SYSTEM_NODES.map((node) => (
        <span
          key={`${node.name}-dot`}
          aria-hidden="true"
          className={cn(
            'pointer-events-none absolute h-2 w-2 rounded-full bg-status-syncing-dot ring-4 ring-status-syncing-bg',
            node.dotPositionClass,
          )}
        />
      ))}

      {/* Central Orchestrator Core */}
      <div className="absolute left-1/2 top-1/2 flex -translate-x-1/2 -translate-y-1/2 flex-col items-center">
        <div className="flex h-16 w-16 items-center justify-center rounded-full border border-border-light bg-surface shadow-md">
          <OrchestratorLogoMark size={44} />
        </div>
        <span className="mt-[0.5rem] whitespace-nowrap text-[0.9375rem] font-semibold text-primary-text">
          Orchestrator core
        </span>
        {showSubtitles && (
          <span className="whitespace-nowrap text-[0.8125rem] text-secondary-text">
            Policies, approvals, audit
          </span>
        )}
      </div>

      {/* Surrounding system cards */}
      {SYSTEM_NODES.map((node) => (
        <div
          key={node.name}
          className={cn('absolute flex flex-col items-center', node.positionClass)}
        >
          <div className="flex h-[3.5rem] w-[3.5rem] items-center justify-center rounded-[0.75rem] border border-border-light bg-surface text-accent-teal shadow-sm sm:h-[4rem] sm:w-[4rem]">
            {node.icon}
          </div>
          <span className="mt-[0.5rem] text-[0.9375rem] font-semibold text-primary-text">
            {node.name}
          </span>
          {showSubtitles && (
            <span className="text-[0.8125rem] text-secondary-text">{node.subtitle}</span>
          )}
        </div>
      ))}
    </div>
  );
}
