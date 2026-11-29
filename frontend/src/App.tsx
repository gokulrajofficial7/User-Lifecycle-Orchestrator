import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';
import { SessionRestorer } from '@/components/auth/SessionRestorer';
import { AppShell } from '@/components/layout/AppShell';
import { DashboardPage } from '@/pages/DashboardPage';
import { LandingPage } from '@/pages/LandingPage';
import { LoginPage } from '@/pages/LoginPage';
import { PlaceholderPage } from '@/pages/PlaceholderPage';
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
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LoginPage />} />

        {import.meta.env.DEV && (
          <Route path="/dev/design-system" element={<DesignSystemShowcasePage />} />
        )}

        <Route element={<ProtectedRoute />}>
          <Route element={<AppShell />}>
            <Route path="/dashboard" element={<DashboardPage />} />
            <Route
              path="/people"
              element={
                <PlaceholderPage
                  title="People Directory"
                  description="Employee Joiner, Mover, and Leaver lifecycle records."
                />
              }
            />
            <Route
              path="/approvals"
              element={
                <PlaceholderPage
                  title="Approvals Queue"
                  description="Pending access requests and manager sign-offs."
                />
              }
            />
            <Route
              path="/access"
              element={
                <PlaceholderPage
                  title="Access Grants"
                  description="Active entitlements across GitHub, Discord, Email, and Slack."
                />
              }
            />
            <Route
              path="/workflows"
              element={
                <PlaceholderPage
                  title="Lifecycle Workflows"
                  description="Visual orchestration graphs for automated provisioning and revocation."
                />
              }
            />
            <Route
              path="/policies"
              element={
                <PlaceholderPage
                  title="Access Policies"
                  description="Role-based provisioning rules and policy engine configuration."
                />
              }
            />
            <Route
              path="/audit"
              element={
                <PlaceholderPage
                  title="Audit Log"
                  description="Tamper-evident hash-chained governance event ledger."
                />
              }
            />
            <Route
              path="/residue"
              element={
                <PlaceholderPage
                  title="Access Residue"
                  description="Orphaned accounts and post-offboarding entitlement findings."
                />
              }
            />
            <Route
              path="/integrations"
              element={
                <PlaceholderPage
                  title="Integrations"
                  description="Connector configuration for GitHub, Discord, Email, and Slack."
                />
              }
            />
            <Route
              path="/reports"
              element={
                <PlaceholderPage
                  title="Compliance Reports"
                  description="License utilization, SLA metrics, and audit exports."
                />
              }
            />
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </QueryClientProvider>
  );
}
