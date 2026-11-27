import type { ReactNode } from 'react';
import { Link } from 'react-router';

// Provisional legal pages. They describe what the site does TODAY (an
// informative page, no accounts, no cookies, no tracking) and what the
// platform commits to when it opens. Review with a lawyer before launch.

export type LegalDocId = 'termos' | 'privacidade' | 'seguranca' | 'cookies';

export const LEGAL_UPDATED = '27 de novembro de 2026';
const EMAIL = 'voltik.startup@gmail.com';
const mail = <a href={`mailto:${EMAIL}`}>{EMAIL}</a>;

export const legalDocs: Record<LegalDocId, { title: string; intro: string; body: ReactNode }> = {
  termos: {
    title: 'Termos e condições',
    intro: 'As regras de utilização deste site e, no futuro, da plataforma Voltik.',
    body: (
      <>
        <h2>1. Quem somos</h2>
        <p>
          A Voltik Health é um projeto de Afonso Carvalho e Rui Passos. Pode contactar-nos através de {mail}.
        </p>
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
        <p>
          Se nos escrever para {mail}, usamos o seu email e o que nos enviar apenas para lhe responder.
        </p>
        <h2>2. Quando a plataforma abrir</h2>
        <p>
          A Voltik vai tratar dados de saúde, como leituras de glicose, ritmo cardíaco, atividade e refeições. São
          dados de categoria especial no Regulamento Geral sobre a Proteção de Dados (RGPD), por isso:
        </p>
        <ul>
          <li>só são tratados com o seu consentimento explícito, que pode retirar a qualquer momento;</li>
          <li>ficam guardados em servidores na União Europeia;</li>
          <li>
            só são partilhados com quem convidar (família, cuidadores ou a sua equipa clínica), e pode retirar esse
            acesso quando quiser;
          </li>
          <li>no plano empresarial, a empresa vê apenas números agregados e anónimos, nunca os seus valores;</li>
          <li>não são vendidos nem usados para publicidade.</li>
        </ul>
        <h2>3. Os seus direitos</h2>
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
        <h2>4. Responsável pelo tratamento</h2>
        <p>
          Voltik Health (Afonso Carvalho e Rui Passos), contactável em {mail}.
        </p>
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
        <h2>Dados na União Europeia</h2>
        <p>
          Os servidores ficam na União Europeia. As cópias de segurança da base de dados são cifradas antes de
          saírem do servidor.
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
          Se mudar entre o tema claro e o escuro, essa escolha fica guardada no seu próprio navegador (no armazenamento
          local, com o nome <code>voltik-theme</code>) para a próxima visita. Não é enviada para nós e pode apagá-la
          limpando os dados do site no navegador.
        </p>
        <h2>Quando a plataforma abrir</h2>
        <p>
          Para manter a sessão iniciada, a plataforma vai usar apenas cookies estritamente necessários. Se algum dia
          usarmos outros, pedimos primeiro a sua autorização e atualizamos esta página.
        </p>
        <p>
          Mais detalhes na <Link to="/privacidade">Política de privacidade</Link>.
        </p>
      </>
    ),
  },
};
