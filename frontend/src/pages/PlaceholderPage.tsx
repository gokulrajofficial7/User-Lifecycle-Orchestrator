import { OrchestratorLogoMark } from '@/components/brand/OrchestratorLogo';
import { EmptyState } from '@/components/ui';

export interface PlaceholderPageProps {
  title: string;
  description: string;
}

/**
 * Full-viewport workspace placeholder view for routes awaiting dedicated backend endpoints.
 */
export function PlaceholderPage({ title, description }: PlaceholderPageProps) {
  return (
    <div className="w-full space-y-6">
      <div className="rounded-md border border-border-light bg-surface px-6 py-10 shadow-xs">
        <EmptyState
          icon={<OrchestratorLogoMark size={24} />}
          title={title}
          description={description}
          headingLevel="h1"
          className="border-0 py-6"
        />
      </div>
    </div>
  );
}
