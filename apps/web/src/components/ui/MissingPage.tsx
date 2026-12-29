import type { ReactNode } from 'react';

import { PageHead } from './PageHead';
import { EmptyState } from './states';

type Props = { title: string; back: { to: string; label: string }; icon: ReactNode; children: ReactNode };

/** The page of something that was deleted, or that this person cannot see (any more). */
export function MissingPage({ title, back, icon, children }: Props) {
  return (
    <div className="page">
      <PageHead title={title} back={back} />
      <EmptyState icon={icon} title={title}>
        {children}
      </EmptyState>
    </div>
  );
}
