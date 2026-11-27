// Account types offered at sign-up, from the Android prototype's
// "Criar conta: Como vai usar a Voltik?" screen.
export type RoleId = 'paciente' | 'cuidador' | 'profissional';

export type Role = {
  id: RoleId;
  title: string;
  summary: string;
  /** What this account can do, shown once the role is picked. */
  details: string[];
  /** Optional code asked for this role. */
  code?: { label: string; hint: string; placeholder: string; optional: boolean };
};

export const roles: Role[] = [
  {
    id: 'paciente',
    title: 'Tenho diabetes',
    summary: 'Quero acompanhar a minha glicemia e ser avisado a tempo.',
    details: [
      'Vê a glicemia de agora e a previsão dos próximos 30 minutos.',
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
      'Só vê o que a pessoa escolher partilhar, e ela pode retirar o acesso a qualquer momento.',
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
