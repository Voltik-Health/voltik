import type { ReactNode } from 'react';
import { Link } from 'react-router';

import { CONTACT_EMAIL } from '../../components/SiteFooter';
import type { Localized } from '../i18n/useLocale';

// Provisional legal pages. They describe what the site does TODAY (an
// informative page, no accounts, no cookies, no tracking) and what the
// platform commits to when it opens. Review with a lawyer before launch.
// The Portuguese text is the reference; the English one is a translation.

export type LegalDocId = 'termos' | 'privacidade' | 'seguranca' | 'cookies';

type LegalDoc = { title: string; intro: string; body: ReactNode };
type LegalCopy = {
  /** Shown under the title of every document. */
  provisional: string;
  nav: string;
  docs: Record<LegalDocId, LegalDoc>;
};

const mail = <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a>;

const pt: LegalCopy = {
  provisional: 'Versão provisória, atualizada a 2 de dezembro de 2026. A versão final é publicada antes do lançamento.',
  nav: 'Informação legal',
  docs: {
    termos: {
      title: 'Termos e condições',
      intro: 'As regras de utilização deste site e, no futuro, da plataforma Voltik.',
      body: (
        <>
          <h2>1. Quem somos</h2>
          <p>A Voltik Health é um projeto de Afonso Carvalho e Rui Passos. Pode contactar-nos através de {mail}.</p>
          <h2>2. O que é este site</h2>
          <p>
            Este site apresenta a plataforma Voltik, que está em desenvolvimento. Ainda não é possível criar conta nem
            usar o serviço. Os ecrãs e gráficos mostrados são exemplos ilustrativos e não dados de pessoas reais.
          </p>
          <h2>3. A Voltik não é um dispositivo médico</h2>
          <p>
            As previsões e os alertas da Voltik ajudam a decidir mais cedo, mas não substituem o seu médico, o plano
            de tratamento que combinou com ele nem o seu próprio julgamento. A Iris nunca indica doses de insulina.
          </p>
          <p>
            <strong>Não use a Voltik em situações de emergência. Numa emergência, ligue 112.</strong>
          </p>
          <h2>4. Contas</h2>
          <p>
            Quando a plataforma abrir, as contas são criadas com um fornecedor externo (Google, Microsoft, Apple ou
            Facebook). É responsável por manter essa conta segura. Pode apagar a sua conta Voltik a qualquer momento.
          </p>
          <h2>5. Propriedade intelectual</h2>
          <p>
            O nome Voltik, os logótipos, a Iris e os conteúdos deste site pertencem à Voltik Health. Não os pode usar
            sem autorização escrita.
          </p>
          <h2>6. Alterações</h2>
          <p>
            Estes termos são provisórios. A versão completa é publicada antes do lançamento e as alterações
            importantes são comunicadas a quem tiver conta.
          </p>
          <h2>7. Lei aplicável</h2>
          <p>Estes termos regem-se pela lei portuguesa.</p>
        </>
      ),
    },
    privacidade: {
      title: 'Política de privacidade',
      intro: 'Que dados tratamos, porquê e quais são os seus direitos.',
      body: (
        <>
          <h2>1. Hoje, este site não recolhe dados pessoais</h2>
          <p>
            Enquanto a plataforma está em desenvolvimento, este site é apenas informativo. Não tem formulários que
            enviem dados, não usa ferramentas de análise nem publicidade, e não coloca cookies. Os tipos de letra são
            servidos pelo próprio site, sem pedidos a terceiros.
          </p>
          <p>Se nos escrever para {mail}, usamos o seu email e o que nos enviar apenas para lhe responder.</p>
          <h2>2. Quando a plataforma abrir</h2>
          <p>
            A Voltik vai tratar dados de saúde, como leituras de glicose, ritmo cardíaco, atividade e refeições. São
            dados de categoria especial no Regulamento Geral sobre a Proteção de Dados (RGPD), por isso:
          </p>
          <ul>
            <li>só são tratados com o seu consentimento explícito, que pode retirar a qualquer momento;</li>
            <li>
              ficam guardados em servidores na Europa, atualmente na Suíça, um país que a Comissão Europeia reconhece
              como tendo um nível de proteção de dados adequado, equivalente ao da União Europeia;
            </li>
            <li>
              só são partilhados com quem convidar (família, cuidadores ou a sua equipa clínica), e pode retirar esse
              acesso quando quiser;
            </li>
            <li>
              no plano empresarial, a empresa só gere lugares e códigos: não sabe quem os usa e não vê nenhum dos seus
              dados;
            </li>
            <li>não são vendidos nem usados para publicidade.</li>
          </ul>
          <h2>3. Prestadores de serviços</h2>
          <p>
            As pessoas só veem os seus dados quando as convida. Mas, para a Voltik funcionar, alguns dados passam por
            prestadores de serviços que os tratam por nossa conta:
          </p>
          <ul>
            <li>
              <strong>Google Gemini</strong>: as fotografias de refeições (sem metadados), os números dos relatórios e
              as perguntas que faz à Iris, sempre sem o seu nome nem outros identificadores, e só se der o
              consentimento para processamento por IA externa. No serviço pago, a Google não usa estes dados para
              treinar os seus modelos, mas trata-os, e pode fazê-lo fora do Espaço Económico Europeu;
            </li>
            <li>
              <strong>Firebase Cloud Messaging</strong> (Google): entrega as notificações no telemóvel. O texto de um
              alerta pode levar o valor da glicemia;
            </li>
            <li>
              <strong>fornecedor de SMS</strong> (atualmente a Twilio): envia as mensagens de escalada dos alertas
              críticos aos cuidadores e aos contactos de emergência, com o seu nome e, conforme quem as recebe, o valor
              da glicemia;
            </li>
            <li>
              <strong>Jitsi Meet</strong> (meet.jit.si): as teleconsultas por vídeo;
            </li>
            <li>
              <strong>Google, Microsoft, Apple e Facebook</strong>: o início de sessão, com a conta que escolher;
            </li>
            <li>
              <strong>Open Food Facts</strong>: apenas o código de barras dos produtos que procurar.
            </li>
          </ul>
          <h2>4. Durante quanto tempo guardamos os dados</h2>
          <ul>
            <li>Os seus dados ficam guardados enquanto tiver conta.</li>
            <li>
              Quando pede para apagar a conta, ela fica desativada de imediato e é apagada definitivamente 30 dias
              depois, com todos os seus dados de saúde.
            </li>
            <li>
              O registo de quem acedeu a que dados (auditoria) é mantido, porque prova que os dados foram bem
              protegidos, mas deixa de estar ligado a si.
            </li>
            <li>
              As cópias de segurança são cifradas e apagadas ao fim de 30 dias, por isso os dados apagados também
              desaparecem delas nesse prazo.
            </li>
          </ul>
          <h2>5. Os seus direitos</h2>
          <p>
            Tem direito a aceder aos seus dados, corrigi-los, apagá-los, levá-los para outro serviço e opor-se ao seu
            tratamento. Para exercer estes direitos, escreva para {mail}.
          </p>
          <p>
            Pode também apresentar reclamação à Comissão Nacional de Proteção de Dados (CNPD), em{' '}
            <a href="https://www.cnpd.pt" rel="noreferrer">
              www.cnpd.pt
            </a>
            .
          </p>
          <h2>6. Responsável pelo tratamento</h2>
          <p>Voltik Health (Afonso Carvalho e Rui Passos), contactável em {mail}.</p>
        </>
      ),
    },
    seguranca: {
      title: 'Segurança',
      intro: 'Como protegemos a plataforma e os dados de quem a usa.',
      body: (
        <>
          <h2>Ligações seguras</h2>
          <p>Todo o tráfego entre o seu dispositivo e a Voltik é cifrado com HTTPS.</p>
          <h2>Sem palavras-passe para roubar</h2>
          <p>
            Entra com uma conta que já tem (Google, Microsoft, Apple ou Facebook). A Voltik nunca vê nem guarda a sua
            palavra-passe, e beneficia da verificação em dois passos que já tenha ativado nessa conta.
          </p>
          <h2>Dados na Europa</h2>
          <p>
            Os servidores ficam na Europa, atualmente na Suíça, um país com proteção de dados reconhecida pela União
            Europeia. As cópias de segurança da base de dados são cifradas antes de saírem do servidor.
          </p>
          <h2>Acesso mínimo</h2>
          <p>
            Cada parte do sistema só tem o acesso de que precisa. As ferramentas de administração não estão expostas
            na internet pública.
          </p>
          <h2>Encontrou uma falha?</h2>
          <p>
            Se encontrar uma vulnerabilidade, escreva para {mail} com os detalhes. Não a divulgue antes de a
            corrigirmos. Agradecemos e respondemos o mais depressa possível.
          </p>
        </>
      ),
    },
    cookies: {
      title: 'Cookies',
      intro: 'O que este site guarda no seu navegador.',
      body: (
        <>
          <h2>Este site não usa cookies</h2>
          <p>Não usamos cookies, nem nossos nem de terceiros, e não seguimos a sua navegação.</p>
          <h2>O que fica guardado</h2>
          <p>
            Se escolher o tema (claro ou escuro) ou o idioma, essa escolha fica guardada no seu próprio navegador (no
            armazenamento local, com os nomes <code>voltik-theme</code> e <code>voltik-locale</code>) para a próxima
            visita. Não é enviada para nós e pode apagá-la limpando os dados do site no navegador.
          </p>
          <h2>Quando a plataforma abrir</h2>
          <p>
            Para manter a sessão iniciada, a plataforma pode precisar de guardar algo no seu navegador. Será apenas o
            estritamente necessário, e esta página vai dizer exatamente o quê. Se algum dia quisermos usar outros
            cookies, pedimos primeiro a sua autorização.
          </p>
          <p>
            Mais detalhes na <Link to="/privacidade">Política de privacidade</Link>.
          </p>
        </>
      ),
    },
  },
};

const en: LegalCopy = {
  provisional:
    'Provisional version, updated on 2 December 2026. The final version is published before launch. If the English and Portuguese versions differ, the Portuguese one prevails.',
  nav: 'Legal information',
  docs: {
    termos: {
      title: 'Terms and conditions',
      intro: 'The rules for using this website and, in the future, the Voltik platform.',
      body: (
        <>
          <h2>1. Who we are</h2>
          <p>Voltik Health is a project by Afonso Carvalho and Rui Passos. You can contact us at {mail}.</p>
          <h2>2. What this website is</h2>
          <p>
            This website presents the Voltik platform, which is in development. It is not yet possible to create an
            account or use the service. The screens and charts shown are illustrative examples, not data from real
            people.
          </p>
          <h2>3. Voltik is not a medical device</h2>
          <p>
            Voltik’s forecasts and alerts help you act sooner, but they do not replace your doctor, the treatment
            plan you agreed with them or your own judgement. Iris never recommends insulin doses.
          </p>
          <p>
            <strong>Do not use Voltik in emergencies. In an emergency, call 112.</strong>
          </p>
          <h2>4. Accounts</h2>
          <p>
            When the platform opens, accounts are created with an external provider (Google, Microsoft, Apple or
            Facebook). You are responsible for keeping that account secure. You can delete your Voltik account at any
            time.
          </p>
          <h2>5. Intellectual property</h2>
          <p>
            The Voltik name, the logos, Iris and the content of this website belong to Voltik Health. You may not use
            them without written permission.
          </p>
          <h2>6. Changes</h2>
          <p>
            These terms are provisional. The full version is published before launch, and important changes are
            communicated to account holders.
          </p>
          <h2>7. Governing law</h2>
          <p>These terms are governed by Portuguese law.</p>
        </>
      ),
    },
    privacidade: {
      title: 'Privacy policy',
      intro: 'What data we process, why, and what your rights are.',
      body: (
        <>
          <h2>1. Today, this website collects no personal data</h2>
          <p>
            While the platform is in development, this website is informative only. It has no forms that send data,
            uses no analytics or advertising tools, and sets no cookies. Fonts are served by the website itself, with
            no requests to third parties.
          </p>
          <p>If you write to us at {mail}, we use your email and what you send us only to reply to you.</p>
          <h2>2. When the platform opens</h2>
          <p>
            Voltik will process health data, such as glucose readings, heart rate, activity and meals. These are
            special category data under the General Data Protection Regulation (GDPR), so:
          </p>
          <ul>
            <li>they are only processed with your explicit consent, which you can withdraw at any time;</li>
            <li>
              they are stored on servers in Europe, currently in Switzerland, a country the European Commission
              recognises as having an adequate level of data protection, equivalent to that of the European Union;
            </li>
            <li>
              they are only shared with people you invite (family, caregivers or your clinical team), and you can
              remove that access whenever you want;
            </li>
            <li>
              on the business plan, the company only manages seats and codes: it never knows who uses them and sees
              none of your data;
            </li>
            <li>they are never sold or used for advertising.</li>
          </ul>
          <h2>3. Service providers</h2>
          <p>
            People only see your data when you invite them. But for Voltik to work, some data goes through service
            providers that process it on our behalf:
          </p>
          <ul>
            <li>
              <strong>Google Gemini</strong>: meal photos (without metadata), report figures and the questions you ask
              Iris, always without your name or other identifiers, and only if you consent to external AI processing.
              On the paid service, Google does not use this data to train its models, but it does process it, and it
              may do so outside the European Economic Area;
            </li>
            <li>
              <strong>Firebase Cloud Messaging</strong> (Google): delivers notifications to your phone. The text of an
              alert may include your glucose value;
            </li>
            <li>
              <strong>SMS provider</strong> (currently Twilio): sends the escalation texts of critical alerts to your
              caregivers and emergency contacts, with your name and, depending on who receives them, your glucose
              value;
            </li>
            <li>
              <strong>Jitsi Meet</strong> (meet.jit.si): video consultations;
            </li>
            <li>
              <strong>Google, Microsoft, Apple and Facebook</strong>: sign-in, with the account you choose;
            </li>
            <li>
              <strong>Open Food Facts</strong>: only the barcode of the products you look up.
            </li>
          </ul>
          <h2>4. How long we keep data</h2>
          <ul>
            <li>Your data is kept for as long as you have an account.</li>
            <li>
              When you ask to delete your account, it is deactivated at once and permanently erased 30 days later,
              with all your health data.
            </li>
            <li>
              The record of who accessed which data (the audit log) is kept, because it proves the data was properly
              protected, but it is no longer linked to you.
            </li>
            <li>
              Backups are encrypted and deleted after 30 days, so erased data also disappears from them within that
              time.
            </li>
          </ul>
          <h2>5. Your rights</h2>
          <p>
            You have the right to access your data, correct it, delete it, take it to another service and object to
            its processing. To exercise these rights, write to {mail}.
          </p>
          <p>
            You can also lodge a complaint with the Portuguese data protection authority, the{' '}
            <span lang="pt-PT">Comissão Nacional de Proteção de Dados</span> (CNPD), at{' '}
            <a href="https://www.cnpd.pt" rel="noreferrer">
              www.cnpd.pt
            </a>
            .
          </p>
          <h2>6. Data controller</h2>
          <p>Voltik Health (Afonso Carvalho and Rui Passos), reachable at {mail}.</p>
        </>
      ),
    },
    seguranca: {
      title: 'Security',
      intro: 'How we protect the platform and the data of the people who use it.',
      body: (
        <>
          <h2>Secure connections</h2>
          <p>All traffic between your device and Voltik is encrypted with HTTPS.</p>
          <h2>No passwords to steal</h2>
          <p>
            You sign in with an account you already have (Google, Microsoft, Apple or Facebook). Voltik never sees or
            stores your password, and you benefit from any two-step verification you have turned on for that account.
          </p>
          <h2>Data in Europe</h2>
          <p>
            The servers are in Europe, currently in Switzerland, a country whose data protection is recognised by the
            European Union. Database backups are encrypted before they leave the server.
          </p>
          <h2>Least access</h2>
          <p>
            Each part of the system only has the access it needs. The administration tools are not exposed on the
            public internet.
          </p>
          <h2>Found a security issue?</h2>
          <p>
            If you find a vulnerability, write to {mail} with the details. Please do not disclose it before we fix it.
            Thank you; we reply as quickly as we can.
          </p>
        </>
      ),
    },
    cookies: {
      title: 'Cookies',
      intro: 'What this website stores in your browser.',
      body: (
        <>
          <h2>This website does not use cookies</h2>
          <p>We use no cookies, neither our own nor third-party ones, and we do not track your browsing.</p>
          <h2>What is stored</h2>
          <p>
            If you choose a theme (light or dark) or a language, that choice is stored in your own browser (in local
            storage, under the names <code>voltik-theme</code> and <code>voltik-locale</code>) for your next visit. It
            is not sent to us, and you can delete it by clearing the website’s data in your browser.
          </p>
          <h2>When the platform opens</h2>
          <p>
            To keep you signed in, the platform may need to store something in your browser. It will only be what is
            strictly necessary, and this page will say exactly what. If we ever want to use other cookies, we will ask
            for your permission first.
          </p>
          <p>
            More details in the <Link to="/privacidade">Privacy policy</Link>.
          </p>
        </>
      ),
    },
  },
};

export const legalCopy: Localized<LegalCopy> = { pt, en };
