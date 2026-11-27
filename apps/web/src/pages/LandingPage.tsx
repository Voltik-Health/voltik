import {
  BellIcon,
  BluetoothIcon,
  CheckIcon,
  ClockIcon,
  FileIcon,
  HeartPulseIcon,
  IrisMark,
  MailIcon,
  PhoneIcon,
  PlusIcon,
  SensorIcon,
  ShieldIcon,
  UsersIcon,
  VideoIcon,
  VoltikMark,
  WarningIcon,
  WatchIcon,
  WifiOffIcon,
} from '../components/icons';
import { CONTACT_EMAIL } from '../components/SiteFooter';
import { StartLink } from '../components/StartLink';
import { ForecastChart } from '../features/landing/ForecastChart';
import { faqs, heroChecks, needs, steps, team } from '../features/landing/content';
import { PhoneAlert, PhoneHome } from '../features/landing/PhoneMockup';
import './LandingPage.css';

export function LandingPage() {
  return (
    <>
      <title>Voltik: avisamos antes de a glicemia baixar</title>

      {/* ---------- Hero ---------- */}
      <section className="hero" aria-labelledby="hero-title">
        <div className="hero__copy">
          <p className="pill-tag">
            <VoltikMark size={18} />
            Monitorização contínua da glicose
          </p>
          <h1 id="hero-title" className="hero__title">
            Avisamos antes de <span className="grad-text">a glicemia baixar.</span>
          </h1>
          <p className="hero__lede">
            Controlo contínuo da glicose: preditivo, inteligente e humano. Ao contrário das soluções que
            só avisam quando a glicemia já está perigosamente baixa, a <strong>Voltik</strong> cruza as
            leituras do sensor com o esforço físico e a alimentação para{' '}
            <strong>prever hipoglicemias antes de acontecerem</strong>.
          </p>
          <div className="hero__actions">
            <StartLink />
            <a className="button button--soft button--large" href="#como-funciona">
              Ver como funciona
            </a>
          </div>
        </div>

        <ul className="check-list" aria-label="O que a Voltik faz">
          {heroChecks.map((c) => (
            <li key={c.title}>
              <span className="check-list__box">
                <CheckIcon width={16} height={16} />
              </span>
              <span>
                <strong>{c.title}</strong>: {c.text}
              </span>
            </li>
          ))}
        </ul>
      </section>

      {/* ---------- Showcase: the app ---------- */}
      <section className="showcase" aria-labelledby="showcase-title">
        <h2 id="showcase-title" className="sr-only">
          A app Voltik
        </h2>
        <div className="showcase__stage">
          <div className="showcase__phones">
            <figure className="showcase__item">
              <PhoneHome />
              <figcaption>14:40. Tudo bem, mas a glicemia começa a descer.</figcaption>
            </figure>
            <figure className="showcase__item showcase__item--alert">
              <PhoneAlert />
              <figcaption>15:00. A Iris prevê a descida e avisa a tempo.</figcaption>
            </figure>
          </div>
        </div>
        <dl className="facts-row">
          <div>
            <dt>30 min</dt>
            <dd>de antecedência na previsão da glicemia</dd>
          </div>
          <div>
            <dt>100% offline</dt>
            <dd>leituras e alertas continuam sem internet</dd>
          </div>
        </dl>
      </section>

      {/* ---------- Why predicting matters ---------- */}
      <section id="porque" className="section" aria-labelledby="why-title">
        <div className="section__head section__head--center">
          <h2 id="why-title">Avisar antes muda tudo</h2>
          <p>
            Há hipoglicemia quando a glicose no sangue desce abaixo de 70 mg/dL. A diferença está no momento
            em que fica a saber.
          </p>
        </div>

        <div className="compare">
          <article className="compare__card">
            <p className="compare__label">
              <BellIcon width={18} height={18} /> Alarme tradicional
            </p>
            <h3>Toca quando a glicemia já está baixa</h3>
            <p>
              Às 15:25 a glicemia passa os 70 mg/dL e o alarme dispara. Os sintomas podem já ter começado e é
              preciso parar tudo de imediato, a meio do que estiver a fazer.
            </p>
          </article>
          <article className="compare__card compare__card--voltik">
            <p className="compare__label">
              <VoltikMark size={18} /> Voltik
            </p>
            <h3>Avisa cerca de 30 minutos antes</h3>
            <p>
              Às 15:00 a Iris vê a descida a chegar e avisa. Há tempo para fazer uma pausa, comer 15 g de
              hidratos e continuar o dia sem a hipoglicemia acontecer.
            </p>
          </article>
        </div>

        <figure className="lead-time">
          <div className="lead-time__track" aria-hidden>
            <span className="lead-time__end lead-time__end--start">14:30</span>
            <span className="lead-time__end lead-time__end--end">15:30</span>
            <span className="lead-time__gap">25 min</span>
            <span className="lead-time__mark lead-time__mark--voltik">
              <b>15:00</b> Voltik avisa
            </span>
            <span className="lead-time__mark lead-time__mark--alarm">
              <b>15:25</b> Alarme tradicional
            </span>
          </div>
          <figcaption>
            Exemplo ilustrativo: a Voltik avisa às 15:00 e o alarme tradicional só às 15:25, quando a
            glicemia já desceu abaixo de 70 mg/dL. São 25 minutos para agir.
          </figcaption>
        </figure>
      </section>

      {/* ---------- How it works ---------- */}
      <section id="como-funciona" className="section" aria-labelledby="how-title">
        <div className="section__head section__head--center">
          <h2 id="how-title">Começar é simples</h2>
          <p>Três passos, do sensor ao aviso.</p>
        </div>
        <ol className="steps">
          {steps.map((step, i) => (
            <li key={step.title} className="step-card">
              <span className="step-card__num">{String(i + 1).padStart(2, '0')}</span>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
              <div className="step-card__visual" aria-hidden>
                {i === 0 && (
                  <div className="mini mini--pair">
                    <span className="mini__icon">
                      <BluetoothIcon width={20} height={20} />
                    </span>
                    <span>
                      <b>Sensor ligado</b>
                      <small>Última leitura há 1 min</small>
                    </span>
                  </div>
                )}
                {i === 1 && (
                  <div className="mini mini--chips">
                    <span>
                      <HeartPulseIcon width={16} height={16} /> 96 bpm
                    </span>
                    <span>
                      <WatchIcon width={16} height={16} /> 6 240 passos
                    </span>
                    <span>
                      <ClockIcon width={16} height={16} /> Turno até às 17h
                    </span>
                  </div>
                )}
                {i === 2 && (
                  <div className="mini mini--notif">
                    <span className="mini__icon mini__icon--warn">
                      <WarningIcon width={18} height={18} />
                    </span>
                    <span>
                      <b>Risco de hipoglicemia</b>
                      <small>Em cerca de 25 min. Faça uma pausa.</small>
                    </span>
                  </div>
                )}
              </div>
            </li>
          ))}
        </ol>

        <div className="needs">
          <h3>O que precisa para começar</h3>
          <ul>
            {needs.map((n, i) => (
              <li key={n.title}>
                <span className="needs__icon">
                  {i === 0 ? <SensorIcon width={20} height={20} /> : i === 1 ? <PhoneIcon width={20} height={20} /> : <WatchIcon width={20} height={20} />}
                </span>
                <span>
                  <b>{n.title}</b> {n.text}
                </span>
              </li>
            ))}
          </ul>
        </div>

        <div className="section__cta">
          <StartLink />
        </div>
      </section>

      {/* ---------- Features (bento) ---------- */}
      <section className="section" aria-labelledby="features-title">
        <div className="section__head section__head--center">
          <h2 id="features-title">Cuidados que acompanham o seu dia</h2>
          <p>Feito para quem trabalha, treina e vive com diabetes, e para quem cuida.</p>
        </div>
        <div className="bento">
          <article className="bento__card bento__card--wide">
            <div className="bento__text">
              <p className="bento__kicker">
                <ClockIcon width={18} height={18} /> Previsão a 30 minutos
              </p>
              <h3>Vê para onde vai a glicemia, não só onde está</h3>
              <p>
                Modelos de IA cruzam a glicose, o ritmo cardíaco e o esforço para avisar antes de uma crise.
              </p>
            </div>
            <div className="bento__chart">
              <ForecastChart />
            </div>
          </article>

          <article className="bento__card">
            <p className="bento__kicker">
              <WifiOffIcon width={18} height={18} /> 100% offline
            </p>
            <h3>Funciona na fábrica, no campo e no metro</h3>
            <p>Ligação direta ao sensor por Bluetooth. O telemóvel continua a ler e a avisar sem internet.</p>
            <div className="mini mini--banner" aria-hidden>
              <WifiOffIcon width={18} height={18} />
              <span>
                <b>Sem rede</b>
                <small>Os alertas e as leituras continuam ativos</small>
              </span>
            </div>
          </article>

          <article className="bento__card">
            <p className="bento__kicker">
              <UsersIcon width={18} height={18} /> Círculo de cuidado
            </p>
            <h3>Quem gosta de si fica a saber a tempo</h3>
            <p>Partilhe os alertas com a família e os cuidadores que autorizar, e só com esses.</p>
            <div className="mini mini--notif" aria-hidden>
              <span className="mini__avatar">AM</span>
              <span>
                <b>Avó Maria: glicemia a descer</b>
                <small>Já comeu. A curva está a subir.</small>
              </span>
            </div>
          </article>

          <article className="bento__card bento__card--wide bento__card--split">
            <div className="bento__text">
              <p className="bento__kicker">
                <VideoIcon width={18} height={18} /> Teleconsultas e relatórios
              </p>
              <h3>O seu médico vê o mesmo que a Iris</h3>
              <p>
                Consultas por videochamada, sem sair de casa, e relatórios clínicos estruturados para levar
                ou partilhar antes da consulta.
              </p>
            </div>
            <div className="mini-stack" aria-hidden>
              <div className="mini mini--pair">
                <span className="mini__icon">
                  <VideoIcon width={20} height={20} />
                </span>
                <span>
                  <b>Teleconsulta com a Dra. Ana</b>
                  <small>Terça, 10:30</small>
                </span>
              </div>
              <div className="mini mini--pair">
                <span className="mini__icon">
                  <FileIcon width={20} height={20} />
                </span>
                <span>
                  <b>Relatório de novembro</b>
                  <small>Partilhado com a equipa clínica</small>
                </span>
              </div>
            </div>
          </article>
        </div>
      </section>

      {/* ---------- Iris ---------- */}
      <section id="iris" className="section" aria-labelledby="iris-title">
        <div className="iris">
          <div className="iris__intro">
            <div className="iris__avatar">
              <IrisMark size={84} />
              <span className="iris__online" aria-hidden />
            </div>
            <h2 id="iris-title">Conheça a Iris</h2>
            <p className="iris__role">Inteligência artificial clínica</p>
            <p>
              A assistente virtual da Voltik traduz dados e tendências complexas em orientações preventivas
              para os doentes e em relatórios clínicos estruturados para os profissionais de saúde.
            </p>
            <p className="iris__note">
              A Iris explica e sugere. Nunca indica doses de insulina: isso fica entre si e o seu médico.
            </p>
          </div>

          <div className="chat" aria-label="Exemplo de conversa com a Iris" role="group">
            <p className="chat__msg chat__msg--me">Porque é que a minha glicemia desce sempre a meio da tarde?</p>
            <div className="chat__row">
              <IrisMark size={30} />
              <p className="chat__msg chat__msg--iris">
                Nos últimos cinco dias de trabalho, desceu entre as 15h e as 16h, depois do turno de carga.
                Um lanche antes das 15h pode ajudar. Quer que junte isto ao relatório para a Dra. Ana?
              </p>
            </div>
            <p className="chat__msg chat__msg--me">Sim, por favor.</p>
            <div className="chat__row">
              <IrisMark size={30} />
              <p className="chat__msg chat__msg--iris">Feito. Fica no relatório da próxima consulta.</p>
            </div>
          </div>
        </div>
      </section>

      {/* ---------- Audiences ---------- */}
      <section id="para-quem" className="section" aria-labelledby="who-title">
        <div className="section__head section__head--center">
          <h2 id="who-title">Para quem é a Voltik</h2>
          <p>Um plano para cada pessoa, e um para quem cuida de muitas.</p>
        </div>
        <div className="audiences">
          <article className="audience audience--individual">
            <p className="audience__plan">Plano individual</p>
            <h3>Para si e para a sua família</h3>
            <ul>
              <li>
                <CheckIcon width={18} height={18} />
                <span>
                  <b>Pessoas com diabetes</b>: a glicemia de agora e a dos próximos 30 minutos, avisos a tempo e
                  a Iris para perguntar o que se passa.
                </span>
              </li>
              <li>
                <CheckIcon width={18} height={18} />
                <span>
                  <b>Família e cuidadores</b>: recebem os alertas de quem acompanham, como a avó que vive
                  sozinha, e sabem quando ligar.
                </span>
              </li>
            </ul>
          </article>
          <article className="audience audience--business">
            <p className="audience__plan">Plano empresarial</p>
            <h3>Para clínicas e empresas</h3>
            <ul>
              <li>
                <CheckIcon width={18} height={18} />
                <span>
                  <b>Médicos e clínicas</b>: acompanham os doentes entre consultas, com histórico, previsões e
                  relatórios no mesmo sítio.
                </span>
              </li>
              <li>
                <CheckIcon width={18} height={18} />
                <span>
                  <b>Empresas</b>: para setores como a metalurgia e a construção. A empresa só vê números
                  agregados e anónimos, nunca os valores de cada pessoa.
                </span>
              </li>
            </ul>
          </article>
        </div>
      </section>

      {/* ---------- Privacy ---------- */}
      <section id="privacidade" className="section" aria-labelledby="privacy-title">
        <div className="privacy">
          <div className="privacy__head">
            <span className="privacy__icon">
              <ShieldIcon width={28} height={28} />
            </span>
            <h2 id="privacy-title">Os seus dados são seus</h2>
            <p>Dados de saúde merecem mais cuidado do que quaisquer outros.</p>
          </div>
          <ul className="privacy__list">
            <li>
              <CheckIcon width={20} height={20} />
              Entra com a conta que já usa (Google, Microsoft, Apple ou Facebook), sem criar mais uma palavra-passe.
            </li>
            <li>
              <CheckIcon width={20} height={20} />
              Os dados ficam guardados em servidores na União Europeia.
            </li>
            <li>
              <CheckIcon width={20} height={20} />
              Escolhe quem vê os seus valores e retira o acesso quando quiser.
            </li>
            <li>
              <CheckIcon width={20} height={20} />
              Pode apagar a conta e todos os dados a qualquer momento.
            </li>
          </ul>
        </div>
      </section>

      {/* ---------- Team ---------- */}
      <section className="section" aria-labelledby="team-title">
        <div className="section__head section__head--center">
          <h2 id="team-title">Quem está a construir a Voltik</h2>
          <p>A equipa que desenha e desenvolve a Voltik, do sensor à Iris.</p>
        </div>
        <ul className="team">
          {team.map((p) => (
            <li key={p.name} className="team__card">
              <div className="team__photo">
                {p.photo ? (
                  <img src={p.photo} alt={`Fotografia de ${p.name}`} loading="lazy" width={800} height={1000} />
                ) : (
                  <span className="team__initials" aria-hidden>
                    {p.initials}
                  </span>
                )}
              </div>
              <div className="team__info">
                <b>{p.name}</b>
                <span lang="en">{p.role}</span>
              </div>
            </li>
          ))}
        </ul>
      </section>

      {/* ---------- Closing CTA ---------- */}
      <section className="section" aria-labelledby="closing-title">
        <div className="closing">
          <div className="closing__phone" aria-hidden>
            <BellIcon width={26} height={26} />
          </div>
          <h2 id="closing-title">Quando estiver pronto, a Voltik também está</h2>
          <p>
            A app para Android chega primeiro e a de iPhone depois. O portal web para pessoas, famílias e
            clínicas abre em breve.
          </p>
          <StartLink />
        </div>
      </section>

      {/* ---------- FAQ ---------- */}
      <section id="perguntas" className="section" aria-labelledby="faq-title">
        <div className="section__head section__head--center">
          <h2 id="faq-title">Perguntas frequentes</h2>
        </div>
        <div className="faq">
          {faqs.map((f) => (
            <details key={f.q} className="faq__item">
              <summary>
                <span>{f.q}</span>
                <PlusIcon className="faq__icon" width={20} height={20} />
              </summary>
              <div className="faq__answer">
                {f.a.map((para) => (
                  <p key={para}>{para}</p>
                ))}
                {f.list && (
                  <ul>
                    {f.list.map((li) => (
                      <li key={li}>{li}</li>
                    ))}
                  </ul>
                )}
                {f.after && <p>{f.after}</p>}
              </div>
            </details>
          ))}
        </div>
      </section>

      {/* ---------- Contact ---------- */}
      <section className="section section--last" aria-labelledby="contact-title">
        <div className="contact">
          <h2 id="contact-title">Dúvidas, parcerias ou novidades do lançamento?</h2>
          <p>
            Quer saber mais sobre a Voltik, falar de uma parceria ou ser avisado quando lançarmos? Escreva-nos.
          </p>
          <a className="contact__mail" href={`mailto:${CONTACT_EMAIL}`}>
            <MailIcon width={20} height={20} />
            {CONTACT_EMAIL}
          </a>
        </div>
      </section>
    </>
  );
}
