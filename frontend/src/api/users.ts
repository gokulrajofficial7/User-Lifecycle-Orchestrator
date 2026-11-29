import { apiFetch } from './client';

export interface ManagerDto {
  id: number;
  name: string;
  email: string;
  role: 'HR_ADMIN' | 'MANAGER';
  active: boolean;
  createdAt: string;
}

export function listManagers(): Promise<ManagerDto[]> {
  return apiFetch<ManagerDto[]>('/api/v1/users/managers');
}
