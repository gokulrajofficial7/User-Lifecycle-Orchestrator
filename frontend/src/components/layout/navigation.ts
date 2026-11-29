import {
  Activity,
  BarChart3,
  CheckSquare,
  FileSearch,
  GitBranch,
  KeyRound,
  LayoutDashboard,
  Plug,
  ShieldAlert,
  Users,
  type LucideIcon,
} from 'lucide-react';

export interface NavItem {
  label: string;
  path: string;
  icon: LucideIcon;
}

export interface NavGroup {
  label: string;
  items: NavItem[];
}

export const NAV_GROUPS: NavGroup[] = [
  {
    label: 'Operations',
    items: [
      { label: 'Dashboard', path: '/dashboard', icon: LayoutDashboard },
      { label: 'People', path: '/people', icon: Users },
      { label: 'Approvals', path: '/approvals', icon: CheckSquare },
      { label: 'Access', path: '/access', icon: KeyRound },
    ],
  },
  {
    label: 'Governance',
    items: [
      { label: 'Workflows', path: '/workflows', icon: GitBranch },
      { label: 'Policies', path: '/policies', icon: ShieldAlert },
      { label: 'Audit', path: '/audit', icon: FileSearch },
      { label: 'Residue', path: '/residue', icon: Activity },
    ],
  },
  {
    label: 'Platform',
    items: [
      { label: 'Integrations', path: '/integrations', icon: Plug },
      { label: 'Reports', path: '/reports', icon: BarChart3 },
    ],
  },
];

const ROUTE_TITLES: Record<string, string> = Object.fromEntries(
  NAV_GROUPS.flatMap((group) => group.items.map((item) => [item.path, item.label])),
);

/**
 * Resolves a human-readable page title for the topbar from the current pathname.
 */
export function getRouteTitle(pathname: string): string {
  return ROUTE_TITLES[pathname] ?? 'User Lifecycle Orchestrator';
}
