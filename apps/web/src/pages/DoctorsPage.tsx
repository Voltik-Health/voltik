import { ArrowButtonLink } from '../components/ArrowButtonLink';
import {
  CheckIcon,
  ClockIcon,
  FileIcon,
  InfoIcon,
  ShieldIcon,
  StethoscopeIcon,
  UsersIcon,
  VideoIcon,
} from '../components/icons';
import './AudiencePage.css';

const checks = [
  { title: 'Entre consultas', text: 'veja como os seus doentes estão, não só no dia da consulta' },
  { title: 'Previsões e alertas', text: 'a mesma previsão a 30 minutos que o doente recebe' },
  { title: 'Relatórios da Iris', text: 'tendências resumidas e prontas antes de cada consulta' },
  { title: 'Teleconsultas', text: 'por videochamada, dentro do portal' },
];

/** /medicos: what the clinician portal offers and how accounts are verified. */
export function DoctorsPage() {
  return (
    <>
      <title>Para médicos | Voltik</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="doctors-title">
          <div>
            <p className="aud__tag">
              <StethoscopeIcon width={18} height={18} /> Para profissionais de saúde
            </p>
            <h1 id="doctors-title">Acompanhe os seus doentes com diabetes entre consultas</h1>
            <p className="aud__lede">
              O portal Voltik mostra-lhe a glicemia, as previsões e os alertas dos doentes que o convidam, com
              relatórios preparados pela Iris e teleconsultas no mesmo sítio.
            </p>
            <div className="aud__actions">
              <ArrowButtonLink to="/registar?perfil=profissional">Criar conta de profissional</ArrowButtonLink>
              <a className="button button--soft button--large" href="#verificacao">
                Como verificamos
              </a>
            </div>
          </div>
          <ul className="aud__checks" aria-label="O que o portal oferece">
            {checks.map((c) => (
              <li key={c.title}>
                <span className="aud__check">
                  <CheckIcon width={16} height={16} />
                </span>
                <span>
                  <strong>{c.title}</strong>: {c.text}
                </span>
              </li>
            ))}
          </ul>
        </section>

        <section className="aud__section" aria-labelledby="portal-title">
          <div className="aud__head">
            <h2 id="portal-title">O que encontra no portal</h2>
            <p>Feito para uma consulta mais curta e mais bem preparada.</p>
          </div>
          <div className="aud__grid aud__grid--2">
            <article className="aud__card">
              <span className="aud__icon">
                <UsersIcon />
              </span>
              <h3>Lista de doentes</h3>
              <p>
                Todos os doentes que o convidaram, com a glicemia atual, a tendência e quem teve alertas nos últimos
                dias, para saber a quem dar atenção primeiro.
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <ClockIcon />
              </span>
              <h3>Histórico e previsões</h3>
              <p>
                Leituras do sensor, refeições, insulina registada e atividade do relógio, lado a lado com as previsões
                que a Iris fez e os alertas que o doente recebeu.
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <FileIcon />
              </span>
              <h3>Relatórios clínicos</h3>
              <p>
                A Iris resume as tendências do período (tempo no intervalo, descidas, padrões por hora do dia) num
                relatório estruturado que pode partilhar ou guardar.
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <VideoIcon />
              </span>
              <h3>Teleconsultas</h3>
              <p>
                Consultas por videochamada com o histórico do doente aberto ao lado, sem trocar de aplicação.
              </p>
            </article>
          </div>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>
              A Iris resume e sugere, mas as decisões clínicas são sempre suas. Nunca indica doses de insulina, nem ao
              doente nem a si.
            </span>
          </p>
        </section>

        <section className="aud__section" aria-labelledby="connect-title">
          <div className="aud__head">
            <h2 id="connect-title">Como os doentes chegam até si</h2>
            <p>É sempre o doente que decide partilhar. Nunca vê dados de quem não o convidou.</p>
          </div>
          <ol className="aud__steps">
            <li>
              <b>O doente convida-o na app</b>
              Na secção Médico da app, gera um código de convite e envia-lho.
            </li>
            <li>
              <b>Introduz o código no portal</b>
              O doente aparece na sua lista, com o histórico que decidiu partilhar.
            </li>
            <li>
              <b>O doente pode retirar o acesso quando quiser</b>
              Nesse momento deixa de ver os dados dele no portal.
            </li>
          </ol>
        </section>

        <section id="verificacao" className="aud__section" aria-labelledby="verify-title">
          <div className="aud__head">
            <h2 id="verify-title">Verificamos cada profissional</h2>
            <p>
              Para proteger os doentes, nenhuma conta de profissional vê dados antes de confirmarmos a cédula
              profissional.
            </p>
          </div>
          <ol className="aud__steps">
            <li>
              <b>Cria a conta como profissional de saúde</b>
              Com Google, Microsoft, Apple ou Facebook, como qualquer pessoa.
            </li>
            <li>
              <b>Indica a sua cédula profissional</b>
              Nome profissional, número da cédula, especialidade e local de trabalho.
            </li>
            <li>
              <b>A conta fica em verificação</b>
              Pode entrar no portal, mas ainda não recebe doentes nem vê dados.
            </li>
            <li>
              <b>Confirmamos junto da Ordem profissional</b>
              Verificamos o nome e a cédula no registo público da Ordem (no caso dos médicos, a pesquisa de médicos da
              Ordem dos Médicos). Quando estiver confirmado, avisamos por email e a conta fica verificada.
            </li>
          </ol>
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>
              Os doentes veem o selo &quot;Verificado&quot; junto ao seu nome na app. Se a inscrição na Ordem deixar de
              estar ativa, o acesso é suspenso.
            </span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="doctors-cta">
          <h2 id="doctors-cta">Pronto para acompanhar os seus doentes de outra forma?</h2>
          <p>Crie a conta agora. A verificação começa assim que indicar a sua cédula profissional.</p>
          <ArrowButtonLink to="/registar?perfil=profissional">Criar conta de profissional</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
