import { useEffect, useEffectEvent, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';

import { api, ApiError, NetworkError } from '../../api/client';
import type { Session } from '../../api/types';
import { AppleIcon, FacebookIcon, InfoIcon, MicrosoftIcon } from '../../components/icons';
import { useCopy, type Localized } from '../i18n/useLocale';
import { useSession } from '../session/sessionContext';
import { saveChoice, type Choice } from './choice';
import { GoogleButton } from './GoogleButton';
import { isReturn, microsoftAddress, tokenFromMicrosoft } from './microsoft';

type Notice = { strong: string; rest: string };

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
  google: { strong: 'Não foi possível abrir o Google.', rest: 'Verifique a ligação, ou se um bloqueador de anúncios o está a impedir.' },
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
  google: { strong: 'Google could not be opened.', rest: 'Check the connection, or whether an ad blocker is stopping it.' },
  failed: { strong: 'Could not sign in.', rest: 'Try again in a moment.' },
};

const copy: Localized<typeof pt> = { pt, en };

/**
 * The four ways in. Google and Microsoft give an ID token, which the API
 * exchanges for a Voltik session. Apple and Facebook are not available yet.
 */
export function ProviderButtons({ signup, choice }: { signup: boolean; choice: Choice }) {
  const t = useCopy(copy);
  const { signIn, request } = useSession();
  const navigate = useNavigate();
  const { hash } = useLocation();
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice | null>(null);

  async function enter(provider: 'google' | 'microsoft', getToken: () => Promise<string | null>) {
    setBusy(true);
    setNotice(null);
    try {
      const id_token = await getToken();
      if (id_token) signIn(await api<Session>(request, `/v1/auth/${provider}`, { method: 'POST', body: { id_token } }));
    } catch (error) {
      setNotice(noticeFor(error, provider === 'google' ? 'Google' : 'Microsoft'));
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

  async function openMicrosoft() {
    setBusy(true);
    saveChoice(choice);
    location.assign(await microsoftAddress());
  }

  // Back from Microsoft's page. The code in the address works once, so this runs once,
  // also in development, where React runs every effect twice.
  const handled = useRef(false);
  const finishMicrosoft = useEffectEvent(() => {
    navigate({ hash: '' }, { replace: true });
    void enter('microsoft', () => tokenFromMicrosoft(hash));
  });
  useEffect(() => {
    if (handled.current || !isReturn(hash)) return;
    handled.current = true;
    finishMicrosoft();
  }, [hash]);

  return (
    <>
      <div className="auth__providers" aria-busy={busy}>
        <GoogleButton
          label={t.continueWith('Google')}
          onToken={(token) => {
            saveChoice(choice);
            void enter('google', () => Promise.resolve(token));
          }}
          onFailure={() => setNotice(t.google)}
        />
        <button type="button" className="auth__provider" disabled={busy} onClick={() => void openMicrosoft()}>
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
