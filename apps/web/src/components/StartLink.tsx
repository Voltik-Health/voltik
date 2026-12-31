import { Link } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import { useSession } from '../features/session/sessionContext';
import { ArrowRightIcon } from './icons';

const copy: Localized<{ start: string; signIn: string; signUp: string; portal: string }> = {
  pt: { start: 'Começar agora', signIn: 'Entrar', signUp: 'Criar conta', portal: 'Abrir o portal' },
  en: { start: 'Get started', signIn: 'Sign in', signUp: 'Create account', portal: 'Open the portal' },
};

type Props = {
  /** `compact` is the header size (48 px); `large` (56 px) is for page CTAs. */
  size?: 'compact' | 'large';
  className?: string;
  onClick?: () => void;
};

/**
 * "Começar agora": the one call to action across the site. It opens
 * /registar (create an account); /entrar is for people who already have one.
 * Whoever is signed in goes to the portal.
 */
export function StartLink({ size = 'large', className = '', onClick }: Props) {
  const t = useCopy(copy);
  const signedIn = useSession().state.status === 'signedIn';
  return (
    <Link to={signedIn ? '/portal' : '/registar'} onClick={onClick} className={`button button--start button--${size} ${className}`.trim()}>
      {signedIn ? t.portal : t.start}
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
  const t = useCopy(copy);
  if (pathname === '/registar' || pathname === '/entrar') {
    const toSignIn = pathname === '/registar';
    return (
      <Link
        to={toSignIn ? '/entrar' : '/registar'}
        onClick={onClick}
        className={`button button--soft button--${size} ${className}`.trim()}
      >
        {toSignIn ? t.signIn : t.signUp}
      </Link>
    );
  }
  return <StartLink size={size} className={className} onClick={onClick} />;
}
