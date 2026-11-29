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
    name: 'Nome profissional',
    namePlaceholder: 'Ex.: Ana Ribeiro',
    licence: 'Número da cédula profissional',
    licenceHint: 'O número atribuído pela sua Ordem profissional.',
    licencePlaceholder: 'Ex.: 12345',
    specialty: 'Especialidade',
    specialtyPlaceholder: 'Ex.: Endocrinologia',
    workplace: 'Local de trabalho (opcional)',
    workplacePlaceholder: 'Ex.: Unidade de Saúde Familiar de Valongo',
    verifyStrong: 'A sua conta fica em verificação.',
    verifyRest:
      'Confirmamos o nome e a cédula no registo público da sua Ordem profissional. Até lá pode entrar no portal, mas não recebe doentes nem vê dados.',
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
    'A Voltik foi pensada para não estar sozinho. Quem tem diabetes decide quem acompanha os seus valores e que alertas cada pessoa recebe.',
  careSteps: [
    { strong: 'A pessoa com diabetes cria a conta', rest: 'e liga o sensor ao telemóvel.' },
    {
      strong: 'Convida quem quiser na app',
      rest: ': um familiar, um cuidador ou o seu médico. Cada convite gera um código.',
    },
    {
      strong: 'Quem é convidado cria conta com esse código',
      rest: 'e passa a receber os alertas combinados, por exemplo uma descida durante a noite.',
    },
    { strong: 'O acesso pode ser retirado a qualquer momento', rest: ', sem ter de dar explicações.' },
  ],
  asideBusiness:
    'No plano empresarial, a empresa vê apenas números agregados e anónimos. Os valores de cada pessoa nunca lhe aparecem.',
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
    name: 'Professional name',
    namePlaceholder: 'E.g. Ana Ribeiro',
    licence: 'Professional licence number',
    licenceHint: 'The number issued by your professional council.',
    licencePlaceholder: 'E.g. 12345',
    specialty: 'Specialty',
    specialtyPlaceholder: 'E.g. Endocrinology',
    workplace: 'Workplace (optional)',
    workplacePlaceholder: 'E.g. Valongo Family Health Unit',
    verifyStrong: 'Your account will be verified first.',
    verifyRest:
      'We check your name and licence in your professional council’s public register. Until then you can sign in to the portal, but you will not receive patients or see any data.',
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
    'Voltik is designed so you are not on your own. The person with diabetes decides who follows their values and which alerts each person gets.',
  careSteps: [
    { strong: 'The person with diabetes creates the account', rest: 'and pairs the sensor with their phone.' },
    {
      strong: 'They invite whoever they want in the app',
      rest: ': a relative, a caregiver or their doctor. Each invitation creates a code.',
    },
    {
      strong: 'The invited person creates an account with that code',
      rest: 'and starts getting the agreed alerts, for example a drop during the night.',
    },
    { strong: 'Access can be removed at any time', rest: ', with no explanation needed.' },
  ],
  asideBusiness:
    'On the business plan, the company only sees aggregated, anonymous figures. It never sees anyone’s individual values.',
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
  const proNameId = useId();
  const cedulaId = useId();
  const cedulaHintId = useId();
  const specialtyId = useId();
  const workplaceId = useId();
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

              {role === 'profissional' && (
                <div className="auth__pro">
                  <div className="auth__field">
                    <label htmlFor={proNameId}>{t.pro.name}</label>
                    <input id={proNameId} name="professionalName" autoComplete="name" placeholder={t.pro.namePlaceholder} />
                  </div>
                  <div className="auth__field">
                    <label htmlFor={cedulaId}>{t.pro.licence}</label>
                    <input
                      id={cedulaId}
                      name="cedula"
                      inputMode="numeric"
                      autoComplete="off"
                      placeholder={t.pro.licencePlaceholder}
                      aria-describedby={cedulaHintId}
                    />
                    <small id={cedulaHintId}>{t.pro.licenceHint}</small>
                  </div>
                  <div className="auth__field">
                    <label htmlFor={specialtyId}>{t.pro.specialty}</label>
                    <input id={specialtyId} name="specialty" autoComplete="off" placeholder={t.pro.specialtyPlaceholder} />
                  </div>
                  <div className="auth__field">
                    <label htmlFor={workplaceId}>{t.pro.workplace}</label>
                    <input
                      id={workplaceId}
                      name="workplace"
                      autoComplete="organization"
                      placeholder={t.pro.workplacePlaceholder}
                    />
                  </div>
                  <p className="auth__verify">
                    <ShieldIcon width={20} height={20} />
                    <span>
                      <b>{t.pro.verifyStrong}</b> {t.pro.verifyRest} <Link to="/medicos#verificacao">{t.pro.learnMore}</Link>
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
