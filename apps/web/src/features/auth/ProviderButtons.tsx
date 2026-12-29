import { useEffect, useEffectEvent, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';

import { api, ApiError, NetworkError } from '../../api/client';
import type { Session } from '../../api/types';
import { AppleIcon, FacebookIcon, GoogleIcon, InfoIcon, MicrosoftIcon } from '../../components/icons';
import { useCopy, type Localized } from '../i18n/useLocale';
import { useSession } from '../session/sessionContext';
import { isAnswer, tokenFrom } from './answer';
import { takeAttempt, type Provider } from './attempt';
import { saveChoice, type Choice } from './choice';
import { googleAddress } from './google';
import { microsoftAddress } from './microsoft';

type Notice = { strong: string; rest: string };

const NAME: Record<Provider, string> = { google: 'Google', microsoft: 'Microsoft' };

const pt = {
  continueWith: (provider: string) => `Continuar com ${provider}`,
  entering: 'A entrar…',
  unavailable: (signup: boolean, provider: string): Notice => ({
    strong: `${signup ? 'Criar conta' : 'Entrar'} com ${provider} encontra-se atualmente indisponível.`,
    rest: 'Por agora, use o Google ou a Microsoft.',
  }),
  emailInUse: { strong: 'Este email já tem conta na Voltik.', rest: 'Entre com o serviço que usou da primeira vez.' },
  disabled: {
    strong: 'Esta conta está desativada.',
    rest: 'Se pediu para apagar a conta, ela é apagada de vez ao fim de 30 dias. Fale connosco se foi engano.',
  },
  offline: { strong: 'Sem ligação à internet.', rest: 'Verifique a ligação e tente novamente.' },
  failed: { strong: 'Não foi possível entrar.', rest: 'Tente novamente daqui a pouco.' },
};

const en: typeof pt = {
  continueWith: (provider) => `Continue with ${provider}`,
  entering: 'Signing in…',
  unavailable: (signup, provider) => ({
    strong: `${signup ? 'Creating an account' : 'Signing in'} with ${provider} is not available yet.`,
    rest: 'For now, use Google or Microsoft.',
  }),
  emailInUse: { strong: 'This email already has a Voltik account.', rest: 'Sign in with the service you used the first time.' },
  disabled: {
    strong: 'This account is disabled.',
    rest: 'If you asked to delete the account, it is erased for good after 30 days. Contact us if this was a mistake.',
  },
  offline: { strong: 'No internet connection.', rest: 'Check the connection and try again.' },
  failed: { strong: 'Could not sign in.', rest: 'Try again in a moment.' },
};

const copy: Localized<typeof pt> = { pt, en };

/**
 * The four ways in. Google and Microsoft sign in on their own pages and come back
 * with an ID token, which the API exchanges for a Voltik session. Apple and
 * Facebook are not available yet.
 */
export function ProviderButtons({ signup, choice }: { signup: boolean; choice: Choice }) {
  const t = useCopy(copy);
  const { signIn, request } = useSession();
  const navigate = useNavigate();
  const { hash } = useLocation();
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice | null>(null);

  async function leaveFor(provider: Provider) {
    setBusy(true);
    saveChoice(choice);
    location.assign(provider === 'google' ? googleAddress() : await microsoftAddress());
  }

  async function enter() {
    const attempt = takeAttempt();
    if (!attempt) return setNotice(t.failed); // the sign-in started in another tab
    setBusy(true);
    try {
      const id_token = await tokenFrom(hash, attempt);
      if (id_token) signIn(await api<Session>(request, `/v1/auth/${attempt.provider}`, { method: 'POST', body: { id_token } }));
    } catch (error) {
      setNotice(noticeFor(error, NAME[attempt.provider]));
    } finally {
      setBusy(false);
    }
  }

  function noticeFor(error: unknown, provider: string): Notice {
    if (error instanceof NetworkError) return t.offline;
    if (!(error instanceof ApiError)) return t.failed;
    if (error.code === 'email_in_use') return t.emailInUse;
    if (error.code === 'account_disabled' || error.code === 'account_pending_deletion') return t.disabled;
    if (error.code === 'provider_unavailable') return t.unavailable(signup, provider);
    return t.failed;
  }

  // Back from Google or Microsoft. The answer in the address works once, so this runs
  // once, also in development, where React runs every effect twice.
  const handled = useRef(false);
  const finish = useEffectEvent(() => {
    void enter();
    navigate({ hash: '' }, { replace: true });
  });
  useEffect(() => {
    if (handled.current || !isAnswer(hash)) return;
    handled.current = true;
    finish();
  }, [hash]);

  // With the Back button, the browser can show this page exactly as it was left: busy.
  useEffect(() => {
    const show = (event: PageTransitionEvent) => {
      if (event.persisted) setBusy(false);
    };
    window.addEventListener('pageshow', show);
    return () => window.removeEventListener('pageshow', show);
  }, []);

  return (
    <>
      <div className="auth__providers" aria-busy={busy}>
        <button type="button" className="auth__provider" disabled={busy} onClick={() => void leaveFor('google')}>
          <GoogleIcon />
          {t.continueWith('Google')}
        </button>
        <button type="button" className="auth__provider" disabled={busy} onClick={() => void leaveFor('microsoft')}>
          <MicrosoftIcon />
          {t.continueWith('Microsoft')}
        </button>
        {(['Apple', 'Facebook'] as const).map((provider) => (
          <button
            key={provider}
            type="button"
            className="auth__provider auth__provider--later"
            aria-label={t.continueWith(provider)}
            onClick={() => setNotice(t.unavailable(signup, provider))}
          >
            {provider === 'Apple' ? <AppleIcon /> : <FacebookIcon />}
            {provider}
          </button>
        ))}
      </div>

      <div role="status" className="auth__status-slot">
        {busy && <p className="auth__status">{t.entering}</p>}
        {!busy && notice && (
          <p className="auth__status">
            <InfoIcon width={20} height={20} />
            <span>
              <b>{notice.strong}</b> {notice.rest}
            </span>
          </p>
        )}
      </div>
    </>
  );
}
