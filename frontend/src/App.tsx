import { Routes, Route } from 'react-router-dom';
import { DesignSystemShowcasePage } from '@/pages/dev/DesignSystemShowcasePage';

function HomePage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-canvas">
      <div className="text-center">
        <h1 className="text-2xl font-semibold text-primary-text">User Lifecycle Orchestrator</h1>
        <p className="mt-2 text-secondary-text">Frontend scaffold is ready.</p>
      </div>
    </div>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      {import.meta.env.DEV && (
        <Route path="/dev/design-system" element={<DesignSystemShowcasePage />} />
      )}
    </Routes>
  );
}
