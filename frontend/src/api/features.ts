import { apiFetch } from './client';

export interface PersonSearchItem {
  id: number;
  employeeCode: string;
  name: string;
  email: string;
  department: string;
  jobRole: string;
  status: string;
}

export interface PolicySearchItem {
  id: number;
  name: string;
  trigger: string;
  targetSystem: string;
  entitlementKey: string;
  enabled: boolean;
}

export interface TaskSearchItem {
  id: number;
  employeeId: number;
  employeeName: string;
  targetSystem: string;
  operation: string;
  entitlementKey: string;
  status: string;
}

export interface ApprovalSearchItem {
  id: number;
  employeeId: number;
  employeeName: string;
  lifecycleAction: string;
  status: string;
}

export interface GlobalSearchResponse {
  query: string;
  people: PersonSearchItem[];
  policies: PolicySearchItem[];
  tasks: TaskSearchItem[];
  approvals?: ApprovalSearchItem[];
  totalCount: number;
}

export interface NotificationDto {
  id: number;
  notificationType: string;
  title: string;
  message: string;
  entityType: string;
  entityId: number | null;
  read: boolean;
  createdAt: string;
  readAt: string | null;
}

export function globalSearch(query: string, signal?: AbortSignal): Promise<GlobalSearchResponse> {
  return apiFetch<GlobalSearchResponse>(`/api/v1/search?q=${encodeURIComponent(query)}`, {
    signal,
  });
}

export function listNotifications(): Promise<NotificationDto[]> {
  return apiFetch<NotificationDto[]>('/api/v1/notifications');
}

export function getUnreadNotificationCount(): Promise<{ unreadCount: number }> {
  return apiFetch<{ unreadCount: number }>('/api/v1/notifications/unread-count');
}

export function markNotificationRead(id: number): Promise<NotificationDto> {
  return apiFetch<NotificationDto>(`/api/v1/notifications/${id}/read`, {
    method: 'PATCH',
  });
}

export function markAllNotificationsRead(): Promise<{ updated: number; unreadCount: number }> {
  return apiFetch<{ updated: number; unreadCount: number }>('/api/v1/notifications/read-all', {
    method: 'PATCH',
  });
}

export function markNotificationsBatchRead(
  ids: number[],
): Promise<{ updated: number; unreadCount: number }> {
  return apiFetch<{ updated: number; unreadCount: number }>('/api/v1/notifications/read-batch', {
    method: 'PATCH',
    body: JSON.stringify({ ids }),
  });
}
