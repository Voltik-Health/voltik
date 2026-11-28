import { ArrowButtonLink } from '../components/ArrowButtonLink';
import { InfoIcon, ShieldIcon, UsersIcon } from '../components/icons';
import { CONTACT_EMAIL } from '../components/SiteFooter';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import { AudienceChecks, AudienceSteps, SeesNeverSees, type Check, type Step } from './AudienceParts';
import './AudiencePage.css';

/** A pre-filled email, so the company tells us what we need for a proposal. */
function mailto(subject: string, body: string[]) {
  return `mailto:${CONTACT_EMAIL}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body.join('\n'))}`;
}

const pt = {
  title: 'Para empresas | Voltik',
  tag: 'Plano empresarial',
  heading: 'Proteja quem trabalha com diabetes',
  lede: 'Na metalurgia, na construção ou em qualquer trabalho físico, uma hipoglicemia a meio do turno é um risco. Com o plano empresarial, a empresa oferece a Voltik aos trabalhadores com diabetes, sem nunca ver os valores de ninguém.',
  cta: 'Falar com a equipa',
  howItWorks: 'Como funciona',
  mailto: mailto('Plano empresarial Voltik', [
    'Olá,',
    '',
    'Gostaríamos de saber mais sobre o plano empresarial da Voltik.',
    '',
    'Empresa:',
    'Setor:',
    'Número aproximado de trabalhadores com diabetes:',
    'Nome e contacto:',
  ]),
  checksLabel: 'Vantagens do plano empresarial',
  checks: [
    { title: 'Menos riscos no turno', text: 'cada trabalhador é avisado antes de a glicemia baixar' },
    { title: 'Privacidade total', text: 'a empresa só vê números agregados e anónimos' },
    { title: 'Lugares à medida', text: 'paga pelos lugares de que precisa' },
    { title: 'Sem instalação', text: 'cada trabalhador usa o próprio telemóvel e sensor' },
  ] as Check[],
  flowTitle: 'Como funciona',
  flowLede: 'A conta da empresa não se cria sozinha: começa sempre por uma conversa connosco.',
  flow: [
    { b: 'Fala connosco', text: 'Conte-nos o setor e quantos trabalhadores quer abranger. Preparamos uma proposta.' },
    { b: 'Criamos a conta da empresa', text: 'Com o número de lugares combinado e a duração do contrato.' },
    {
      b: 'O gestor recebe acesso ao painel',
      text: 'Uma pessoa da empresa (recursos humanos ou segurança no trabalho) entra com a conta Google ou Microsoft da empresa.',
    },
    {
      b: 'O gestor gera códigos de convite',
      text: 'Cada código dá um lugar, tem validade e pode ser revogado enquanto não for usado.',
    },
    {
      b: 'Cada trabalhador cria a sua própria conta',
      text: 'Escolhe "Tenho diabetes" e introduz o código da empresa. O código é um convite: cada trabalhador decide se o usa.',
    },
  ] as Step[],
  seesTitle: 'O que a empresa vê, e o que nunca vê',
  seesLede: 'A confiança dos trabalhadores vem primeiro.',
  yesTitle: 'O painel da empresa mostra',
  yes: [
    'Quantos lugares estão a ser usados e quantos códigos falta usar.',
    'Números agregados e anónimos, como o total de alertas por equipa no último mês.',
    'A gestão dos códigos de convite: gerar, ver o estado e revogar.',
  ],
  noTitle: 'A empresa nunca vê',
  no: [
    'Os valores de glicemia de qualquer trabalhador.',
    'Os alertas, as refeições ou a insulina de uma pessoa em concreto.',
    'As conversas com a Iris ou com o médico.',
  ],
  seesNote:
    'Se o trabalhador sair da empresa, passa para o plano individual e mantém todo o histórico. Os dados são dele, não da empresa.',
  clinicsTitle: 'É uma clínica ou um hospital?',
  clinicsLede:
    'Cada médico pode criar a sua conta de profissional. Se quer juntar uma equipa clínica inteira, fale connosco e tratamos de tudo de uma vez.',
  pricingNote: 'Os preços do plano empresarial são combinados com cada empresa, de acordo com o número de lugares.',
  closingTitle: 'Vamos falar sobre a sua equipa',
  closingBefore: 'Escreva-nos para',
  closingAfter: 'Respondemos com uma proposta à medida.',
};

const en: typeof pt = {
  title: 'For businesses | Voltik',
  tag: 'Business plan',
  heading: 'Protect the people who work with diabetes',
  lede: 'In metalworking, construction or any physical job, a hypo in the middle of a shift is a risk. With the business plan, the company offers Voltik to employees with diabetes, without ever seeing anyone’s values.',
  cta: 'Talk to the team',
  howItWorks: 'How it works',
  mailto: mailto('Voltik business plan', [
    'Hello,',
    '',
    'We would like to know more about the Voltik business plan.',
    '',
    'Company:',
    'Sector:',
    'Approximate number of employees with diabetes:',
    'Name and contact:',
  ]),
  checksLabel: 'Benefits of the business plan',
  checks: [
    { title: 'Fewer risks on shift', text: 'each employee is warned before their glucose drops' },
    { title: 'Full privacy', text: 'the company only sees aggregated, anonymous figures' },
    { title: 'Seats that fit', text: 'pay for the seats you need' },
    { title: 'Nothing to install', text: 'each employee uses their own phone and sensor' },
  ],
  flowTitle: 'How it works',
  flowLede: 'A company account is never self-service: it always starts with a conversation with us.',
  flow: [
    { b: 'Talk to us', text: 'Tell us your sector and how many employees you want to cover. We prepare a proposal.' },
    { b: 'We create the company account', text: 'With the agreed number of seats and contract length.' },
    {
      b: 'The manager gets access to the dashboard',
      text: 'Someone at the company (HR or health and safety) signs in with the company’s Google or Microsoft account.',
    },
    {
      b: 'The manager creates invitation codes',
      text: 'Each code gives one seat, has an expiry date and can be revoked until it is used.',
    },
    {
      b: 'Each employee creates their own account',
      text: 'They choose "I have diabetes" and enter the company code. The code is an invitation: each employee decides whether to use it.',
    },
  ],
  seesTitle: 'What the company sees, and what it never sees',
  seesLede: 'Employees’ trust comes first.',
  yesTitle: 'The company dashboard shows',
  yes: [
    'How many seats are in use and how many codes are still unused.',
    'Aggregated, anonymous figures, such as the total alerts per team last month.',
    'Invitation code management: create, check status and revoke.',
  ],
  noTitle: 'The company never sees',
  no: [
    'Any employee’s glucose values.',
    'The alerts, meals or insulin of any individual person.',
    'Conversations with Iris or with a doctor.',
  ],
  seesNote:
    'If an employee leaves the company, they move to the individual plan and keep all their history. The data is theirs, not the company’s.',
  clinicsTitle: 'Are you a clinic or a hospital?',
  clinicsLede:
    'Each doctor can create their own professional account. If you want to bring a whole clinical team on board, talk to us and we will set everything up at once.',
  pricingNote: 'Business plan prices are agreed with each company, based on the number of seats.',
  closingTitle: 'Let’s talk about your team',
  closingBefore: 'Write to us at',
  closingAfter: 'We reply with a tailored proposal.',
};

const copy: Localized<typeof pt> = { pt, en };

/** /empresas: how the business plan works. Companies don't self-register: they talk to us first. */
export function BusinessPage() {
  const t = useCopy(copy);
  return (
    <>
      <title>{t.title}</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="business-title">
          <div>
            <p className="aud__tag">
              <UsersIcon width={18} height={18} /> {t.tag}
            </p>
            <h1 id="business-title">{t.heading}</h1>
            <p className="aud__lede">{t.lede}</p>
            <div className="aud__actions">
              <ArrowButtonLink href={t.mailto}>{t.cta}</ArrowButtonLink>
              <a className="button button--soft button--large" href="#como-funciona-empresas">
                {t.howItWorks}
              </a>
            </div>
          </div>
          <AudienceChecks label={t.checksLabel} items={t.checks} />
        </section>

        <section id="como-funciona-empresas" className="aud__section" aria-labelledby="flow-title">
          <div className="aud__head">
            <h2 id="flow-title">{t.flowTitle}</h2>
            <p>{t.flowLede}</p>
          </div>
          <AudienceSteps steps={t.flow} />
        </section>

        <section className="aud__section" aria-labelledby="sees-title">
          <div className="aud__head">
            <h2 id="sees-title">{t.seesTitle}</h2>
            <p>{t.seesLede}</p>
          </div>
          <SeesNeverSees yesTitle={t.yesTitle} yes={t.yes} noTitle={t.noTitle} no={t.no} />
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>{t.seesNote}</span>
          </p>
        </section>

        <section className="aud__section" aria-labelledby="clinics-title">
          <div className="aud__head">
            <h2 id="clinics-title">{t.clinicsTitle}</h2>
            <p>{t.clinicsLede}</p>
          </div>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>{t.pricingNote}</span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="business-cta">
          <h2 id="business-cta">{t.closingTitle}</h2>
          <p>
            {t.closingBefore} <a href={t.mailto}>{CONTACT_EMAIL}</a>. {t.closingAfter}
          </p>
          <ArrowButtonLink href={t.mailto}>{t.cta}</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
