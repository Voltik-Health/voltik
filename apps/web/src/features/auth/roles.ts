import type { Localized } from '../i18n/useLocale';

// Account types offered at sign-up, from the Android prototype's
// "Criar conta: Como vai usar a Voltik?" screen.
export type RoleId = 'paciente' | 'cuidador' | 'profissional';

export const ROLE_IDS: RoleId[] = ['paciente', 'cuidador', 'profissional'];

export type Role = {
  id: RoleId;
  title: string;
  summary: string;
  /** What this account can do, shown once the role is picked. */
  details: string[];
  /** Optional code asked for this role. */
  code?: { label: string; hint: string; placeholder: string; optional: boolean };
};

const pt: Role[] = [
  {
    id: 'paciente',
    title: 'Tenho diabetes',
    summary: 'Quero acompanhar a minha glicemia e ser avisado a tempo.',
    details: [
      'Vê a glicemia de agora e a previsão experimental dos próximos 30 minutos.',
      'Recebe os avisos no telemóvel e no relógio, mesmo sem internet.',
      'Pergunta à Iris o que se passa e partilha relatórios com o médico.',
      'Escolhe quem acompanha os seus valores e retira o acesso quando quiser.',
    ],
    code: {
      label: 'Código da empresa (opcional)',
      hint: 'Só se a sua empresa lhe deu um código do plano empresarial.',
      placeholder: 'Ex.: MVALE-7Q4K',
      optional: true,
    },
  },
  {
    id: 'cuidador',
    title: 'Cuido de alguém',
    summary: 'Quero acompanhar um familiar ou alguém de quem cuido.',
    details: [
      'Recebe os alertas da pessoa que acompanha, como a mãe ou a avó que vive sozinha.',
      'Vê se está tudo bem e sabe quando deve ligar ou ir lá.',
      'Pode acompanhar mais do que uma pessoa na mesma conta.',
      'Só vê o que o nível de acesso dado pela pessoa permite, e ela pode retirar o acesso a qualquer momento.',
    ],
    code: {
      label: 'Código de convite',
      hint: 'A pessoa que vai acompanhar envia-lhe este código pela app Voltik. Também o pode introduzir depois.',
      placeholder: 'Ex.: CUID-4F7K',
      optional: true,
    },
  },
  {
    id: 'profissional',
    title: 'Sou profissional de saúde',
    summary: 'Acompanho doentes com diabetes numa clínica ou consultório.',
    details: [
      'Acompanha os doentes entre consultas, com histórico, previsões e relatórios.',
      'Faz teleconsultas por videochamada sem sair do portal.',
      'Recebe só os doentes que o convidam pela app.',
      'A Iris resume as tendências, mas as decisões clínicas são sempre suas.',
    ],
  },
];

const en: Role[] = [
  {
    id: 'paciente',
    title: 'I have diabetes',
    summary: 'I want to keep track of my glucose and be warned in time.',
    details: [
      'See your glucose now and the experimental forecast for the next 30 minutes.',
      'Get alerts on your phone and watch, even without internet.',
      'Ask Iris what is going on and share reports with your doctor.',
      'Choose who follows your values and remove their access whenever you want.',
    ],
    code: {
      label: 'Company code (optional)',
      hint: 'Only if your employer gave you a business plan code.',
      placeholder: 'E.g. MVALE-7Q4K',
      optional: true,
    },
  },
  {
    id: 'cuidador',
    title: 'I care for someone',
    summary: 'I want to look after a relative or someone I care for.',
    details: [
      'Get the alerts of the person you follow, such as a mother or grandmother who lives alone.',
      'See that everything is fine and know when to call or go over.',
      'Follow more than one person with the same account.',
      'You only see what the access level the person gives you allows, and they can remove it at any time.',
    ],
    code: {
      label: 'Invitation code',
      hint: 'The person you will follow sends you this code from the Voltik app. You can also enter it later.',
      placeholder: 'E.g. CUID-4F7K',
      optional: true,
    },
  },
  {
    id: 'profissional',
    title: 'I am a health professional',
    summary: 'I look after patients with diabetes in a clinic or practice.',
    details: [
      'Follow your patients between appointments, with history, forecasts and reports.',
      'Hold video consultations without leaving the portal.',
      'Only receive the patients who invite you from the app.',
      'Iris summarises the trends, but clinical decisions are always yours.',
    ],
  },
];

export const roles: Localized<Role[]> = { pt, en };
