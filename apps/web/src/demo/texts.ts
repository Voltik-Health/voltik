import type { AccountKey } from './people';

const pt = {
  open: 'Demonstração',
  title: 'Demonstração',
  close: 'Fechar',
  intro: 'Pessoas e valores fictícios. Nada sai deste browser.',
  people: 'Entrar como',
  accounts: {
    manuel: { name: 'Manuel Sousa', about: 'Tem diabetes' },
    ines: { name: 'Inês Sousa', about: 'Acompanha o pai, a avó e um vizinho' },
    ana: { name: 'Ana Ribeiro', about: 'Médica de seis pacientes' },
    nova: { name: 'Rita Moreira', about: 'Conta nova, começa do zero' },
  } satisfies Record<AccountKey, { name: string; about: string }>,
  now: 'agora',
  sensor: 'Simulador de glicemia',
  sensorOf: (name: string) => `Sensor de ${name}`,
  situations: { normal: 'Normal', falling: 'A descer', low: 'Baixa', high: 'Alta', silent: 'Sem sinal' },
  value: 'Escolher o valor',
  use: 'Usar',
  network: 'Ligação ao servidor',
  networks: { normal: 'Normal', slow: 'Lenta', offline: 'Sem internet', error: 'Com erros' },
  codes: 'Códigos para experimentar',
  invite: 'Convite para acompanhar Teresa Lopes',
  company: 'Plano da empresa',
  reset: 'Repor tudo como no início',
};

const en: typeof pt = {
  open: 'Demo',
  title: 'Demo',
  close: 'Close',
  intro: 'Made-up people and values. Nothing leaves this browser.',
  people: 'Sign in as',
  accounts: {
    manuel: { name: 'Manuel Sousa', about: 'Has diabetes' },
    ines: { name: 'Inês Sousa', about: 'Follows her father, her grandmother and a neighbour' },
    ana: { name: 'Ana Ribeiro', about: 'Doctor of six patients' },
    nova: { name: 'Rita Moreira', about: 'New account, starts from scratch' },
  },
  now: 'now',
  sensor: 'Glucose simulator',
  sensorOf: (name) => `Sensor of ${name}`,
  situations: { normal: 'Normal', falling: 'Falling', low: 'Low', high: 'High', silent: 'No signal' },
  value: 'Pick the value',
  use: 'Use',
  network: 'Connection to the server',
  networks: { normal: 'Normal', slow: 'Slow', offline: 'No internet', error: 'With errors' },
  codes: 'Codes to try',
  invite: 'Invite to follow Teresa Lopes',
  company: 'Company plan',
  reset: 'Put everything back as it was',
};

export const demoTexts = { pt, en };
