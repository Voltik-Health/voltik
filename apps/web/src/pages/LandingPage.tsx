import {
  BellIcon,
  BluetoothIcon,
  CheckIcon,
  ClockIcon,
  FileIcon,
  HeartPulseIcon,
  InfoIcon,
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
import { useCopy } from '../features/i18n/useLocale';
import { landingCopy, team } from '../features/landing/content';
import { PhoneAlert, PhoneHome } from '../features/landing/PhoneMockup';
import './LandingPage.css';

/** Bold lead, colon, then the rest: the plan cards in "Para quem é a Voltik". */
function LeadList({ items }: { items: { b: string; text: string }[] }) {
  return (
    <ul>
      {items.map((item) => (
        <li key={item.b}>
          <CheckIcon width={18} height={18} />
          <span>
            <b>{item.b}</b>: {item.text}
          </span>
        </li>
      ))}
    </ul>
  );
}

export function LandingPage() {
  const t = useCopy(landingCopy);
  return (
    <>
      <title>{t.title}</title>

      {/* ---------- Hero ---------- */}
      <section className="hero" aria-labelledby="hero-title">
        <div className="hero__copy">
          <p className="pill-tag">
            <VoltikMark size={18} />
            {t.hero.tag}
          </p>
          <h1 id="hero-title" className="hero__title">
            {t.hero.titleStart} <span className="grad-text">{t.hero.titleHighlight}</span>
          </h1>
          <p className="hero__lede">{t.hero.lede}</p>
          <p className="hero__experimental">
            <InfoIcon width={20} height={20} />
            <span>{t.hero.experimental}</span>
          </p>
          <div className="hero__actions">
            <StartLink />
            <a className="button button--soft button--large" href="#como-funciona">
              {t.hero.seeHow}
            </a>
          </div>
        </div>

        <ul className="check-list" aria-label={t.hero.checksLabel}>
          {t.hero.checks.map((c) => (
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
          {t.showcase.heading}
        </h2>
        <div className="showcase__stage">
          <div className="showcase__phones">
            <figure className="showcase__item">
              <PhoneHome />
              <figcaption>{t.showcase.homeCaption}</figcaption>
            </figure>
            <figure className="showcase__item showcase__item--alert">
              <PhoneAlert />
              <figcaption>{t.showcase.alertCaption}</figcaption>
            </figure>
          </div>
        </div>
        <dl className="facts-row">
          {t.showcase.facts.map((f) => (
            <div key={f.dt}>
              <dt>{f.dt}</dt>
              <dd>{f.dd}</dd>
            </div>
          ))}
        </dl>
      </section>

      {/* ---------- Why predicting matters ---------- */}
      <section id="porque" className="section" aria-labelledby="why-title">
        <div className="section__head section__head--center">
          <h2 id="why-title">{t.why.title}</h2>
          <p>{t.why.lede}</p>
        </div>

        <div className="compare">
          <article className="compare__card">
            <p className="compare__label">
              <BellIcon width={18} height={18} /> {t.why.alarmLabel}
            </p>
            <h3>{t.why.alarmTitle}</h3>
            <p>{t.why.alarmText}</p>
          </article>
          <article className="compare__card compare__card--voltik">
            <p className="compare__label">
              <VoltikMark size={18} /> Voltik
            </p>
            <h3>{t.why.voltikTitle}</h3>
            <p>{t.why.voltikText}</p>
          </article>
        </div>

        <figure className="lead-time">
          <div className="lead-time__track" aria-hidden>
            <span className="lead-time__end lead-time__end--start">14:30</span>
            <span className="lead-time__end lead-time__end--end">15:30</span>
            <span className="lead-time__gap">25 min</span>
            <span className="lead-time__mark lead-time__mark--voltik">
              <b>15:00</b> {t.why.voltikMark}
            </span>
            <span className="lead-time__mark lead-time__mark--alarm">
              <b>15:25</b> {t.why.alarmMark}
            </span>
          </div>
          <figcaption>{t.why.caption}</figcaption>
        </figure>
      </section>

      {/* ---------- How it works ---------- */}
      <section id="como-funciona" className="section" aria-labelledby="how-title">
        <div className="section__head section__head--center">
          <h2 id="how-title">{t.how.title}</h2>
          <p>{t.how.lede}</p>
        </div>
        <ol className="steps">
          {t.how.steps.map((step, i) => (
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
                      <b>{t.how.sensorPaired}</b>
                      <small>{t.how.lastReading}</small>
                    </span>
                  </div>
                )}
                {i === 1 && (
                  <div className="mini mini--chips">
                    <span>
                      <HeartPulseIcon width={16} height={16} /> 96 bpm
                    </span>
                    <span>
                      <WatchIcon width={16} height={16} /> {t.how.stepsCount}
                    </span>
                    <span>
                      <ClockIcon width={16} height={16} /> {t.how.shift}
                    </span>
                  </div>
                )}
                {i === 2 && (
                  <div className="mini mini--notif">
                    <span className="mini__icon mini__icon--warn">
                      <WarningIcon width={18} height={18} />
                    </span>
                    <span>
                      <b>{t.how.risk}</b>
                      <small>{t.how.riskText}</small>
                    </span>
                  </div>
                )}
              </div>
            </li>
          ))}
        </ol>

        <div className="needs">
          <h3>{t.how.needsTitle}</h3>
          <ul>
            {t.how.needs.map((n, i) => (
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
          <h2 id="features-title">{t.features.title}</h2>
          <p>{t.features.lede}</p>
        </div>
        <div className="bento">
          <article className="bento__card bento__card--wide">
            <div className="bento__text">
              <p className="bento__kicker">
                <ClockIcon width={18} height={18} /> {t.features.forecast.kicker}
              </p>
              <h3>{t.features.forecast.title}</h3>
              <p>{t.features.forecast.text}</p>
            </div>
            <div className="bento__chart">
              <ForecastChart />
            </div>
          </article>

          <article className="bento__card">
            <p className="bento__kicker">
              <WifiOffIcon width={18} height={18} /> {t.features.offline.kicker}
            </p>
            <h3>{t.features.offline.title}</h3>
            <p>{t.features.offline.text}</p>
            <div className="mini mini--banner" aria-hidden>
              <WifiOffIcon width={18} height={18} />
              <span>
                <b>{t.features.offline.banner}</b>
                <small>{t.features.offline.bannerText}</small>
              </span>
            </div>
          </article>

          <article className="bento__card">
            <p className="bento__kicker">
              <UsersIcon width={18} height={18} /> {t.features.care.kicker}
            </p>
            <h3>{t.features.care.title}</h3>
            <p>{t.features.care.text}</p>
            <div className="mini mini--notif" aria-hidden>
              <span className="mini__avatar">AM</span>
              <span>
                <b>{t.features.care.alert}</b>
                <small>{t.features.care.alertText}</small>
              </span>
            </div>
          </article>

          <article className="bento__card bento__card--wide bento__card--split">
            <div className="bento__text">
              <p className="bento__kicker">
                <VideoIcon width={18} height={18} /> {t.features.tele.kicker}
              </p>
              <h3>{t.features.tele.title}</h3>
              <p>{t.features.tele.text}</p>
            </div>
            <div className="mini-stack" aria-hidden>
              <div className="mini mini--pair">
                <span className="mini__icon">
                  <VideoIcon width={20} height={20} />
                </span>
                <span>
                  <b>{t.features.tele.call}</b>
                  <small>{t.features.tele.when}</small>
                </span>
              </div>
              <div className="mini mini--pair">
                <span className="mini__icon">
                  <FileIcon width={20} height={20} />
                </span>
                <span>
                  <b>{t.features.tele.report}</b>
                  <small>{t.features.tele.shared}</small>
                </span>
              </div>
            </div>
          </article>
        </div>
      </section>

      {/* ---------- Iris ---------- */}
      <section id="iris" className="section" aria-labelledby="iris-title">
        <div className="meet-iris">
          <div className="meet-iris__intro">
            <div className="meet-iris__avatar">
              <IrisMark size={84} />
              <span className="meet-iris__online" aria-hidden />
            </div>
            <h2 id="iris-title">{t.iris.title}</h2>
            <p className="meet-iris__role">{t.iris.role}</p>
            <p>{t.iris.text}</p>
            <p className="meet-iris__note">{t.iris.note}</p>
          </div>

          <div className="chat" aria-label={t.iris.chatLabel} role="group">
            <p className="chat__msg chat__msg--me">{t.iris.chat[0]}</p>
            <div className="chat__row">
              <IrisMark size={30} />
              <p className="chat__msg chat__msg--iris">{t.iris.chat[1]}</p>
            </div>
            <p className="chat__msg chat__msg--me">{t.iris.chat[2]}</p>
            <div className="chat__row">
              <IrisMark size={30} />
              <p className="chat__msg chat__msg--iris">{t.iris.chat[3]}</p>
            </div>
          </div>
        </div>
      </section>

      {/* ---------- Audiences ---------- */}
      <section id="para-quem" className="section" aria-labelledby="who-title">
        <div className="section__head section__head--center">
          <h2 id="who-title">{t.audiences.title}</h2>
          <p>{t.audiences.lede}</p>
        </div>
        <div className="audiences">
          <article className="audience audience--individual">
            <p className="audience__plan">{t.audiences.individualPlan}</p>
            <h3>{t.audiences.individualTitle}</h3>
            <LeadList items={t.audiences.individual} />
          </article>
          <article className="audience audience--business">
            <p className="audience__plan">{t.audiences.businessPlan}</p>
            <h3>{t.audiences.businessTitle}</h3>
            <LeadList items={t.audiences.business} />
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
            <h2 id="privacy-title">{t.privacy.title}</h2>
            <p>{t.privacy.lede}</p>
          </div>
          <ul className="privacy__list">
            {t.privacy.items.map((item) => (
              <li key={item}>
                <CheckIcon width={20} height={20} />
                {item}
              </li>
            ))}
          </ul>
        </div>
      </section>

      {/* ---------- Team ---------- */}
      <section className="section" aria-labelledby="team-title">
        <div className="section__head section__head--center">
          <h2 id="team-title">{t.team.title}</h2>
          <p>{t.team.lede}</p>
        </div>
        <ul className="team">
          {team.map((p) => (
            <li key={p.name} className="team__card">
              <div className="team__photo">
                {p.photo ? (
                  <img src={p.photo} alt={t.team.photoAlt(p.name)} loading="lazy" decoding="async" width={800} height={1000} />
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
          <h2 id="closing-title">{t.closing.title}</h2>
          <p>{t.closing.text}</p>
          <StartLink />
        </div>
      </section>

      {/* ---------- FAQ ---------- */}
      <section id="perguntas" className="section" aria-labelledby="faq-title">
        <div className="section__head section__head--center">
          <h2 id="faq-title">{t.faqTitle}</h2>
        </div>
        <div className="faq">
          {t.faqs.map((f) => (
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
          <h2 id="contact-title">{t.contact.title}</h2>
          <p>{t.contact.text}</p>
          <a className="contact__mail" href={`mailto:${CONTACT_EMAIL}`}>
            <MailIcon width={20} height={20} />
            {CONTACT_EMAIL}
          </a>
        </div>
      </section>
    </>
  );
}
