import { Outlet } from 'react-router-dom';
import { ToastContainer } from '@/components/ui';
import { Sidebar } from './Sidebar';
import { Topbar } from './Topbar';

/**
 * Authenticated application shell with 232px sidebar, topbar, and scrollable main canvas.
 */
export function AppShell() {
  return (
    <div className="flex h-screen overflow-hidden bg-canvas text-primary-text">
      <Sidebar />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar />
        <main className="flex-1 overflow-y-auto p-6">
          <Outlet />
        </main>
      </div>
      <ToastContainer />
    </div>
  );
}
