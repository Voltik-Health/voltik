import { ArrowButtonLink } from '../components/ArrowButtonLink';
import { CheckIcon, CloseIcon, InfoIcon, ShieldIcon, UsersIcon } from '../components/icons';
import { CONTACT_EMAIL } from '../components/SiteFooter';
import './AudiencePage.css';

const subject = 'Plano empresarial Voltik';
const body = [
  'Olá,',
  '',
  'Gostaríamos de saber mais sobre o plano empresarial da Voltik.',
  '',
  'Empresa:',
  'Setor:',
  'Número aproximado de trabalhadores com diabetes:',
  'Nome e contacto:',
].join('\n');
export const BUSINESS_MAILTO = `mailto:${CONTACT_EMAIL}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`;

const checks = [
  { title: 'Menos riscos no turno', text: 'cada trabalhador é avisado antes de a glicemia baixar' },
  { title: 'Privacidade total', text: 'a empresa só vê números agregados e anónimos' },
  { title: 'Lugares à medida', text: 'paga pelos lugares de que precisa' },
  { title: 'Sem instalação', text: 'cada trabalhador usa o próprio telemóvel e sensor' },
];

/** /empresas: how the business plan works. Companies don't self-register: they talk to us first. */
export function BusinessPage() {
  return (
    <>
      <title>Para empresas | Voltik</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="business-title">
          <div>
            <p className="aud__tag">
              <UsersIcon width={18} height={18} /> Plano empresarial
            </p>
            <h1 id="business-title">Proteja quem trabalha com diabetes</h1>
            <p className="aud__lede">
              Na metalurgia, na construção ou em qualquer trabalho físico, uma hipoglicemia a meio do turno é um risco.
              Com o plano empresarial, a empresa oferece a Voltik aos trabalhadores com diabetes, sem nunca ver os
              valores de ninguém.
            </p>
            <div className="aud__actions">
              <ArrowButtonLink href={BUSINESS_MAILTO}>Falar com a equipa</ArrowButtonLink>
              <a className="button button--soft button--large" href="#como-funciona-empresas">
                Como funciona
              </a>
            </div>
          </div>
          <ul className="aud__checks" aria-label="Vantagens do plano empresarial">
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

        <section id="como-funciona-empresas" className="aud__section" aria-labelledby="flow-title">
          <div className="aud__head">
            <h2 id="flow-title">Como funciona</h2>
            <p>A conta da empresa não se cria sozinha: começa sempre por uma conversa connosco.</p>
          </div>
          <ol className="aud__steps">
            <li>
              <b>Fala connosco</b>
              Conte-nos o setor e quantos trabalhadores quer abranger. Preparamos uma proposta.
            </li>
            <li>
              <b>Criamos a conta da empresa</b>
              Com o número de lugares combinado e a duração do contrato.
            </li>
            <li>
              <b>O gestor recebe acesso ao painel</b>
              Uma pessoa da empresa (recursos humanos ou segurança no trabalho) entra com a conta Google ou Microsoft
              da empresa.
            </li>
            <li>
              <b>O gestor gera códigos de convite</b>
              Cada código dá um lugar, tem validade e pode ser revogado enquanto não for usado.
            </li>
            <li>
              <b>Cada trabalhador cria a sua própria conta</b>
              Escolhe &quot;Tenho diabetes&quot; e introduz o código da empresa. O código é um convite: cada
              trabalhador decide se o usa.
            </li>
          </ol>
        </section>

        <section className="aud__section" aria-labelledby="sees-title">
          <div className="aud__head">
            <h2 id="sees-title">O que a empresa vê, e o que nunca vê</h2>
            <p>A confiança dos trabalhadores vem primeiro.</p>
          </div>
          <div className="aud__grid aud__grid--2">
            <article className="aud__card">
              <h3>O painel da empresa mostra</h3>
              <ul className="aud__list aud__list--yes">
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>Quantos lugares estão a ser usados e quantos códigos falta usar.</span>
                </li>
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>Números agregados e anónimos, como o total de alertas por equipa no último mês.</span>
                </li>
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>A gestão dos códigos de convite: gerar, ver o estado e revogar.</span>
                </li>
              </ul>
            </article>
            <article className="aud__card">
              <h3>A empresa nunca vê</h3>
              <ul className="aud__list aud__list--no">
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>Os valores de glicemia de qualquer trabalhador.</span>
                </li>
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>Os alertas, as refeições ou a insulina de uma pessoa em concreto.</span>
                </li>
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>As conversas com a Iris ou com o médico.</span>
                </li>
              </ul>
            </article>
          </div>
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>
              Se o trabalhador sair da empresa, passa para o plano individual e mantém todo o histórico. Os dados são
              dele, não da empresa.
            </span>
          </p>
        </section>

        <section className="aud__section" aria-labelledby="clinics-title">
          <div className="aud__head">
            <h2 id="clinics-title">É uma clínica ou um hospital?</h2>
            <p>
              Cada médico pode criar a sua conta de profissional. Se quer juntar uma equipa clínica inteira, fale
              connosco e tratamos de tudo de uma vez.
            </p>
          </div>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>
              Os preços do plano empresarial são combinados com cada empresa, de acordo com o número de lugares.
            </span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="business-cta">
          <h2 id="business-cta">Vamos falar sobre a sua equipa</h2>
          <p>
            Escreva-nos para <a href={BUSINESS_MAILTO}>{CONTACT_EMAIL}</a>. Respondemos com uma proposta à medida.
          </p>
          <ArrowButtonLink href={BUSINESS_MAILTO}>Falar com a equipa</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
