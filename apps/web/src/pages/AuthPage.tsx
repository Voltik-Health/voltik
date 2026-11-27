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
import { roles, type RoleId } from '../features/auth/roles';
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

/**
 * /registar ("Começar agora") and /entrar. Accounts only use external
 * providers (Google, Microsoft, Apple, Facebook), so there is no password.
 * None is live yet: DVT-83 wires Google first. Until then each button says
 * so, and nothing typed here leaves the page.
 */
export function AuthPage({ mode }: { mode: Mode }) {
  const signup = mode === 'signup';
  // /registar?perfil=profissional (from /medicos) opens with that profile picked.
  const [params] = useSearchParams();
  const requested = params.get('perfil');
  const [role, setRole] = useState<RoleId>(() =>
    roles.some((r) => r.id === requested) ? (requested as RoleId) : 'paciente',
  );
  const [chosen, setChosen] = useState<Provider | null>(null);
  const codeId = useId();
  const codeHintId = useId();
  const proNameId = useId();
  const cedulaId = useId();
  const cedulaHintId = useId();
  const specialtyId = useId();
  const workplaceId = useId();
  const selected = roles.find((r) => r.id === role)!;

  return (
    <>
      <title>{signup ? 'Criar conta | Voltik' : 'Entrar | Voltik'}</title>

      <div className="auth">
        <section className="auth__card" aria-labelledby="auth-title">
          <nav className="auth__tabs" aria-label="Conta">
            <Link to="/registar" aria-current={signup ? 'page' : undefined}>
              Criar conta
            </Link>
            <Link to="/entrar" aria-current={signup ? undefined : 'page'}>
              Entrar
            </Link>
          </nav>

          <h1 id="auth-title">{signup ? 'Criar conta na Voltik' : 'Entrar na Voltik'}</h1>
          <p className="auth__lede">
            {signup
              ? 'Diga-nos como vai usar a Voltik. Depois escolhe a conta com que quer entrar, sem criar palavra-passe.'
              : 'Bem-vindo de volta. Entre com a mesma conta que usou para se registar.'}
          </p>

          {signup && (
            <>
              <fieldset className="auth__roles">
                <legend>Como vai usar a Voltik?</legend>
                {roles.map((r) => (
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
                <p className="auth__details-title">Com esta conta:</p>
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
                    <label htmlFor={proNameId}>Nome profissional</label>
                    <input id={proNameId} name="professionalName" autoComplete="name" placeholder="Ex.: Ana Ribeiro" />
                  </div>
                  <div className="auth__field">
                    <label htmlFor={cedulaId}>Número da cédula profissional</label>
                    <input
                      id={cedulaId}
                      name="cedula"
                      inputMode="numeric"
                      autoComplete="off"
                      placeholder="Ex.: 12345"
                      aria-describedby={cedulaHintId}
                    />
                    <small id={cedulaHintId}>O número atribuído pela sua Ordem profissional.</small>
                  </div>
                  <div className="auth__field">
                    <label htmlFor={specialtyId}>Especialidade</label>
                    <input id={specialtyId} name="specialty" autoComplete="off" placeholder="Ex.: Endocrinologia" />
                  </div>
                  <div className="auth__field">
                    <label htmlFor={workplaceId}>Local de trabalho (opcional)</label>
                    <input
                      id={workplaceId}
                      name="workplace"
                      autoComplete="organization"
                      placeholder="Ex.: Unidade de Saúde Familiar de Valongo"
                    />
                  </div>
                  <p className="auth__verify">
                    <ShieldIcon width={20} height={20} />
                    <span>
                      <b>A sua conta fica em verificação.</b> Confirmamos o nome e a cédula no registo público da
                      sua Ordem profissional. Até lá pode entrar no portal, mas não recebe doentes nem vê dados.{' '}
                      <a href="/medicos#verificacao">Saber mais</a>
                    </span>
                  </p>
                </div>
              )}
            </>
          )}

          <p className="auth__providers-title">{signup ? 'Criar conta com' : 'Entrar com'}</p>
          <div className="auth__providers">
            {providers.map((p) => (
              <button
                key={p.name}
                type="button"
                className="auth__provider"
                aria-label={`Continuar com ${p.name}`}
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
                  <b>{signup ? 'Criar conta' : 'Entrar'} com {chosen} encontra-se atualmente indisponível.</b> O
                  portal da Voltik abre em breve.
                </span>
              </p>
            )}
          </div>

          <p className="auth__switch">
            {signup ? (
              <>
                Já tem conta? <Link to="/entrar">Entrar</Link>
              </>
            ) : (
              <>
                Ainda não tem conta? <Link to="/registar">Criar conta</Link>
              </>
            )}
          </p>

          {signup && (
            <p className="auth__business">
              É uma empresa ou clínica? <Link to="/empresas">Veja como funciona o plano empresarial</Link>.
            </p>
          )}

          {signup && (
            <p className="auth__legal">
              Ao criar conta, aceita os <Link to="/termos">Termos e condições</Link> e a{' '}
              <Link to="/privacidade">Política de privacidade</Link>.
            </p>
          )}
        </section>

        <aside className="auth__aside" aria-labelledby="aside-title">
          <VoltikMark size={44} />
          <h2 id="aside-title">Como funciona o círculo de cuidado</h2>
          <p>
            A Voltik foi pensada para não estar sozinho. Quem tem diabetes decide quem acompanha os seus valores e
            que alertas cada pessoa recebe.
          </p>
          <ol className="care-steps">
            <li>
              <b>A pessoa com diabetes cria a conta</b> e liga o sensor ao telemóvel.
            </li>
            <li>
              <b>Convida quem quiser na app</b>: um familiar, um cuidador ou o seu médico. Cada convite gera um
              código.
            </li>
            <li>
              <b>Quem é convidado cria conta com esse código</b> e passa a receber os alertas combinados, por
              exemplo uma descida durante a noite.
            </li>
            <li>
              <b>O acesso pode ser retirado a qualquer momento</b>, sem ter de dar explicações.
            </li>
          </ol>
          <p className="auth__aside-note">
            No plano empresarial, a empresa vê apenas números agregados e anónimos. Os valores de cada pessoa nunca
            lhe aparecem.
          </p>
          <p className="auth__aside-note">
            <b>A Voltik não é um dispositivo médico</b> e não substitui o seu médico. Numa emergência, ligue 112.
          </p>
        </aside>
      </div>
    </>
  );
}
