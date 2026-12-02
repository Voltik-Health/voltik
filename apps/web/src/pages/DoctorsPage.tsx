import type { ReactNode } from 'react';

import { ArrowButtonLink } from '../components/ArrowButtonLink';
import { CONTACT_EMAIL } from '../components/SiteFooter';
import {
  ClockIcon,
  FileIcon,
  InfoIcon,
  ShieldIcon,
  StethoscopeIcon,
  UsersIcon,
  VideoIcon,
} from '../components/icons';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import { AudienceChecks, AudienceSteps, type Check, type Step } from './AudienceParts';
import './AudiencePage.css';

/** A pre-filled email with what we need to confirm the professional licence. */
function mailto(subject: string, body: string[]) {
  return `mailto:${CONTACT_EMAIL}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body.join('\n'))}`;
}

const pt = {
  title: 'Para médicos | Voltik',
  tag: 'Para profissionais de saúde',
  heading: 'Acompanhe os seus doentes com diabetes entre consultas',
  lede: 'O portal Voltik mostra-lhe a glicemia, as previsões e os alertas dos doentes que o convidam, com relatórios resumidos pela Iris e teleconsultas no mesmo sítio.',
  cta: 'Pedir acesso de profissional',
  mailto: mailto('Acesso de profissional de saúde à Voltik', [
    'Olá,',
    '',
    'Gostaria de ter acesso ao portal clínico da Voltik.',
    '',
    'Nome profissional:',
    'Número da cédula profissional:',
    'Ordem profissional:',
    'Especialidade:',
    'Instituição:',
    'Email da conta Voltik:',
  ]),
  howWeVerify: 'Como entra',
  checksLabel: 'O que o portal oferece',
  checks: [
    { title: 'Entre consultas', text: 'veja como os seus doentes estão, não só no dia da consulta' },
    { title: 'Previsões e alertas', text: 'a mesma previsão experimental a 30 minutos que o doente vê' },
    { title: 'Relatórios da Iris', text: 'tendências resumidas e prontas antes de cada consulta' },
    { title: 'Teleconsultas', text: 'por videochamada, dentro do portal' },
  ] as Check[],
  portalTitle: 'O que encontra no portal',
  portalLede: 'Feito para uma consulta mais curta e mais bem preparada.',
  portal: [
    {
      title: 'Lista de doentes',
      text: 'Todos os doentes que o convidaram, com a glicemia atual, a tendência e quem teve alertas nos últimos dias, para saber a quem dar atenção primeiro.',
    },
    {
      title: 'Histórico e previsões',
      text: 'Leituras do sensor, refeições, insulina registada e atividade do relógio, lado a lado com as previsões da Voltik (experimentais) e os alertas que o doente recebeu.',
    },
    {
      title: 'Relatórios clínicos',
      text: 'A Iris resume as tendências do período (tempo no intervalo, descidas, padrões por hora do dia) num relatório estruturado que pode partilhar ou guardar.',
    },
    {
      title: 'Teleconsultas',
      text: 'Consultas por videochamada com o histórico do doente aberto ao lado, sem trocar de aplicação.',
    },
  ] as Check[],
  portalNote:
    'A Iris resume e sugere, mas as decisões clínicas são sempre suas. Nunca indica doses de insulina, nem ao doente nem a si.',
  connectTitle: 'Como os doentes chegam até si',
  connectLede: 'É sempre o doente que decide partilhar. Nunca vê dados de quem não o convidou.',
  connect: [
    { b: 'O doente convida-o na app', text: 'Na secção Médico da app, gera um código de convite e envia-lho.' },
    { b: 'Introduz o código no portal', text: 'O doente aparece na sua lista, com o histórico que decidiu partilhar.' },
    { b: 'O doente pode retirar o acesso quando quiser', text: 'Nesse momento deixa de ver os dados dele no portal.' },
  ] as Step[],
  verifyTitle: 'Como entra um profissional',
  verifyLede:
    'Os profissionais não se registam sozinhos: é a equipa Voltik que confirma a cédula e ativa o perfil. Até lá, a conta não vê dados de nenhum doente.',
  verify: [
    { b: 'Cria a sua conta', text: 'Com Google, Microsoft, Apple ou Facebook, como qualquer pessoa.' },
    {
      b: 'Escreve-nos',
      text: `Envie para ${CONTACT_EMAIL} o nome profissional, o número da cédula, a especialidade e a instituição.`,
    },
    {
      b: 'Confirmamos a cédula junto da Ordem',
      text: 'Verificamos o nome e a cédula no registo público da Ordem profissional (no caso dos médicos, a pesquisa de médicos da Ordem dos Médicos).',
    },
    {
      b: 'Ativamos o seu perfil de profissional',
      text: 'A partir daí entra no portal clínico e recebe os doentes que o convidarem pela app.',
    },
  ] as Step[],
  verifyNote: 'A cédula e a especialidade só são alteradas pela equipa Voltik.',
  closingTitle: 'Pronto para acompanhar os seus doentes de outra forma?',
  closingText: 'Escreva-nos com a sua cédula profissional. Depois de a confirmarmos, ativamos o seu perfil.',
};

const en: typeof pt = {
  title: 'For doctors | Voltik',
  tag: 'For health professionals',
  heading: 'Follow your patients with diabetes between appointments',
  lede: 'The Voltik portal shows you the glucose, forecasts and alerts of the patients who invite you, with reports summarised by Iris and video consultations in the same place.',
  cta: 'Ask for professional access',
  mailto: mailto('Health professional access to Voltik', [
    'Hello,',
    '',
    'I would like access to the Voltik clinical portal.',
    '',
    'Professional name:',
    'Professional licence number:',
    'Professional council:',
    'Specialty:',
    'Institution:',
    'Email of my Voltik account:',
  ]),
  howWeVerify: 'How to join',
  checksLabel: 'What the portal offers',
  checks: [
    { title: 'Between appointments', text: 'see how your patients are doing, not just on appointment day' },
    { title: 'Forecasts and alerts', text: 'the same experimental 30-minute forecast the patient sees' },
    { title: 'Iris reports', text: 'trends summarised and ready before each appointment' },
    { title: 'Video consultations', text: 'held inside the portal' },
  ],
  portalTitle: 'What you find in the portal',
  portalLede: 'Built for shorter, better-prepared appointments.',
  portal: [
    {
      title: 'Patient list',
      text: 'Every patient who invited you, with their current glucose, the trend and who had alerts in recent days, so you know who needs attention first.',
    },
    {
      title: 'History and forecasts',
      text: 'Sensor readings, meals, logged insulin and watch activity, side by side with Voltik’s (experimental) forecasts and the alerts the patient received.',
    },
    {
      title: 'Clinical reports',
      text: 'Iris summarises the period’s trends (time in range, lows, patterns by time of day) in a structured report you can share or keep.',
    },
    {
      title: 'Video consultations',
      text: 'Appointments by video call with the patient’s history open alongside, without switching apps.',
    },
  ],
  portalNote:
    'Iris summarises and suggests, but clinical decisions are always yours. It never recommends insulin doses, to the patient or to you.',
  connectTitle: 'How patients reach you',
  connectLede: 'The patient always decides to share. You never see data from anyone who has not invited you.',
  connect: [
    { b: 'The patient invites you in the app', text: 'In the app’s Doctor section, they create an invitation code and send it to you.' },
    { b: 'You enter the code in the portal', text: 'The patient appears in your list, with the history they chose to share.' },
    { b: 'The patient can remove your access at any time', text: 'From then on, you no longer see their data in the portal.' },
  ],
  verifyTitle: 'How a professional joins',
  verifyLede:
    'Professionals do not sign themselves up: the Voltik team confirms the licence and activates the profile. Until then, the account sees no patient data.',
  verify: [
    { b: 'Create your account', text: 'With Google, Microsoft, Apple or Facebook, like anyone else.' },
    {
      b: 'Write to us',
      text: `Send your professional name, licence number, specialty and institution to ${CONTACT_EMAIL}.`,
    },
    {
      b: 'We check your licence with your professional council',
      text: 'We confirm your name and licence in the council’s public register (for doctors, the Portuguese Medical Association’s register).',
    },
    {
      b: 'We activate your professional profile',
      text: 'From then on you sign in to the clinical portal and receive the patients who invite you from the app.',
    },
  ],
  verifyNote: 'Only the Voltik team can change the licence or the specialty of a profile.',
  closingTitle: 'Ready to follow your patients in a new way?',
  closingText: 'Write to us with your professional licence. Once we confirm it, we activate your profile.',
};

const copy: Localized<typeof pt> = { pt, en };

/** Same order as `portal`. */
const portalIcons: ReactNode[] = [<UsersIcon />, <ClockIcon />, <FileIcon />, <VideoIcon />];

/**
 * /medicos: what the clinician portal offers and how a professional joins.
 * Professionals don't sign themselves up (SRS UC039): the Voltik team checks
 * the licence and creates the profile for an existing account.
 */
export function DoctorsPage() {
  const t = useCopy(copy);
  return (
    <>
      <title>{t.title}</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="doctors-title">
          <div>
            <p className="aud__tag">
              <StethoscopeIcon width={18} height={18} /> {t.tag}
            </p>
            <h1 id="doctors-title">{t.heading}</h1>
            <p className="aud__lede">{t.lede}</p>
            <div className="aud__actions">
              <ArrowButtonLink href={t.mailto}>{t.cta}</ArrowButtonLink>
              <a className="button button--soft button--large" href="#verificacao">
                {t.howWeVerify}
              </a>
            </div>
          </div>
          <AudienceChecks label={t.checksLabel} items={t.checks} />
        </section>

        <section className="aud__section" aria-labelledby="portal-title">
          <div className="aud__head">
            <h2 id="portal-title">{t.portalTitle}</h2>
            <p>{t.portalLede}</p>
          </div>
          <div className="aud__grid aud__grid--2">
            {t.portal.map((card, i) => (
              <article key={card.title} className="aud__card">
                <span className="aud__icon">{portalIcons[i]}</span>
                <h3>{card.title}</h3>
                <p>{card.text}</p>
              </article>
            ))}
          </div>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>{t.portalNote}</span>
          </p>
        </section>

        <section className="aud__section" aria-labelledby="connect-title">
          <div className="aud__head">
            <h2 id="connect-title">{t.connectTitle}</h2>
            <p>{t.connectLede}</p>
          </div>
          <AudienceSteps steps={t.connect} />
        </section>

        <section id="verificacao" className="aud__section" aria-labelledby="verify-title">
          <div className="aud__head">
            <h2 id="verify-title">{t.verifyTitle}</h2>
            <p>{t.verifyLede}</p>
          </div>
          <AudienceSteps steps={t.verify} />
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>{t.verifyNote}</span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="doctors-cta">
          <h2 id="doctors-cta">{t.closingTitle}</h2>
          <p>{t.closingText}</p>
          <ArrowButtonLink href={t.mailto}>{t.cta}</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
