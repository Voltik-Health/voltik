import type { ReactNode } from 'react';
import { Link } from 'react-router';

import { ChevronRightIcon } from '../icons';

type Props = {
  to: string;
  /** An icon or an avatar, before the text. */
  start?: ReactNode;
  title: string;
  children?: ReactNode;
  /** A state or a figure, after the text. */
  end?: ReactNode;
};

/** A line of a list that opens a page. */
export function RowLink({ to, start, title, children, end }: Props) {
  return (
    <Link className="row row--link" to={to}>
      {start}
      <span className="row__text">
        <strong>{title}</strong>
        {children && <span>{children}</span>}
      </span>
      {end}
      <ChevronRightIcon className="row__go" />
    </Link>
  );
}
