import { useEffect, useEffectEvent, useRef, useState, useSyncExternalStore } from 'react';

import { GoogleIcon } from '../../components/icons';
import { useLocale } from '../i18n/useLocale';
import { currentTheme, subscribeTheme } from '../theme/theme';
import { GOOGLE_CLIENT_ID } from './config';
import { loadGoogle } from './google';

/** auth.css shows Google's button larger, so that it is as tall as the others. */
const ZOOM = 1.3;

type Props = {
  label: string;
  onToken: (idToken: string) => void;
  onFailure: () => void;
};

/** Google only gives its ID token through its own button. Until it arrives, ours is in its place. */
export function GoogleButton({ label, onToken, onFailure }: Props) {
  const locale = useLocale();
  const theme = useSyncExternalStore(subscribeTheme, currentTheme);
  const slot = useRef<HTMLDivElement>(null);
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');
  const [attempt, setAttempt] = useState(0);
  const giveToken = useEffectEvent(onToken);
  const sayFailure = useEffectEvent(onFailure);

  useEffect(() => {
    let gone = false;
    loadGoogle()
      .then((google) => {
        const parent = slot.current;
        if (gone || !parent) return;
        google.initialize({ client_id: GOOGLE_CLIENT_ID, callback: ({ credential }) => giveToken(credential) });
        parent.replaceChildren();
        google.renderButton(parent, {
          theme: theme === 'dark' ? 'filled_black' : 'outline', shape: 'pill', size: 'large', text: 'continue_with',
          width: Math.min(400, Math.floor(parent.parentElement!.clientWidth / ZOOM)), locale: locale === 'en' ? 'en' : 'pt-PT',
        });
        setState('ready');
      })
      .catch(() => {
        if (gone) return;
        setState('failed');
        if (attempt > 0) sayFailure();
      });
    return () => {
      gone = true;
    };
  }, [locale, theme, attempt]);

  return (
    <div className="auth__google">
      <div ref={slot} hidden={state !== 'ready'} />
      {state !== 'ready' && (
        <button type="button" className="auth__provider" disabled={state === 'loading'} onClick={() => setAttempt((n) => n + 1)}>
          <GoogleIcon />
          {label}
        </button>
      )}
    </div>
  );
}
