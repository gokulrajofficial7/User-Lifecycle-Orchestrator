import { EmptyState } from '@/components/ui';

export interface PlaceholderPageProps {
  title: string;
  description: string;
}

/**
 * Clean placeholder view for Day 1 route scaffolding.
 */
export function PlaceholderPage({ title, description }: PlaceholderPageProps) {
  return (
    <div className="mx-auto max-w-4xl">
      <EmptyState title={title} description={description} headingLevel="h1" />
    </div>
  );
}
