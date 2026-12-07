import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';
import { SessionRestorer } from '@/components/auth/SessionRestorer';
import { AppShell } from '@/components/layout/AppShell';
import { ToastContainer } from '@/components/ui';
import { AccessPage } from '@/pages/AccessPage';
import { ApprovalsPage } from '@/pages/ApprovalsPage';
import { AuditPage } from '@/pages/AuditPage';
import { DashboardPage } from '@/pages/DashboardPage';
import { IntegrationsPage } from '@/pages/IntegrationsPage';
import { LandingPage } from '@/pages/LandingPage';
import { LoginPage } from '@/pages/LoginPage';
import { PeoplePage } from '@/pages/PeoplePage';
import { PoliciesPage } from '@/pages/PoliciesPage';
import { ReportsPage } from '@/pages/ReportsPage';
import { ResiduePage } from '@/pages/ResiduePage';
import { WorkflowsPage } from '@/pages/WorkflowsPage';
import { EmployeeAccessPage } from '@/pages/employee/EmployeeAccessPage';
import { EmployeeActivityPage } from '@/pages/employee/EmployeeActivityPage';
import { EmployeeDashboardPage } from '@/pages/employee/EmployeeDashboardPage';
import { EmployeeNotificationsPage } from '@/pages/employee/EmployeeNotificationsPage';
import { EmployeeProfilePage } from '@/pages/employee/EmployeeProfilePage';
import { EmployeeRequestAccessPage } from '@/pages/employee/EmployeeRequestAccessPage';
import { EmployeeRequestsPage } from '@/pages/employee/EmployeeRequestsPage';
import { DesignSystemShowcasePage } from '@/pages/dev/DesignSystemShowcasePage';

const appQueryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: false,
      refetchOnWindowFocus: false,
    },
  },
});

export default function App() {
  return (
    <QueryClientProvider client={appQueryClient}>
      <SessionRestorer />
      <ToastContainer />
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LoginPage />} />

        {import.meta.env.DEV && (
          <Route path="/dev/design-system" element={<DesignSystemShowcasePage />} />
        )}

        <Route element={<ProtectedRoute />}>
          <Route element={<AppShell />}>
            <Route element={<ProtectedRoute allowedRoles={['HR_ADMIN', 'MANAGER']} />}>
              <Route path="/dashboard" element={<DashboardPage />} />
              <Route path="/people" element={<PeoplePage />} />
              <Route path="/approvals" element={<ApprovalsPage />} />
              <Route path="/access" element={<AccessPage />} />
              <Route path="/workflows" element={<WorkflowsPage />} />
              <Route path="/policies" element={<PoliciesPage />} />
              <Route path="/residue" element={<ResiduePage />} />
              <Route path="/reports" element={<ReportsPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={['HR_ADMIN']} />}>
              <Route path="/audit" element={<AuditPage />} />
              <Route path="/integrations" element={<IntegrationsPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={['EMPLOYEE']} />}>
              <Route path="/employee/dashboard" element={<EmployeeDashboardPage />} />
              <Route path="/employee/profile" element={<EmployeeProfilePage />} />
              <Route path="/employee/access" element={<EmployeeAccessPage />} />
              <Route path="/employee/request-access" element={<EmployeeRequestAccessPage />} />
              <Route path="/employee/requests" element={<EmployeeRequestsPage />} />
              <Route path="/employee/notifications" element={<EmployeeNotificationsPage />} />
              <Route path="/employee/activity" element={<EmployeeActivityPage />} />
            </Route>
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </QueryClientProvider>
  );
}
