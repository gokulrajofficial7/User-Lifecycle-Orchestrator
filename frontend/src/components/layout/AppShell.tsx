import { useState } from 'react';
import { Outlet } from 'react-router-dom';
import { Sidebar } from './Sidebar';
import { Topbar } from './Topbar';
import { UtilityBar } from './UtilityBar';

/**
 * Full-viewport authenticated shell with fluid rem layout:
 * 15.5rem sidebar + full-width main workspace (left-aligned up to 150rem above 2400px).
 */
export function AppShell() {
  const [sidebarOpen, setSidebarOpen] = useState(false);

  return (
    <div className="flex min-h-screen flex-col bg-canvas text-primary-text">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[80] focus:rounded-[0.5rem] focus:bg-teal-deep focus:px-4 focus:py-2 focus:text-[0.875rem] focus:font-semibold focus:text-surface focus:shadow-float focus:outline-none focus:ring-[3px] focus:ring-teal-soft"
      >
        Skip to main content
      </a>

      <UtilityBar />

      <div className="flex min-h-0 flex-1">
        <Sidebar open={sidebarOpen} onClose={() => setSidebarOpen(false)} />
        <div className="flex min-w-0 flex-1 flex-col">
          <Topbar onOpenSidebar={() => setSidebarOpen(true)} />
          <main
            id="main-content"
            tabIndex={-1}
            className="w-full flex-1 px-[1.5rem] py-[2rem] focus:outline-none lg:px-[clamp(1.5rem,2.2vw,3rem)]"
          >
            <div className="w-full max-w-[150rem]">
              <Outlet />
            </div>
          </main>
        </div>
      </div>
    </div>
  );
}
