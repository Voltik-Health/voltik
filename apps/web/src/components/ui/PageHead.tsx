import type { ReactNode } from 'react';
import { Link } from 'react-router';

import { ChevronLeftIcon } from '../icons';

type Props = {
  title: string;
  /** Beside the title in the tab of the browser, when the title is not enough. */
  about?: string;
  /** The page above this one. */
  back?: { to: string; label: string };
  /** What the page can switch, at the right. */
  children?: ReactNode;
};

/** The top of every page: its title, which is also the one of the browser's tab, and the way back. */
export function PageHead({ title, about, back, children }: Props) {
  return (
    <header className="page-head">
      <title>{`${title}${about ? ` · ${about}` : ''} | Voltik`}</title>
      {back && (
        <Link className="page-head__back" to={back.to}>
          <ChevronLeftIcon width={20} height={20} />
          {back.label}
        </Link>
      )}
      <h1 tabIndex={-1}>{title}</h1>
      {children}
    </header>
  );
}
