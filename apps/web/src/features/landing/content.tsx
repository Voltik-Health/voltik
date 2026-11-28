import type { ReactNode } from 'react';

import type { Localized } from '../i18n/useLocale';

// Landing copy, in Portuguese (the reference) and English. Sentence case, no
// invented numbers or testimonials: every claim describes what the product does.

type Item = { title: string; text: string };
type Lead = { b: string; text: string };

export type Faq = {
  q: string;
  /** Paragraphs before the list. */
  a: string[];
  list?: string[];
  /** Paragraph after the list. */
  after?: string;
};

type LandingCopy = {
  title: string;
  hero: {
    tag: string;
    titleStart: string;
    titleHighlight: string;
    lede: ReactNode;
    seeHow: string;
    checksLabel: string;
    checks: Item[];
  };
  showcase: { heading: string; homeCaption: string; alertCaption: string; facts: { dt: string; dd: string }[] };
  why: {
    title: string;
    lede: string;
    alarmLabel: string;
    alarmTitle: string;
    alarmText: string;
    voltikTitle: string;
    voltikText: string;
    voltikMark: string;
    alarmMark: string;
    caption: string;
  };
  how: {
    title: string;
    lede: string;
    steps: Item[];
    sensorPaired: string;
    lastReading: string;
    stepsCount: string;
    shift: string;
    risk: string;
    riskText: string;
    needsTitle: string;
    needs: Item[];
  };
  features: {
    title: string;
    lede: string;
    forecast: { kicker: string; title: string; text: string };
    offline: { kicker: string; title: string; text: string; banner: string; bannerText: string };
    care: { kicker: string; title: string; text: string; alert: string; alertText: string };
    tele: { kicker: string; title: string; text: string; call: string; when: string; report: string; shared: string };
  };
  iris: {
    title: string;
    role: string;
    text: string;
    note: string;
    chatLabel: string;
    chat: [string, string, string, string];
  };
  audiences: {
    title: string;
    lede: string;
    individualPlan: string;
    individualTitle: string;
    individual: Lead[];
    businessPlan: string;
    businessTitle: string;
    business: Lead[];
  };
  privacy: { title: string; lede: string; items: string[] };
  team: { title: string; lede: string; photoAlt: (name: string) => string };
  closing: { title: string; text: string };
  faqTitle: string;
  faqs: Faq[];
  contact: { title: string; text: string };
};

const pt: LandingCopy = {
  title: 'Voltik: avisamos antes de a glicemia baixar',
  hero: {
    tag: 'Monitorização contínua da glicose',
    titleStart: 'Avisamos antes de',
    titleHighlight: 'a glicemia baixar.',
    lede: (
      <>
        Controlo contínuo da glicose: preditivo, inteligente e humano. Ao contrário das soluções que só avisam quando a
        glicemia já está perigosamente baixa, a <strong>Voltik</strong> cruza as leituras do sensor com o esforço
        físico e a alimentação para <strong>prever hipoglicemias antes de acontecerem</strong>.
      </>
    ),
    seeHow: 'Ver como funciona',
    checksLabel: 'O que a Voltik faz',
    checks: [
      { title: 'Previsão a 30 minutos', text: 'avisa antes de a glicemia baixar, não depois' },
      { title: '100% offline', text: 'o sensor liga por Bluetooth e os alertas funcionam sem internet' },
      { title: 'Círculo de cuidado', text: 'a família e os cuidadores recebem os alertas que escolher' },
      { title: 'Teleconsultas', text: 'a equipa clínica acompanha à distância, com relatórios claros' },
    ],
  },
  showcase: {
    heading: 'A app Voltik',
    homeCaption: '14:40. Tudo bem, mas a glicemia começa a descer.',
    alertCaption: '15:00. A Iris prevê a descida e avisa a tempo.',
    facts: [
      { dt: '30 min', dd: 'de antecedência na previsão da glicemia' },
      { dt: '100% offline', dd: 'leituras e alertas continuam sem internet' },
    ],
  },
  why: {
    title: 'Avisar antes muda tudo',
    lede: 'Há hipoglicemia quando a glicose no sangue desce abaixo de 70 mg/dL. A diferença está no momento em que fica a saber.',
    alarmLabel: 'Alarme tradicional',
    alarmTitle: 'Toca quando a glicemia já está baixa',
    alarmText:
      'Às 15:25 a glicemia passa os 70 mg/dL e o alarme dispara. Os sintomas podem já ter começado e é preciso parar tudo de imediato, a meio do que estiver a fazer.',
    voltikTitle: 'Avisa cerca de 30 minutos antes',
    voltikText:
      'Às 15:00 a Iris vê a descida a chegar e avisa. Há tempo para fazer uma pausa, comer 15 g de hidratos e continuar o dia sem a hipoglicemia acontecer.',
    voltikMark: 'Voltik avisa',
    alarmMark: 'Alarme tradicional',
    caption:
      'Exemplo ilustrativo: a Voltik avisa às 15:00 e o alarme tradicional só às 15:25, quando a glicemia já desceu abaixo de 70 mg/dL. São 25 minutos para agir.',
  },
  how: {
    title: 'Começar é simples',
    lede: 'Três passos, do sensor ao aviso.',
    steps: [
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
    ],
    sensorPaired: 'Sensor ligado',
    lastReading: 'Última leitura há 1 min',
    stepsCount: '6 240 passos',
    shift: 'Turno até às 17h',
    risk: 'Risco de hipoglicemia',
    riskText: 'Em cerca de 25 min. Faça uma pausa.',
    needsTitle: 'O que precisa para começar',
    needs: [
      { title: 'Um sensor contínuo de glicose (CGM)', text: 'com Bluetooth, colocado no braço ou no abdómen.' },
      { title: 'Um telemóvel Android', text: 'a app para iPhone chega depois.' },
      { title: 'Um smartwatch, se tiver', text: 'é opcional, mas dá mais contexto à previsão.' },
    ],
  },
  features: {
    title: 'Cuidados que acompanham o seu dia',
    lede: 'Feito para quem trabalha, treina e vive com diabetes, e para quem cuida.',
    forecast: {
      kicker: 'Previsão a 30 minutos',
      title: 'Vê para onde vai a glicemia, não só onde está',
      text: 'Modelos de IA cruzam a glicose, o ritmo cardíaco e o esforço para avisar antes de uma crise.',
    },
    offline: {
      kicker: '100% offline',
      title: 'Funciona na fábrica, no campo e no metro',
      text: 'Ligação direta ao sensor por Bluetooth. O telemóvel continua a ler e a avisar sem internet.',
      banner: 'Sem rede',
      bannerText: 'Os alertas e as leituras continuam ativos',
    },
    care: {
      kicker: 'Círculo de cuidado',
      title: 'Quem gosta de si fica a saber a tempo',
      text: 'Partilhe os alertas com a família e os cuidadores que autorizar, e só com esses.',
      alert: 'Avó Maria: glicemia a descer',
      alertText: 'Já comeu. A curva está a subir.',
    },
    tele: {
      kicker: 'Teleconsultas e relatórios',
      title: 'O seu médico vê o mesmo que a Iris',
      text: 'Consultas por videochamada, sem sair de casa, e relatórios clínicos estruturados para levar ou partilhar antes da consulta.',
      call: 'Teleconsulta com a Dra. Ana',
      when: 'Terça, 10:30',
      report: 'Relatório de novembro',
      shared: 'Partilhado com a equipa clínica',
    },
  },
  iris: {
    title: 'Conheça a Iris',
    role: 'Inteligência artificial clínica',
    text: 'A assistente virtual da Voltik traduz dados e tendências complexas em orientações preventivas para os doentes e em relatórios clínicos estruturados para os profissionais de saúde.',
    note: 'A Iris explica e sugere. Nunca indica doses de insulina: isso fica entre si e o seu médico.',
    chatLabel: 'Exemplo de conversa com a Iris',
    chat: [
      'Porque é que a minha glicemia desce sempre a meio da tarde?',
      'Nos últimos cinco dias de trabalho, desceu entre as 15h e as 16h, depois do turno de carga. Um lanche antes das 15h pode ajudar. Quer que junte isto ao relatório para a Dra. Ana?',
      'Sim, por favor.',
      'Feito. Fica no relatório da próxima consulta.',
    ],
  },
  audiences: {
    title: 'Para quem é a Voltik',
    lede: 'Um plano para cada pessoa, e um para quem cuida de muitas.',
    individualPlan: 'Plano individual',
    individualTitle: 'Para si e para a sua família',
    individual: [
      {
        b: 'Pessoas com diabetes',
        text: 'a glicemia de agora e a dos próximos 30 minutos, avisos a tempo e a Iris para perguntar o que se passa.',
      },
      {
        b: 'Família e cuidadores',
        text: 'recebem os alertas de quem acompanham, como a avó que vive sozinha, e sabem quando ligar.',
      },
    ],
    businessPlan: 'Plano empresarial',
    businessTitle: 'Para clínicas e empresas',
    business: [
      {
        b: 'Médicos e clínicas',
        text: 'acompanham os doentes entre consultas, com histórico, previsões e relatórios no mesmo sítio.',
      },
      {
        b: 'Empresas',
        text: 'para setores como a metalurgia e a construção. A empresa só vê números agregados e anónimos, nunca os valores de cada pessoa.',
      },
    ],
  },
  privacy: {
    title: 'Os seus dados são seus',
    lede: 'Dados de saúde merecem mais cuidado do que quaisquer outros.',
    items: [
      'Entra com a conta que já usa (Google, Microsoft, Apple ou Facebook), sem criar mais uma palavra-passe.',
      'Os dados ficam guardados em servidores na Europa e são tratados segundo o RGPD.',
      'Escolhe quem vê os seus valores e retira o acesso quando quiser.',
      'Pode apagar a conta e todos os dados a qualquer momento.',
    ],
  },
  team: {
    title: 'Quem está a construir a Voltik',
    lede: 'A equipa que desenha e desenvolve a Voltik, do sensor à Iris.',
    photoAlt: (name) => `Fotografia de ${name}`,
  },
  closing: {
    title: 'Quando estiver pronto, a Voltik também está',
    text: 'A app para Android chega primeiro e a de iPhone depois. O portal web para pessoas, famílias e clínicas abre em breve.',
  },
  faqTitle: 'Perguntas frequentes',
  faqs: [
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
      a: [
        'Só quem convidar: família, cuidadores ou a sua equipa clínica. A Voltik também não usa os seus dados para publicidade nem os vende.',
      ],
      list: [
        'Os dados ficam guardados em servidores na Europa e são tratados segundo o RGPD.',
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
  ],
  contact: {
    title: 'Dúvidas, parcerias ou novidades do lançamento?',
    text: 'Quer saber mais sobre a Voltik, falar de uma parceria ou ser avisado quando lançarmos? Escreva-nos.',
  },
};

const en: LandingCopy = {
  title: 'Voltik: we warn you before your glucose drops',
  hero: {
    tag: 'Continuous glucose monitoring',
    titleStart: 'We warn you before',
    titleHighlight: 'your glucose drops.',
    lede: (
      <>
        Continuous glucose care: predictive, intelligent and human. Unlike solutions that only warn you once your
        glucose is already dangerously low, <strong>Voltik</strong> combines sensor readings with physical effort and
        food to <strong>predict hypos before they happen</strong>.
      </>
    ),
    seeHow: 'See how it works',
    checksLabel: 'What Voltik does',
    checks: [
      { title: '30-minute forecast', text: 'warns you before your glucose drops, not after' },
      { title: '100% offline', text: 'the sensor connects over Bluetooth and alerts work without internet' },
      { title: 'Care circle', text: 'family and caregivers get the alerts you choose' },
      { title: 'Video consultations', text: 'your clinical team follows you remotely, with clear reports' },
    ],
  },
  showcase: {
    heading: 'The Voltik app',
    homeCaption: '14:40. All good, but glucose is starting to fall.',
    alertCaption: '15:00. Iris predicts the drop and warns you in time.',
    facts: [
      { dt: '30 min', dd: 'of advance notice in the glucose forecast' },
      { dt: '100% offline', dd: 'readings and alerts keep working without internet' },
    ],
  },
  why: {
    title: 'Warning early changes everything',
    lede: 'A hypo happens when blood glucose falls below 70 mg/dL. The difference is when you find out.',
    alarmLabel: 'Traditional alarm',
    alarmTitle: 'Goes off when your glucose is already low',
    alarmText:
      'At 15:25 your glucose crosses 70 mg/dL and the alarm goes off. Symptoms may already have started, and you have to stop everything at once, in the middle of whatever you are doing.',
    voltikTitle: 'Warns you about 30 minutes before',
    voltikText:
      'At 15:00 Iris sees the drop coming and warns you. There is time to take a break, eat 15 g of carbs and carry on with your day without the hypo happening.',
    voltikMark: 'Voltik warns',
    alarmMark: 'Traditional alarm',
    caption:
      'Illustrative example: Voltik warns at 15:00 and a traditional alarm only at 15:25, when glucose has already fallen below 70 mg/dL. That is 25 minutes to act.',
  },
  how: {
    title: 'Getting started is simple',
    lede: 'Three steps, from sensor to alert.',
    steps: [
      {
        title: 'Connect the sensor',
        text: 'Pair your continuous glucose monitor (CGM) with your phone over Bluetooth. From then on, readings arrive on their own, even without signal.',
      },
      {
        title: 'Iris learns your day',
        text: 'Your watch adds heart rate, steps and physical effort. Iris combines all of it with your readings and what you ate.',
      },
      {
        title: 'Get the alert in time',
        text: 'When the forecast shows a dangerous drop, your phone and watch warn you about half an hour ahead, with what to do next.',
      },
    ],
    sensorPaired: 'Sensor connected',
    lastReading: 'Last reading 1 min ago',
    stepsCount: '6,240 steps',
    shift: 'Shift until 17:00',
    risk: 'Risk of a hypo',
    riskText: 'In about 25 min. Take a break.',
    needsTitle: 'What you need to get started',
    needs: [
      { title: 'A continuous glucose monitor (CGM)', text: 'with Bluetooth, worn on the arm or abdomen.' },
      { title: 'An Android phone', text: 'the iPhone app comes later.' },
      { title: 'A smartwatch, if you have one', text: 'it is optional, but it gives the forecast more context.' },
    ],
  },
  features: {
    title: 'Care that keeps up with your day',
    lede: 'Made for people who work, train and live with diabetes, and for those who care for them.',
    forecast: {
      kicker: '30-minute forecast',
      title: 'See where your glucose is heading, not just where it is',
      text: 'AI models combine glucose, heart rate and effort to warn you before a crisis.',
    },
    offline: {
      kicker: '100% offline',
      title: 'Works in the factory, in the field and on the underground',
      text: 'Direct Bluetooth connection to the sensor. Your phone keeps reading and warning you without internet.',
      banner: 'No signal',
      bannerText: 'Alerts and readings stay active',
    },
    care: {
      kicker: 'Care circle',
      title: 'The people who love you find out in time',
      text: 'Share alerts with the family and caregivers you allow, and only with them.',
      alert: 'Grandma Maria: glucose falling',
      alertText: 'She has eaten. The curve is going up.',
    },
    tele: {
      kicker: 'Video consultations and reports',
      title: 'Your doctor sees what Iris sees',
      text: 'Appointments by video call, without leaving home, and structured clinical reports to bring or share before the appointment.',
      call: 'Video call with Dr Ana',
      when: 'Tuesday, 10:30',
      report: 'November report',
      shared: 'Shared with the clinical team',
    },
  },
  iris: {
    title: 'Meet Iris',
    role: 'Clinical artificial intelligence',
    text: 'Voltik’s virtual assistant turns complex data and trends into preventive guidance for patients and structured clinical reports for health professionals.',
    note: 'Iris explains and suggests. It never recommends insulin doses: that stays between you and your doctor.',
    chatLabel: 'Example conversation with Iris',
    chat: [
      'Why does my glucose always drop in the middle of the afternoon?',
      'Over your last five working days, it dropped between 15:00 and 16:00, after the loading shift. A snack before 15:00 may help. Shall I add this to the report for Dr Ana?',
      'Yes, please.',
      'Done. It is in the report for your next appointment.',
    ],
  },
  audiences: {
    title: 'Who Voltik is for',
    lede: 'A plan for each person, and one for those who look after many.',
    individualPlan: 'Individual plan',
    individualTitle: 'For you and your family',
    individual: [
      {
        b: 'People with diabetes',
        text: 'glucose now and for the next 30 minutes, alerts in time and Iris to ask what is going on.',
      },
      {
        b: 'Family and caregivers',
        text: 'get the alerts of the person they follow, such as a grandmother who lives alone, and know when to call.',
      },
    ],
    businessPlan: 'Business plan',
    businessTitle: 'For clinics and companies',
    business: [
      {
        b: 'Doctors and clinics',
        text: 'follow patients between appointments, with history, forecasts and reports in one place.',
      },
      {
        b: 'Companies',
        text: 'for sectors such as metalworking and construction. The company only sees aggregated, anonymous figures, never anyone’s individual values.',
      },
    ],
  },
  privacy: {
    title: 'Your data is yours',
    lede: 'Health data deserves more care than any other.',
    items: [
      'Sign in with the account you already use (Google, Microsoft, Apple or Facebook), with no new password.',
      'Your data is stored on servers in Europe and handled under the GDPR.',
      'You choose who sees your values and remove access whenever you want.',
      'You can delete your account and all your data at any time.',
    ],
  },
  team: {
    title: 'Who is building Voltik',
    lede: 'The team designing and building Voltik, from the sensor to Iris.',
    photoAlt: (name) => `Photo of ${name}`,
  },
  closing: {
    title: 'When you are ready, Voltik is too',
    text: 'The Android app comes first and the iPhone app after. The web portal for people, families and clinics opens soon.',
  },
  faqTitle: 'Frequently asked questions',
  faqs: [
    {
      q: 'What is Voltik?',
      a: [
        'Voltik is a continuous glucose monitoring platform that forecasts your glucose for the next half hour and warns you before a hypo, instead of waiting for it to happen.',
        'It brings together four pieces:',
      ],
      list: [
        'the continuous glucose monitor (CGM), which measures glucose every few minutes;',
        'the phone app, which receives the readings over Bluetooth and gives the alerts;',
        'your watch, if you have one, which adds heart rate, steps and effort;',
        'Iris, the assistant that combines everything, makes the forecast and explains what is happening.',
      ],
      after:
        'Family, caregivers and doctors can follow you, but only if you invite them. Doctors also have a web portal with reports and video consultations.',
    },
    {
      q: 'What is a hypo and why is it dangerous?',
      a: [
        'Hypoglycaemia (a hypo) happens when blood glucose falls below 70 mg/dL. Below 54 mg/dL it is considered severe.',
        'The first signs are usually shaking, sweating, hunger, palpitations and trouble concentrating. If it is not treated, it can cause confusion, fainting and seizures. It is especially dangerous while driving, operating machinery or asleep, when the symptoms go unnoticed.',
        'The most common rule is to eat 15 g of fast-acting carbohydrate and measure again 15 minutes later. Always follow the plan you agreed with your doctor.',
      ],
    },
    {
      q: 'How does Voltik forecast glucose?',
      a: ['With every new sensor reading, Iris recalculates where your glucose is heading over the next 30 minutes. To do this it looks at:'],
      list: [
        'the trend of the latest readings (whether it is rising or falling, and how fast);',
        'physical effort and heart rate, from your watch;',
        'what you ate and the insulin you logged in the app;',
        'your own history, because everyone reacts differently.',
      ],
      after:
        'If the forecast falls below 70 mg/dL, you get an alert with what to do next. The forecast is an estimate: if you feel symptoms, trust what you feel and measure.',
    },
    {
      q: 'How is Voltik different from a glucose alarm?',
      a: [
        'Sensor alarms go off once the value has already crossed the limit, for example when glucose is already below 70 mg/dL. By then the hypo has already started.',
        'Voltik warns you about 30 minutes earlier, while there is still time to take a break, eat something and stop it from happening. And it tells you why: for example, because your shift is heavier than usual.',
      ],
    },
    {
      q: 'Do I need internet to get alerts?',
      a: [
        'No. The sensor connects directly to your phone over Bluetooth, and the forecast and alerts run on the phone itself. It works in a factory, in the field or on the underground.',
        'Alerts for family and caregivers need signal on your phone: they are sent as soon as there is a connection. Data syncs with the portal when the internet comes back.',
      ],
    },
    {
      q: 'Do I need a smartwatch?',
      a: [
        'It is not required. Without a watch, Voltik keeps reading the sensor, forecasting and warning you.',
        'With a watch, the forecast has more context (heart rate, steps and physical effort) and alerts also reach your wrist, which helps when you cannot pick up your phone.',
      ],
    },
    {
      q: 'Which sensors and watches work with Voltik?',
      a: [
        'Voltik connects to continuous glucose monitors with Bluetooth and reads watch data through your phone’s health apps.',
        'The list of compatible models is published at launch. If you want to know whether your sensor will work, write to us at voltik.startup@gmail.com.',
      ],
    },
    {
      q: 'How does the care circle work?',
      a: ['It is how people with diabetes avoid going it alone:'],
      list: [
        'in the app, you invite a relative, a caregiver or your doctor, and each invitation creates a code;',
        'the invited person creates an account with that code;',
        'you choose which alerts each person gets, for example only drops during the night;',
        'you remove access at any time, with no explanation needed.',
      ],
      after: 'A caregiver can follow more than one person with the same account.',
    },
    {
      q: 'Who can see my values?',
      a: ['Only the people you invite: family, caregivers or your clinical team. Voltik also never uses your data for advertising or sells it.'],
      list: [
        'Your data is stored on servers in Europe and handled under the GDPR.',
        'On the business plan, the company only sees aggregated, anonymous figures, never anyone’s individual values.',
        'You can delete your account and all your data whenever you want.',
      ],
    },
    {
      q: 'Does Voltik replace my doctor?',
      a: [
        'No. Voltik is not a medical device. It helps you see sooner what is about to happen, but treatment decisions are always yours and your doctor’s.',
        'Iris explains trends and suggests simple steps, such as taking a break or eating, but it never recommends insulin doses. In an emergency, call 112.',
      ],
    },
    {
      q: 'How much does it cost?',
      a: [
        'There are two plans: the individual plan, for people with diabetes and their families, and the business plan, for clinics and companies. Prices are announced at launch.',
      ],
    },
    {
      q: 'How do I create an account?',
      a: [
        'Press "Get started", tell us how you will use Voltik (I have diabetes, I care for someone or I am a health professional) and choose the account you want to sign in with: Google, Microsoft, Apple or Facebook. You do not need yet another password.',
        'The web portal opens soon; the Android app comes first and the iPhone app after.',
      ],
    },
  ],
  contact: {
    title: 'Questions, partnerships or launch news?',
    text: 'Want to know more about Voltik, talk about a partnership or hear when we launch? Write to us.',
  },
};

export const landingCopy: Localized<LandingCopy> = { pt, en };

// Founders: not translated. Photos live in apps/web/public/team/, as portraits
// cropped to 4:5 (800x1000 px). Without a photo the card shows the initials on
// the brand gradient.
export const team: { name: string; initials: string; role: string; photo?: string }[] = [
  { name: 'Afonso Carvalho', initials: 'AC', role: 'Co-Founder & Software Engineer', photo: '/team/afonso-carvalho.jpg' },
  { name: 'Rui Passos', initials: 'RP', role: 'Co-Founder & Software Engineer', photo: '/team/rui-passos.jpg' },
];
