import { useId, useState, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router';

import {
  AppleIcon,
  CheckIcon,
  FacebookIcon,
  GoogleIcon,
  HeartPulseIcon,
  InfoIcon,
  MicrosoftIcon,
  ShieldIcon,
  StethoscopeIcon,
  UsersIcon,
  VoltikMark,
} from '../components/icons';
import { CONTACT_EMAIL } from '../components/SiteFooter';
import { ROLE_IDS, roles, type RoleId } from '../features/auth/roles';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import './AuthPage.css';

type Mode = 'signup' | 'signin';
type Provider = 'Google' | 'Microsoft' | 'Apple' | 'Facebook';

const providers: { name: Provider; icon: ReactNode }[] = [
  { name: 'Google', icon: <GoogleIcon /> },
  { name: 'Microsoft', icon: <MicrosoftIcon /> },
  { name: 'Apple', icon: <AppleIcon /> },
  { name: 'Facebook', icon: <FacebookIcon /> },
];

const roleIcons: Record<RoleId, ReactNode> = {
  paciente: <HeartPulseIcon />,
  cuidador: <UsersIcon />,
  profissional: <StethoscopeIcon />,
};

const pt = {
  titleSignup: 'Criar conta | Voltik',
  titleSignin: 'Entrar | Voltik',
  tabs: 'Conta',
  tabSignup: 'Criar conta',
  tabSignin: 'Entrar',
  headingSignup: 'Criar conta na Voltik',
  headingSignin: 'Entrar na Voltik',
  ledeSignup: 'Diga-nos como vai usar a Voltik. Depois escolhe a conta com que quer entrar, sem criar palavra-passe.',
  ledeSignin: 'Bem-vindo de volta. Entre com a mesma conta que usou para se registar.',
  rolesLegend: 'Como vai usar a Voltik?',
  detailsTitle: 'Com esta conta:',
  pro: {
    verifyStrong: 'O perfil de profissional é ativado pela equipa Voltik.',
    verifyBefore: 'Crie a conta e escreva-nos com a sua cédula profissional para',
    verifyAfter:
      '. Depois de a confirmarmos junto da Ordem, ativamos o perfil. Até lá, a conta não vê dados de nenhum doente.',
    learnMore: 'Saber mais',
  },
  providersSignup: 'Criar conta com',
  providersSignin: 'Entrar com',
  continueWith: (p: string) => `Continuar com ${p}`,
  unavailable: (signup: boolean, p: string) =>
    `${signup ? 'Criar conta' : 'Entrar'} com ${p} encontra-se atualmente indisponível.`,
  opensSoon: 'O portal da Voltik abre em breve.',
  haveAccount: 'Já tem conta?',
  noAccount: 'Ainda não tem conta?',
  businessAsk: 'É uma empresa ou clínica?',
  businessLink: 'Veja como funciona o plano empresarial',
  legal: (terms: ReactNode, privacy: ReactNode) => (
    <>
      Ao criar conta, aceita os {terms} e a {privacy}.
    </>
  ),
  terms: 'Termos e condições',
  privacy: 'Política de privacidade',
  asideTitle: 'Como funciona o círculo de cuidado',
  asideLede:
    'A Voltik foi pensada para não estar sozinho. Quem tem diabetes decide quem o acompanha e o que cada pessoa pode ver.',
  careSteps: [
    { strong: 'A pessoa com diabetes cria a conta', rest: 'e liga o sensor ao telemóvel.' },
    {
      strong: 'Convida quem quiser na app',
      rest: ': um familiar, um cuidador ou o seu médico. Cada convite gera um código.',
    },
    {
      strong: 'Quem é convidado cria conta com esse código',
      rest: 'e passa a receber os alertas, com o nível de acesso que a pessoa escolheu.',
    },
    { strong: 'O acesso pode ser retirado a qualquer momento', rest: ', sem ter de dar explicações.' },
  ],
  asideBusiness:
    'No plano empresarial, a empresa só gere lugares e códigos: não sabe quem os usa e não vê nenhum dado de saúde.',
  asideDeviceStrong: 'A Voltik não é um dispositivo médico',
  asideDeviceRest: 'e não substitui o seu médico. Numa emergência, ligue 112.',
};

const en: typeof pt = {
  titleSignup: 'Create account | Voltik',
  titleSignin: 'Sign in | Voltik',
  tabs: 'Account',
  tabSignup: 'Create account',
  tabSignin: 'Sign in',
  headingSignup: 'Create your Voltik account',
  headingSignin: 'Sign in to Voltik',
  ledeSignup: 'Tell us how you will use Voltik. Then choose the account you want to sign in with, with no new password.',
  ledeSignin: 'Welcome back. Sign in with the same account you used to register.',
  rolesLegend: 'How will you use Voltik?',
  detailsTitle: 'With this account:',
  pro: {
    verifyStrong: 'The Voltik team activates professional profiles.',
    verifyBefore: 'Create your account and send us your professional licence at',
    verifyAfter:
      '. Once we confirm it with your professional council, we activate the profile. Until then, the account sees no patient data.',
    learnMore: 'Learn more',
  },
  providersSignup: 'Create account with',
  providersSignin: 'Sign in with',
  continueWith: (p: string) => `Continue with ${p}`,
  unavailable: (signup: boolean, p: string) =>
    `${signup ? 'Creating an account' : 'Signing in'} with ${p} is not available yet.`,
  opensSoon: 'The Voltik portal opens soon.',
  haveAccount: 'Already have an account?',
  noAccount: 'No account yet?',
  businessAsk: 'Are you a company or clinic?',
  businessLink: 'See how the business plan works',
  legal: (terms: ReactNode, privacy: ReactNode) => (
    <>
      By creating an account, you accept the {terms} and the {privacy}.
    </>
  ),
  terms: 'Terms and conditions',
  privacy: 'Privacy policy',
  asideTitle: 'How the care circle works',
  asideLede:
    'Voltik is designed so you are not on your own. The person with diabetes decides who follows them and what each person can see.',
  careSteps: [
    { strong: 'The person with diabetes creates the account', rest: 'and pairs the sensor with their phone.' },
    {
      strong: 'They invite whoever they want in the app',
      rest: ': a relative, a caregiver or their doctor. Each invitation creates a code.',
    },
    {
      strong: 'The invited person creates an account with that code',
      rest: 'and starts getting the alerts, with the access level the person chose.',
    },
    { strong: 'Access can be removed at any time', rest: ', with no explanation needed.' },
  ],
  asideBusiness:
    'On the business plan, the company only manages seats and codes: it never knows who uses them and sees no health data.',
  asideDeviceStrong: 'Voltik is not a medical device',
  asideDeviceRest: 'and does not replace your doctor. In an emergency, call 112.',
};

const copy: Localized<typeof pt> = { pt, en };

/**
 * /registar ("Começar agora") and /entrar. Accounts only use external
 * providers (Google, Microsoft, Apple, Facebook), so there is no password.
 * None is live yet: DVT-83 wires Google first. Until then each button says
 * so, and nothing typed here leaves the page.
 */
export function AuthPage({ mode }: { mode: Mode }) {
  const t = useCopy(copy);
  const roleList = useCopy(roles);
  const signup = mode === 'signup';
  // /registar?perfil=profissional (from /medicos) opens with that profile picked.
  const [params] = useSearchParams();
  const requested = params.get('perfil');
  const defaultRole: RoleId = ROLE_IDS.includes(requested as RoleId) ? (requested as RoleId) : 'paciente';
  const [pickedRole, setPickedRole] = useState<{ key: string | null; role: RoleId } | null>(null);
  const role: RoleId = pickedRole?.key === requested ? pickedRole.role : defaultRole;
  const setRole = (next: RoleId) => setPickedRole({ key: requested, role: next });

  const [chosenState, setChosenState] = useState<{ mode: Mode; provider: Provider } | null>(null);
  const chosen: Provider | null = chosenState?.mode === mode ? chosenState.provider : null;
  const setChosen = (provider: Provider | null) => setChosenState(provider ? { mode, provider } : null);
  const codeId = useId();
  const codeHintId = useId();
  const selected = roleList.find((r) => r.id === role)!;

  return (
    <>
      <title>{signup ? t.titleSignup : t.titleSignin}</title>

      <div className="auth">
        <section className="auth__card" aria-labelledby="auth-title">
          <nav className="auth__tabs" aria-label={t.tabs}>
            <Link to="/registar" aria-current={signup ? 'page' : undefined}>
              {t.tabSignup}
            </Link>
            <Link to="/entrar" aria-current={signup ? undefined : 'page'}>
              {t.tabSignin}
            </Link>
          </nav>

          <h1 id="auth-title">{signup ? t.headingSignup : t.headingSignin}</h1>
          <p className="auth__lede">{signup ? t.ledeSignup : t.ledeSignin}</p>

          {signup && (
            <>
              <fieldset className="auth__roles">
                <legend>{t.rolesLegend}</legend>
                {roleList.map((r) => (
                  <label key={r.id} className="role-option">
                    <input
                      type="radio"
                      name="role"
                      value={r.id}
                      checked={role === r.id}
                      onChange={() => {
                        setRole(r.id);
                        setChosen(null);
                      }}
                    />
                    <span className="role-option__icon" aria-hidden>
                      {roleIcons[r.id]}
                    </span>
                    <span className="role-option__text">
                      <b>{r.title}</b>
                      <small>{r.summary}</small>
                    </span>
                    <span className="role-option__check" aria-hidden>
                      <CheckIcon width={16} height={16} />
                    </span>
                  </label>
                ))}
              </fieldset>

              <div className="auth__details">
                <p className="auth__details-title">{t.detailsTitle}</p>
                <ul>
                  {selected.details.map((d) => (
                    <li key={d}>
                      <CheckIcon width={18} height={18} />
                      <span>{d}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {selected.code && (
                <div className="auth__field">
                  <label htmlFor={codeId}>{selected.code.label}</label>
                  <input
                    id={codeId}
                    name="code"
                    autoComplete="off"
                    autoCapitalize="characters"
                    spellCheck={false}
                    placeholder={selected.code.placeholder}
                    aria-describedby={codeHintId}
                  />
                  <small id={codeHintId}>{selected.code.hint}</small>
                </div>
              )}

              {/* Professionals don't sign themselves up (SRS UC039): the Voltik
                  team checks the licence and activates the profile. */}
              {role === 'profissional' && (
                <div className="auth__pro">
                  <p className="auth__verify">
                    <ShieldIcon width={20} height={20} />
                    <span>
                      <b>{t.pro.verifyStrong}</b> {t.pro.verifyBefore}{' '}
                      <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a>
                      {t.pro.verifyAfter} <Link to="/medicos#verificacao">{t.pro.learnMore}</Link>
                    </span>
                  </p>
                </div>
              )}
            </>
          )}

          <p className="auth__providers-title">{signup ? t.providersSignup : t.providersSignin}</p>
          <div className="auth__providers">
            {providers.map((p) => (
              <button
                key={p.name}
                type="button"
                className="auth__provider"
                aria-label={t.continueWith(p.name)}
                aria-describedby={chosen === p.name ? 'auth-status' : undefined}
                onClick={() => setChosen(p.name)}
              >
                {p.icon}
                {p.name}
              </button>
            ))}
          </div>

          <div role="status" id="auth-status" className="auth__status-slot">
            {chosen && (
              <p className="auth__status">
                <InfoIcon width={20} height={20} />
                <span>
                  <b>{t.unavailable(signup, chosen)}</b> {t.opensSoon}
                </span>
              </p>
            )}
          </div>

          <p className="auth__switch">
            {signup ? (
              <>
                {t.haveAccount} <Link to="/entrar">{t.tabSignin}</Link>
              </>
            ) : (
              <>
                {t.noAccount} <Link to="/registar">{t.tabSignup}</Link>
              </>
            )}
          </p>

          {signup && (
            <p className="auth__business">
              {t.businessAsk} <Link to="/empresas">{t.businessLink}</Link>.
            </p>
          )}

          {signup && (
            <p className="auth__legal">
              {t.legal(<Link to="/termos">{t.terms}</Link>, <Link to="/privacidade">{t.privacy}</Link>)}
            </p>
          )}
        </section>

        <aside className="auth__aside" aria-labelledby="aside-title">
          <VoltikMark size={44} />
          <h2 id="aside-title">{t.asideTitle}</h2>
          <p>{t.asideLede}</p>
          <ol className="care-steps">
            {t.careSteps.map((s) => (
              <li key={s.strong}>
                <b>{s.strong}</b>
                {s.rest.startsWith(',') || s.rest.startsWith(':') ? '' : ' '}
                {s.rest}
              </li>
            ))}
          </ol>
          <p className="auth__aside-note">{t.asideBusiness}</p>
          <p className="auth__aside-note">
            <b>{t.asideDeviceStrong}</b> {t.asideDeviceRest}
          </p>
        </aside>
      </div>
    </>
  );
}
