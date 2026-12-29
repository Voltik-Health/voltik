import type { ReactNode } from 'react';

import type { Tone } from './Chip';

type Props = {
  tone: Tone;
  title?: string;
  children?: ReactNode;
  actions?: ReactNode;
  /** Read out at once, over whatever is being read. */
  urgent?: boolean;
};

/** A notice across the page: what is happening and what to do about it. */
export function Banner({ tone, title, children, actions, urgent = false }: Props) {
  return (
    <div className={`banner banner--${tone}`} role={urgent ? 'alert' : 'status'}>
      <div>
        {title && <h2>{title}</h2>}
        {children}
      </div>
      {actions && <div className="actions">{actions}</div>}
    </div>
  );
}
