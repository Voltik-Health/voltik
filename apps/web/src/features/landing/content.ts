// Landing copy that is long or repeated. PT-PT, sentence case, no invented
// numbers or testimonials: every claim describes what the product does.

export const heroChecks = [
  { title: 'Previsão a 30 minutos', text: 'avisa antes de a glicemia baixar, não depois' },
  { title: '100% offline', text: 'o sensor liga por Bluetooth e os alertas funcionam sem internet' },
  { title: 'Círculo de cuidado', text: 'a família e os cuidadores recebem os alertas que escolher' },
  { title: 'Teleconsultas', text: 'a equipa clínica acompanha à distância, com relatórios claros' },
];

export const steps = [
  {
    title: 'Ligue o sensor',
    text: 'Emparelhe o sensor contínuo de glicose (CGM) com o telemóvel por Bluetooth. A partir daí, as leituras chegam sozinhas, mesmo sem rede.',
  },
  {
    title: 'A Iris conhece o seu dia',
    text: 'O relógio junta o ritmo cardíaco, os passos e o esforço físico. A Iris cruza tudo com as leituras e com o que comeu.',
  },
  {
    title: 'Recebe o aviso a tempo',
    text: 'Quando a previsão mostra uma descida perigosa, o telemóvel e o relógio avisam cerca de meia hora antes, com o passo seguinte.',
  },
];

export const needs = [
  { title: 'Um sensor contínuo de glicose (CGM)', text: 'com Bluetooth, colocado no braço ou no abdómen.' },
  { title: 'Um telemóvel Android', text: 'a app para iPhone chega depois.' },
  { title: 'Um smartwatch, se tiver', text: 'é opcional, mas dá mais contexto à previsão.' },
];

export type Faq = {
  q: string;
  /** Paragraphs before the list. */
  a: string[];
  list?: string[];
  /** Paragraph after the list. */
  after?: string;
};

export const faqs: Faq[] = [
  {
    q: 'O que é a Voltik?',
    a: [
      'A Voltik é uma plataforma de monitorização contínua da glicose que prevê a glicemia da próxima meia hora e avisa antes de uma hipoglicemia, em vez de esperar que ela aconteça.',
      'Junta quatro peças:',
    ],
    list: [
      'o sensor contínuo de glicose (CGM), que mede a glicose de poucos em poucos minutos;',
      'a app no telemóvel, que recebe as leituras por Bluetooth e dá os avisos;',
      'o relógio, se tiver, que acrescenta o ritmo cardíaco, os passos e o esforço;',
      'a Iris, a assistente que cruza tudo, faz a previsão e explica o que está a acontecer.',
    ],
    after:
      'Família, cuidadores e médicos podem acompanhar, mas só com o seu convite. Os médicos têm também um portal web com relatórios e teleconsultas.',
  },
  {
    q: 'O que é uma hipoglicemia e porque é perigosa?',
    a: [
      'Há hipoglicemia quando a glicose no sangue desce abaixo de 70 mg/dL. Abaixo de 54 mg/dL é considerada grave.',
      'Os primeiros sinais costumam ser tremores, suores, fome, palpitações e dificuldade em concentrar-se. Se não for tratada, pode causar confusão, desmaio e convulsões. É especialmente perigosa a conduzir, a trabalhar com máquinas ou durante o sono, quando os sintomas passam despercebidos.',
      'A regra mais comum é comer 15 g de hidratos de absorção rápida e voltar a medir 15 minutos depois. Siga sempre o plano que combinou com o seu médico.',
    ],
  },
  {
    q: 'Como é que a Voltik prevê a glicemia?',
    a: ['A cada nova leitura do sensor, a Iris recalcula para onde vai a glicemia nos 30 minutos seguintes. Para isso olha para:'],
    list: [
      'a tendência das últimas leituras (se está a subir ou a descer, e a que ritmo);',
      'o esforço físico e o ritmo cardíaco, vindos do relógio;',
      'o que comeu e a insulina que registou na app;',
      'o seu próprio histórico, porque cada pessoa reage de forma diferente.',
    ],
    after:
      'Se a previsão passar abaixo de 70 mg/dL, recebe o aviso com o passo seguinte. A previsão é uma estimativa: se sentir sintomas, confie no que sente e meça.',
  },
  {
    q: 'Em que é que a Voltik é diferente de um alarme de glicose?',
    a: [
      'Os alarmes dos sensores tocam quando o valor já passou o limite, por exemplo quando a glicemia já está abaixo de 70 mg/dL. Nessa altura a hipoglicemia já começou.',
      'A Voltik avisa cerca de 30 minutos antes, quando ainda há tempo para fazer uma pausa, comer qualquer coisa e evitar que aconteça. E diz porquê: por exemplo, porque o turno está a ser mais pesado do que o habitual.',
    ],
  },
  {
    q: 'Preciso de internet para receber os alertas?',
    a: [
      'Não. O sensor liga-se diretamente ao telemóvel por Bluetooth, e a previsão e os alertas acontecem no próprio telemóvel. Funciona numa fábrica, no campo ou no metro.',
      'Os alertas para a família e os cuidadores precisam de rede no seu telemóvel: são enviados assim que houver ligação. Os dados sincronizam com o portal quando a internet volta.',
    ],
  },
  {
    q: 'Preciso de um smartwatch?',
    a: [
      'Não é obrigatório. Sem relógio, a Voltik continua a ler o sensor, a prever e a avisar.',
      'Com relógio, a previsão tem mais contexto (ritmo cardíaco, passos e esforço físico) e os avisos também lhe chegam ao pulso, o que ajuda quando não pode pegar no telemóvel.',
    ],
  },
  {
    q: 'Que sensores e relógios funcionam com a Voltik?',
    a: [
      'A Voltik liga-se a sensores contínuos de glicose com Bluetooth e lê os dados do relógio através das apps de saúde do telemóvel.',
      'A lista de modelos compatíveis é publicada no lançamento. Se quiser saber se o seu sensor vai funcionar, escreva-nos para voltik.startup@gmail.com.',
    ],
  },
  {
    q: 'Como funciona o círculo de cuidado?',
    a: ['É a forma de quem tem diabetes não estar sozinho:'],
    list: [
      'na app, convida um familiar, um cuidador ou o seu médico, e cada convite gera um código;',
      'a pessoa convidada cria conta com esse código;',
      'escolhe que alertas cada pessoa recebe, por exemplo só as descidas durante a noite;',
      'retira o acesso a qualquer momento, sem ter de dar explicações.',
    ],
    after: 'Um cuidador pode acompanhar mais do que uma pessoa na mesma conta.',
  },
  {
    q: 'Quem pode ver os meus valores?',
    a: ['Só quem convidar: família, cuidadores ou a sua equipa clínica. A Voltik também não usa os seus dados para publicidade nem os vende.'],
    list: [
      'Os dados ficam guardados em servidores na União Europeia.',
      'No plano empresarial, a empresa vê apenas números agregados e anónimos, nunca os valores de cada pessoa.',
      'Pode apagar a conta e todos os dados quando quiser.',
    ],
  },
  {
    q: 'A Voltik substitui o meu médico?',
    a: [
      'Não. A Voltik não é um dispositivo médico. Ajuda a perceber mais cedo o que vai acontecer, mas as decisões de tratamento são sempre suas e do seu médico.',
      'A Iris explica tendências e sugere passos simples, como fazer uma pausa ou comer, mas nunca indica doses de insulina. Numa emergência, ligue 112.',
    ],
  },
  {
    q: 'Quanto custa?',
    a: [
      'Há dois planos: o individual, para pessoas com diabetes e as suas famílias, e o empresarial, para clínicas e empresas. Os preços são anunciados no lançamento.',
    ],
  },
  {
    q: 'Como crio conta?',
    a: [
      'Carregue em "Começar agora", diga como vai usar a Voltik (tenho diabetes, cuido de alguém ou sou profissional de saúde) e escolha a conta com que quer entrar: Google, Microsoft, Apple ou Facebook. Não precisa de criar mais uma palavra-passe.',
      'O portal web abre em breve; a app para Android chega primeiro e a de iPhone depois.',
    ],
  },
];

// Founders. To show a photo, put the file in apps/web/public/team/ and set
// `photo` (e.g. '/team/afonso-carvalho.jpg'); a portrait about 800x1000 px
// works best. Without a photo the card shows the initials on the brand gradient.
export const team: { name: string; initials: string; role: string; photo?: string }[] = [
  { name: 'Afonso Carvalho', initials: 'AC', role: 'Co-Founder & Software Engineer' },
  { name: 'Rui Passos', initials: 'RP', role: 'Co-Founder & Software Engineer' },
];
