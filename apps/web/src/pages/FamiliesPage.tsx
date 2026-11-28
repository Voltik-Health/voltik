import type { ReactNode } from 'react';

import { ArrowButtonLink } from '../components/ArrowButtonLink';
import { BellIcon, ClockIcon, FileIcon, InfoIcon, ShieldIcon, UsersIcon, WifiOffIcon } from '../components/icons';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import { AudienceChecks, AudienceSteps, SeesNeverSees, type Check, type Step } from './AudienceParts';
import './AudiencePage.css';

const pt = {
  title: 'Para famílias e cuidadores | Voltik',
  tag: 'Para famílias e cuidadores',
  heading: 'Saiba que está tudo bem, mesmo à distância',
  lede: 'Quando alguém de quem gosta tem diabetes, a preocupação não desliga. Com a Voltik recebe os alertas que importam, vê se a pessoa já reagiu e sabe quando deve ligar ou ir lá.',
  cta: 'Criar conta de cuidador',
  howItStarts: 'Como começa',
  checksLabel: 'O que a Voltik dá a quem cuida',
  checks: [
    { title: 'Alertas a tempo', text: 'sabe de uma descida prevista antes de ela acontecer' },
    { title: 'Várias pessoas', text: 'acompanhe a mãe, o pai ou a avó na mesma conta' },
    { title: 'Só o que é partilhado', text: 'vê apenas o que cada pessoa autorizou' },
    { title: 'No seu telemóvel', text: 'na app Voltik, com notificações como as da pessoa' },
  ] as Check[],
  startTitle: 'Como começa',
  startLede: 'É sempre a pessoa com diabetes que convida. Ninguém a acompanha sem ela saber.',
  start: [
    { b: 'A pessoa convida-o na app', text: 'Carrega em "Convidar cuidador" e partilha consigo o código que aparece.' },
    {
      b: 'Cria a sua conta como "Cuido de alguém"',
      text: 'Com Google, Microsoft, Apple ou Facebook, e introduz o código. Se ainda não o tiver, pode pô-lo depois.',
    },
    {
      b: 'A pessoa escolhe o que partilha consigo',
      text: 'Por exemplo, só os alertas, ou também a glicemia e os relatórios da Iris. O nível de acesso aparece na ficha de cada pessoa.',
    },
    {
      b: 'Passa a acompanhar',
      text: 'A pessoa aparece em "Acompanhados", com a última leitura e o estado. Para acompanhar outra pessoa, basta um novo código.',
    },
  ] as Step[],
  seeTitle: 'O que vê na app',
  seeLede: 'Tudo pensado para responder a uma pergunta: está tudo bem?',
  see: [
    {
      title: 'Alertas com seguimento',
      text: 'Recebe o aviso de uma descida prevista e, a seguir, o que aconteceu. Por exemplo: "A avó comeu e o valor estabilizou em 102 mg/dL."',
    },
    {
      title: 'Glicemia e últimas horas',
      text: 'Se a pessoa partilhar, vê o valor atual, a tendência e o gráfico das últimas horas, como ela vê no telemóvel dela.',
    },
    {
      title: 'Quando fica sem rede',
      text: 'Mostramos a hora da última leitura recebida. Se o telemóvel da pessoa ficar sem internet, sabe que não é falta de notícias, é falta de rede. Os alertas dela continuam a funcionar.',
    },
    {
      title: 'Relatórios da Iris',
      text: 'Se a pessoa autorizar, lê os mesmos resumos que a Iris prepara para ela, para perceber os padrões da semana.',
    },
  ] as Check[],
  alertTitle: 'Recebeu um alerta. E agora?',
  alertLede: 'Um guia simples. Combine também com a pessoa e o médico dela o que fazer em cada caso.',
  alert: [
    {
      b: 'Leia o alerta com calma',
      text: 'Diz o que está previsto e quando, por exemplo "Risco de hipoglicemia em cerca de 25 minutos". Ainda há tempo.',
    },
    { b: 'Veja se a pessoa já reagiu', text: 'Quando ela carrega em "Já comi", ou o valor começa a subir, aparece-lhe no alerta.' },
    {
      b: 'Se não houver reação, ligue',
      text: 'Um telefonema rápido muitas vezes basta para lembrar a pessoa de fazer uma pausa e comer.',
    },
    {
      b: 'Se a pessoa estiver confusa ou inconsciente, ligue 112',
      text: 'Não lhe dê nada de comer ou beber pela boca se não estiver acordada.',
    },
  ] as Step[],
  privacyTitle: 'A privacidade de quem acompanha',
  privacyLede: 'Acompanhar é um apoio, não uma vigilância.',
  yesTitle: 'Pode ver',
  yes: [
    'Os alertas que a pessoa escolheu partilhar consigo.',
    'A glicemia e os relatórios, se ela autorizar.',
    'A hora da última leitura recebida.',
  ],
  noTitle: 'Nunca vê',
  no: [
    'Nada que a pessoa não tenha decidido partilhar.',
    'As conversas dela com a Iris ou com o médico.',
    'Os dados da pessoa depois de ela lhe retirar o acesso.',
  ],
  revokeNote: 'A pessoa de quem cuida pode retirar-lhe o acesso a qualquer momento, sem ter de dar explicações.',
  deviceNote: 'A Voltik não é um dispositivo médico e não substitui o acompanhamento médico da pessoa de quem cuida.',
  closingTitle: 'Fique mais perto de quem gosta',
  closingText: 'Crie a sua conta de cuidador. Quando a pessoa lhe enviar o código, passa a acompanhá-la.',
};

const en: typeof pt = {
  title: 'For families and caregivers | Voltik',
  tag: 'For families and caregivers',
  heading: 'Know that all is well, even from afar',
  lede: 'When someone you love has diabetes, the worry never switches off. With Voltik you get the alerts that matter, see whether the person has already reacted and know when to call or go over.',
  cta: 'Create a caregiver account',
  howItStarts: 'How it starts',
  checksLabel: 'What Voltik gives caregivers',
  checks: [
    { title: 'Alerts in time', text: 'hear about a predicted drop before it happens' },
    { title: 'Several people', text: 'follow your mother, father or grandmother with one account' },
    { title: 'Only what is shared', text: 'see only what each person has allowed' },
    { title: 'On your phone', text: 'in the Voltik app, with notifications just like theirs' },
  ],
  startTitle: 'How it starts',
  startLede: 'The person with diabetes always sends the invitation. Nobody follows them without their knowledge.',
  start: [
    { b: 'The person invites you in the app', text: 'They tap "Invite caregiver" and share the code that appears with you.' },
    {
      b: 'You create your account as "I care for someone"',
      text: 'With Google, Microsoft, Apple or Facebook, and you enter the code. If you do not have it yet, you can add it later.',
    },
    {
      b: 'The person chooses what to share with you',
      text: 'For example, only the alerts, or also their glucose and Iris reports. The access level shows on each person’s profile.',
    },
    {
      b: 'You start following them',
      text: 'The person appears under "Following", with their last reading and status. To follow someone else, you just need a new code.',
    },
  ],
  seeTitle: 'What you see in the app',
  seeLede: 'Everything designed to answer one question: is everything all right?',
  see: [
    {
      title: 'Alerts with follow-up',
      text: 'You get the warning about a predicted drop and then what happened next. For example: "Grandma has eaten and her glucose settled at 102 mg/dL."',
    },
    {
      title: 'Glucose and recent hours',
      text: 'If the person shares it, you see their current value, the trend and the chart of the last few hours, just as they see it on their phone.',
    },
    {
      title: 'When they lose signal',
      text: 'We show the time of the last reading received. If the person’s phone loses internet, you know it is not a lack of news, just a lack of signal. Their own alerts keep working.',
    },
    {
      title: 'Iris reports',
      text: 'If the person allows it, you read the same summaries Iris prepares for them, to understand the week’s patterns.',
    },
  ],
  alertTitle: 'You got an alert. What now?',
  alertLede: 'A simple guide. Also agree with the person and their doctor on what to do in each case.',
  alert: [
    {
      b: 'Read the alert calmly',
      text: 'It says what is predicted and when, for example "Risk of a hypo in about 25 minutes". There is still time.',
    },
    { b: 'Check whether the person has reacted', text: 'When they tap "I’ve eaten", or their glucose starts to rise, you see it in the alert.' },
    {
      b: 'If there is no reaction, call',
      text: 'A quick phone call is often enough to remind the person to take a break and eat.',
    },
    {
      b: 'If the person is confused or unconscious, call 112',
      text: 'Do not give them anything to eat or drink by mouth if they are not awake.',
    },
  ],
  privacyTitle: 'Privacy for the person you follow',
  privacyLede: 'Following someone is support, not surveillance.',
  yesTitle: 'You can see',
  yes: [
    'The alerts the person chose to share with you.',
    'Their glucose and reports, if they allow it.',
    'The time of the last reading received.',
  ],
  noTitle: 'You never see',
  no: [
    'Anything the person has not decided to share.',
    'Their conversations with Iris or with their doctor.',
    'The person’s data after they remove your access.',
  ],
  revokeNote: 'The person you care for can remove your access at any time, with no explanation needed.',
  deviceNote: 'Voltik is not a medical device and does not replace the medical care of the person you look after.',
  closingTitle: 'Stay closer to the people you love',
  closingText: 'Create your caregiver account. When the person sends you their code, you start following them.',
};

const copy: Localized<typeof pt> = { pt, en };

/** Same order as `see`. */
const seeIcons: ReactNode[] = [<BellIcon />, <ClockIcon />, <WifiOffIcon />, <FileIcon />];

/** /familias: for relatives and caregivers who follow someone with diabetes. */
export function FamiliesPage() {
  const t = useCopy(copy);
  return (
    <>
      <title>{t.title}</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="families-title">
          <div>
            <p className="aud__tag">
              <UsersIcon width={18} height={18} /> {t.tag}
            </p>
            <h1 id="families-title">{t.heading}</h1>
            <p className="aud__lede">{t.lede}</p>
            <div className="aud__actions">
              <ArrowButtonLink to="/registar?perfil=cuidador">{t.cta}</ArrowButtonLink>
              <a className="button button--soft button--large" href="#como-comeca">
                {t.howItStarts}
              </a>
            </div>
          </div>
          <AudienceChecks label={t.checksLabel} items={t.checks} />
        </section>

        <section id="como-comeca" className="aud__section" aria-labelledby="start-title">
          <div className="aud__head">
            <h2 id="start-title">{t.startTitle}</h2>
            <p>{t.startLede}</p>
          </div>
          <AudienceSteps steps={t.start} />
        </section>

        <section className="aud__section" aria-labelledby="see-title">
          <div className="aud__head">
            <h2 id="see-title">{t.seeTitle}</h2>
            <p>{t.seeLede}</p>
          </div>
          <div className="aud__grid aud__grid--2">
            {t.see.map((card, i) => (
              <article key={card.title} className="aud__card">
                <span className="aud__icon">{seeIcons[i]}</span>
                <h3>{card.title}</h3>
                <p>{card.text}</p>
              </article>
            ))}
          </div>
        </section>

        <section className="aud__section" aria-labelledby="alert-title">
          <div className="aud__head">
            <h2 id="alert-title">{t.alertTitle}</h2>
            <p>{t.alertLede}</p>
          </div>
          <AudienceSteps steps={t.alert} />
        </section>

        <section className="aud__section" aria-labelledby="never-title">
          <div className="aud__head">
            <h2 id="never-title">{t.privacyTitle}</h2>
            <p>{t.privacyLede}</p>
          </div>
          <SeesNeverSees yesTitle={t.yesTitle} yes={t.yes} noTitle={t.noTitle} no={t.no} />
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>{t.revokeNote}</span>
          </p>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>{t.deviceNote}</span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="families-cta">
          <h2 id="families-cta">{t.closingTitle}</h2>
          <p>{t.closingText}</p>
          <ArrowButtonLink to="/registar?perfil=cuidador">{t.cta}</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
