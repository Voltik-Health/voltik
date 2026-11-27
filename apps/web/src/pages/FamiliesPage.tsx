import { ArrowButtonLink } from '../components/ArrowButtonLink';
import { BellIcon, CheckIcon, ClockIcon, CloseIcon, FileIcon, InfoIcon, ShieldIcon, UsersIcon, WifiOffIcon } from '../components/icons';
import './AudiencePage.css';

const checks = [
  { title: 'Alertas a tempo', text: 'sabe de uma descida prevista antes de ela acontecer' },
  { title: 'Várias pessoas', text: 'acompanhe a mãe, o pai ou a avó na mesma conta' },
  { title: 'Só o que é partilhado', text: 'vê apenas o que cada pessoa autorizou' },
  { title: 'No seu telemóvel', text: 'na app Voltik, com notificações como as da pessoa' },
];

/** /familias: for relatives and caregivers who follow someone with diabetes. */
export function FamiliesPage() {
  return (
    <>
      <title>Para famílias e cuidadores | Voltik</title>
      <div className="aud">
        <section className="aud__hero" aria-labelledby="families-title">
          <div>
            <p className="aud__tag">
              <UsersIcon width={18} height={18} /> Para famílias e cuidadores
            </p>
            <h1 id="families-title">Saiba que está tudo bem, mesmo à distância</h1>
            <p className="aud__lede">
              Quando alguém de quem gosta tem diabetes, a preocupação não desliga. Com a Voltik recebe os alertas que
              importam, vê se a pessoa já reagiu e sabe quando deve ligar ou ir lá.
            </p>
            <div className="aud__actions">
              <ArrowButtonLink to="/registar?perfil=cuidador">Criar conta de cuidador</ArrowButtonLink>
              <a className="button button--soft button--large" href="#como-comeca">
                Como começa
              </a>
            </div>
          </div>
          <ul className="aud__checks" aria-label="O que a Voltik dá a quem cuida">
            {checks.map((c) => (
              <li key={c.title}>
                <span className="aud__check">
                  <CheckIcon width={16} height={16} />
                </span>
                <span>
                  <strong>{c.title}</strong>: {c.text}
                </span>
              </li>
            ))}
          </ul>
        </section>

        <section id="como-comeca" className="aud__section" aria-labelledby="start-title">
          <div className="aud__head">
            <h2 id="start-title">Como começa</h2>
            <p>É sempre a pessoa com diabetes que convida. Ninguém a acompanha sem ela saber.</p>
          </div>
          <ol className="aud__steps">
            <li>
              <b>A pessoa convida-o na app</b>
              Carrega em &quot;Convidar cuidador&quot; e partilha consigo o código que aparece.
            </li>
            <li>
              <b>Cria a sua conta como &quot;Cuido de alguém&quot;</b>
              Com Google, Microsoft, Apple ou Facebook, e introduz o código. Se ainda não o tiver, pode pô-lo depois.
            </li>
            <li>
              <b>A pessoa escolhe o que partilha consigo</b>
              Por exemplo, só os alertas, ou também a glicemia e os relatórios da Iris. O nível de acesso aparece na ficha
              de cada pessoa.
            </li>
            <li>
              <b>Passa a acompanhar</b>
              A pessoa aparece em &quot;Acompanhados&quot;, com a última leitura e o estado. Para acompanhar outra pessoa,
              basta um novo código.
            </li>
          </ol>
        </section>

        <section className="aud__section" aria-labelledby="see-title">
          <div className="aud__head">
            <h2 id="see-title">O que vê na app</h2>
            <p>Tudo pensado para responder a uma pergunta: está tudo bem?</p>
          </div>
          <div className="aud__grid aud__grid--2">
            <article className="aud__card">
              <span className="aud__icon">
                <BellIcon />
              </span>
              <h3>Alertas com seguimento</h3>
              <p>
                Recebe o aviso de uma descida prevista e, a seguir, o que aconteceu. Por exemplo: &quot;A avó comeu e o
                valor estabilizou em 102 mg/dL.&quot;
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <ClockIcon />
              </span>
              <h3>Glicemia e últimas horas</h3>
              <p>
                Se a pessoa partilhar, vê o valor atual, a tendência e o gráfico das últimas horas, como ela vê no
                telemóvel dela.
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <WifiOffIcon />
              </span>
              <h3>Quando fica sem rede</h3>
              <p>
                Mostramos a hora da última leitura recebida. Se o telemóvel da pessoa ficar sem internet, sabe que não
                é falta de notícias, é falta de rede. Os alertas dela continuam a funcionar.
              </p>
            </article>
            <article className="aud__card">
              <span className="aud__icon">
                <FileIcon />
              </span>
              <h3>Relatórios da Iris</h3>
              <p>
                Se a pessoa autorizar, lê os mesmos resumos que a Iris prepara para ela, para perceber os padrões da
                semana.
              </p>
            </article>
          </div>
        </section>

        <section className="aud__section" aria-labelledby="alert-title">
          <div className="aud__head">
            <h2 id="alert-title">Recebeu um alerta. E agora?</h2>
            <p>Um guia simples. Combine também com a pessoa e o médico dela o que fazer em cada caso.</p>
          </div>
          <ol className="aud__steps">
            <li>
              <b>Leia o alerta com calma</b>
              Diz o que está previsto e quando, por exemplo &quot;Risco de hipoglicemia em cerca de 25 minutos&quot;. Ainda
              há tempo.
            </li>
            <li>
              <b>Veja se a pessoa já reagiu</b>
              Quando ela carrega em &quot;Já comi&quot;, ou o valor começa a subir, aparece-lhe no alerta.
            </li>
            <li>
              <b>Se não houver reação, ligue</b>
              Um telefonema rápido muitas vezes basta para lembrar a pessoa de fazer uma pausa e comer.
            </li>
            <li>
              <b>Se a pessoa estiver confusa ou inconsciente, ligue 112</b>
              Não lhe dê nada de comer ou beber pela boca se não estiver acordada.
            </li>
          </ol>
        </section>

        <section className="aud__section" aria-labelledby="never-title">
          <div className="aud__head">
            <h2 id="never-title">A privacidade de quem acompanha</h2>
            <p>Acompanhar é um apoio, não uma vigilância.</p>
          </div>
          <div className="aud__grid aud__grid--2">
            <article className="aud__card">
              <h3>Pode ver</h3>
              <ul className="aud__list aud__list--yes">
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>Os alertas que a pessoa escolheu partilhar consigo.</span>
                </li>
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>A glicemia e os relatórios, se ela autorizar.</span>
                </li>
                <li>
                  <CheckIcon width={18} height={18} />
                  <span>A hora da última leitura recebida.</span>
                </li>
              </ul>
            </article>
            <article className="aud__card">
              <h3>Nunca vê</h3>
              <ul className="aud__list aud__list--no">
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>Nada que a pessoa não tenha decidido partilhar.</span>
                </li>
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>As conversas dela com a Iris ou com o médico.</span>
                </li>
                <li>
                  <CloseIcon width={18} height={18} />
                  <span>Os dados da pessoa depois de ela lhe retirar o acesso.</span>
                </li>
              </ul>
            </article>
          </div>
          <p className="aud__note">
            <ShieldIcon width={20} height={20} />
            <span>A pessoa de quem cuida pode retirar-lhe o acesso a qualquer momento, sem ter de dar explicações.</span>
          </p>
          <p className="aud__note">
            <InfoIcon width={20} height={20} />
            <span>
              A Voltik não é um dispositivo médico e não substitui o acompanhamento médico da pessoa de quem cuida.
            </span>
          </p>
        </section>

        <section className="aud__closing" aria-labelledby="families-cta">
          <h2 id="families-cta">Fique mais perto de quem gosta</h2>
          <p>Crie a sua conta de cuidador. Quando a pessoa lhe enviar o código, passa a acompanhá-la.</p>
          <ArrowButtonLink to="/registar?perfil=cuidador">Criar conta de cuidador</ArrowButtonLink>
        </section>
      </div>
    </>
  );
}
