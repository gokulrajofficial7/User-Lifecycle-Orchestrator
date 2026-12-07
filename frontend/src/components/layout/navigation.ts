import {
  Activity,
  BarChart3,
  Bell,
  CheckSquare,
  ClipboardList,
  FileSearch,
  GitBranch,
  KeyRound,
  LayoutDashboard,
  Plug,
  PlusCircle,
  ShieldAlert,
  UserCheck,
  Users,
  type LucideIcon,
} from 'lucide-react';

import type { UserRole } from '@/stores/authStore';

export interface NavItem {
  label: string;
  path: string;
  icon: LucideIcon;
  roles?: UserRole[];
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
      { label: 'Audit Log', path: '/audit', icon: FileSearch, roles: ['HR_ADMIN'] },
      { label: 'Residue Findings', path: '/residue', icon: Activity },
    ],
  },
  {
    label: 'Operations',
    items: [
      { label: 'Integrations', path: '/integrations', icon: Plug, roles: ['HR_ADMIN'] },
      { label: 'Reports', path: '/reports', icon: BarChart3 },
    ],
  },
];

export const EMPLOYEE_NAV_GROUPS: NavGroup[] = [
  {
    label: 'My Workspace',
    items: [
      { label: 'Dashboard', path: '/employee/dashboard', icon: LayoutDashboard, roles: ['EMPLOYEE'] },
      { label: 'My Profile', path: '/employee/profile', icon: UserCheck, roles: ['EMPLOYEE'] },
      { label: 'My Access', path: '/employee/access', icon: KeyRound, roles: ['EMPLOYEE'] },
    ],
  },
  {
    label: 'Requests & Updates',
    items: [
      { label: 'Request Access', path: '/employee/request-access', icon: PlusCircle, roles: ['EMPLOYEE'] },
      { label: 'My Requests', path: '/employee/requests', icon: ClipboardList, roles: ['EMPLOYEE'] },
      { label: 'Notifications', path: '/employee/notifications', icon: Bell, roles: ['EMPLOYEE'] },
      { label: 'My Activity', path: '/employee/activity', icon: Activity, roles: ['EMPLOYEE'] },
    ],
  },
];

export interface BreadcrumbPair {
  group: string;
  title: string;
}

const ROUTE_META: Record<string, BreadcrumbPair> = Object.fromEntries(
  [...NAV_GROUPS, ...EMPLOYEE_NAV_GROUPS].flatMap((group) =>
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
