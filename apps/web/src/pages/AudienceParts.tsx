import { CheckIcon, CloseIcon } from '../components/icons';

/** A short benefit: bold title, then the rest of the sentence. */
export type Check = { title: string; text: string };

/** The tick list next to each audience page's heading. */
export function AudienceChecks({ label, items }: { label: string; items: Check[] }) {
  return (
    <ul className="aud__checks" aria-label={label}>
      {items.map((c) => (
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
  );
}

/** One numbered step: a bold lead and the sentence that explains it. */
export type Step = { b: string; text: string };

/** Numbered steps shared by /familias, /medicos and /empresas. */
export function AudienceSteps({ steps }: { steps: Step[] }) {
  return (
    <ol className="aud__steps">
      {steps.map((s) => (
        <li key={s.b}>
          <b>{s.b}</b>
          {s.text}
        </li>
      ))}
    </ol>
  );
}

/** Two cards side by side: what someone can see (ticks) and what they never see (crosses). */
export function SeesNeverSees({
  yesTitle,
  yes,
  noTitle,
  no,
}: {
  yesTitle: string;
  yes: string[];
  noTitle: string;
  no: string[];
}) {
  return (
    <div className="aud__grid aud__grid--2">
      <article className="aud__card">
        <h3>{yesTitle}</h3>
        <ul className="aud__list aud__list--yes">
          {yes.map((item) => (
            <li key={item}>
              <CheckIcon width={18} height={18} />
              <span>{item}</span>
            </li>
          ))}
        </ul>
      </article>
      <article className="aud__card">
        <h3>{noTitle}</h3>
        <ul className="aud__list aud__list--no">
          {no.map((item) => (
            <li key={item}>
              <CloseIcon width={18} height={18} />
              <span>{item}</span>
            </li>
          ))}
        </ul>
      </article>
    </div>
  );
}
