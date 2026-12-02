import { Link } from 'react-router';

import { ArrowRightIcon } from './icons';

/** A main call to action with its own label, styled like "Começar agora". */
export function ArrowButtonLink({ to, href, children }: { to?: string; href?: string; children: string }) {
  const inner = (
    <>
      {children}
      <span className="button__arrow" aria-hidden>
        <ArrowRightIcon width={16} height={16} />
      </span>
    </>
  );
  const className = 'button button--start button--large';
  return to ? (
    <Link to={to} className={className}>
      {inner}
    </Link>
  ) : (
    <a href={href} className={className}>
      {inner}
    </a>
  );
}
