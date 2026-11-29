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
    label: 'Overview',
    items: [{ label: 'Dashboard', path: '/dashboard', icon: LayoutDashboard }],
  },
  {
    label: 'Identity',
    items: [
      { label: 'People', path: '/people', icon: Users },
      { label: 'Approvals', path: '/approvals', icon: CheckSquare },
      { label: 'Access & Expiry', path: '/access', icon: KeyRound },
    ],
  },
  {
    label: 'Governance',
    items: [
      { label: 'Workflows', path: '/workflows', icon: GitBranch },
      { label: 'Policies', path: '/policies', icon: ShieldAlert },
      { label: 'Audit Log', path: '/audit', icon: FileSearch },
      { label: 'Residue Findings', path: '/residue', icon: Activity },
    ],
  },
  {
    label: 'Operations',
    items: [
      { label: 'Integrations', path: '/integrations', icon: Plug },
      { label: 'Reports', path: '/reports', icon: BarChart3 },
    ],
  },
];

export interface BreadcrumbPair {
  group: string;
  title: string;
}

const ROUTE_META: Record<string, BreadcrumbPair> = Object.fromEntries(
  NAV_GROUPS.flatMap((group) =>
    group.items.map((item) => [item.path, { group: group.label, title: item.label }]),
  ),
);

/**
 * Resolves group + page title for topbar breadcrumbs.
 */
export function getRouteBreadcrumb(pathname: string): BreadcrumbPair {
  return ROUTE_META[pathname] ?? { group: 'Overview', title: 'Orchestrator' };
}

export function getRouteTitle(pathname: string): string {
  return getRouteBreadcrumb(pathname).title;
}
