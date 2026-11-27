import { Link } from 'react-router';

import { ArrowRightIcon } from './icons';

type Props = {
  /** `compact` is the header size (48 px); `large` (56 px) is for page CTAs. */
  size?: 'compact' | 'large';
  className?: string;
  onClick?: () => void;
};

/**
 * "Começar agora": the one call to action across the site. It opens
 * /registar (create an account); /entrar is for people who already have one.
 */
export function StartLink({ size = 'large', className = '', onClick }: Props) {
  return (
    <Link to="/registar" onClick={onClick} className={`button button--start button--${size} ${className}`.trim()}>
      Começar agora
      <span className="button__arrow" aria-hidden>
        <ArrowRightIcon width={16} height={16} />
      </span>
    </Link>
  );
}

/**
 * The header's call to action. On the sign-up page it becomes "Entrar",
 * on the sign-in page "Criar conta"; everywhere else it is "Começar agora".
 */
export function HeaderAuthLink({ pathname, size = 'compact', className = '', onClick }: Props & { pathname: string }) {
  if (pathname === '/registar' || pathname === '/entrar') {
    const toSignIn = pathname === '/registar';
    return (
      <Link
        to={toSignIn ? '/entrar' : '/registar'}
        onClick={onClick}
        className={`button button--soft button--${size} ${className}`.trim()}
      >
        {toSignIn ? 'Entrar' : 'Criar conta'}
      </Link>
    );
  }
  return <StartLink size={size} className={className} onClick={onClick} />;
}
