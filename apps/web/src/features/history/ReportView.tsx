import { useEffect, type ReactNode } from 'react';

import type { ClinicalReport, DiabetesType, GlucoseLimits, Therapy } from '../../api/types';
import { DownloadIcon, VoltikMark } from '../../components/icons';
import { Banner } from '../../components/ui/Banner';
import { Button } from '../../components/ui/Button';
import { Figure } from '../../components/ui/Figure';
import { PageHead } from '../../components/ui/PageHead';
import { addDays, dateText, dayOf, periodText, startOf, timeText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { GlucoseChart } from '../glucose/GlucoseChart';
import { RangeBar } from '../glucose/RangeBar';
import type { Line } from '../glucose/series';
import { useCopy, useLocale } from '../i18n/useLocale';
import { diabetesNames, therapyNames } from '../profile/texts';
import { ReportTable } from './ReportTable';
import './history.css';

const pt = {
  title: 'Relatório de glicemia',
  pdf: 'Guardar PDF',
  born: 'Data de nascimento',
  diabetes: 'Diabetes',
  therapy: 'Tratamento',
  period: 'Dias do relatório',
  made: 'Criado',
  madeAt: (day: string, time: string) => `${day}, às ${time}`,
  few: 'Há poucas leituras nestes dias. Dados insuficientes para conclusões clínicas.',
  inRange: (percent: string) => `${percent}% do tempo no intervalo`,
  mean: 'Média',
  lows: 'Valores baixos',
  highs: 'Valores altos',
  episodes: 'vezes, por 15 minutos ou mais',
  chart: 'Glicemia ao longo dos dias',
  work: 'O trabalho e a glicemia',
  iris: 'Resumo da Iris',
  numbers: 'Todos os números',
  note: 'Calculado a partir das leituras do sensor. Não substitui a opinião de um médico nem serve para decidir doses de insulina.',
};
const en: typeof pt = {
  title: 'Glucose report',
  pdf: 'Save as PDF',
  born: 'Date of birth',
  diabetes: 'Diabetes',
  therapy: 'Treatment',
  period: 'Days in the report',
  made: 'Created',
  madeAt: (day, time) => `${day}, at ${time}`,
  few: 'There are few readings on these days. Not enough data for clinical conclusions.',
  inRange: (percent) => `${percent}% of the time in range`,
  mean: 'Average',
  lows: 'Lows',
  highs: 'Highs',
  episodes: 'times, for 15 minutes or more',
  chart: 'Glucose over the days',
  work: 'Work and glucose',
  iris: 'Summary by Iris',
  numbers: 'All the numbers',
  note: 'Worked out from the sensor readings. It does not replace a doctor’s opinion and must not be used to decide insulin doses.',
};

/** Whom the report is about. A caregiver only gets the name. */
export type ReportPerson = { full_name: string; birth_date?: string; diabetes_type?: DiabetesType; current_therapy?: Therapy | null };

type Props = {
  report: ClinicalReport;
  person: ReportPerson;
  limits: GlucoseLimits;
  line: Line | undefined;
  back: { to: string; label: string };
  /** Beside "Guardar PDF". */
  actions?: ReactNode;
  /** Between the figures and the chart, on the screen only: the summary by Iris. */
  children?: ReactNode;
};

/**
 * A report, on the screen and on paper. "Guardar PDF" is the print window of the
 * browser: the paper has its own rules in history.css, and the name of the file
 * is the title of the page.
 */
export function ReportView({ report, person, limits, line, back, actions, children }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const diabetes = useCopy(diabetesNames);
  const therapy = useCopy(therapyNames);
  const days = periodText(report.start_date, report.end_date, locale);
  useWhitePaper();
  return (
    <article className="page report">
      <PageHead title={t.title} about={days} back={back}>
        <div className="actions no-print">
          <Button icon={<DownloadIcon />} onClick={() => window.print()}>
            {t.pdf}
          </Button>
          {actions}
        </div>
        <span className="print-only">
          <VoltikMark size={40} />
        </span>
      </PageHead>

      <section className="block" aria-labelledby="person">
        <h2 id="person">{person.full_name}</h2>
        <dl className="report__facts">
          <Fact name={t.period}>{days}</Fact>
          {person.birth_date && <Fact name={t.born}>{dateText(person.birth_date, locale)}</Fact>}
          {person.diabetes_type && <Fact name={t.diabetes}>{diabetes[person.diabetes_type]}</Fact>}
          {person.current_therapy && <Fact name={t.therapy}>{therapy[person.current_therapy]}</Fact>}
          <Fact name={t.made}>{t.madeAt(dateText(dayOf(report.created_at), locale), timeText(report.created_at))}</Fact>
        </dl>
      </section>

      {report.low_coverage && (
        <Banner tone="stale">
          <p>{t.few}</p>
        </Banner>
      )}

      <section className="sheet summary" aria-labelledby="in-range">
        <div className="block">
          <h2 id="in-range">{t.inRange(num(report.time_in_range_percent, locale, 0))}</h2>
          <dl className="figures">
            <Figure label={t.mean} value={report.mean_glucose_mg_dl} unit="mg/dL" />
            <Figure label={t.lows} value={report.hypo_episodes} note={t.episodes} />
            <Figure label={t.highs} value={report.hyper_episodes} note={t.episodes} />
          </dl>
        </div>
        <RangeBar shares={report} />
      </section>

      {children && <div className="no-print">{children}</div>}

      {line && line.points.length > 0 && (
        <section className="block" aria-labelledby="line">
          <h2 id="line">{t.chart}</h2>
          <GlucoseChart
            title={days}
            line={line}
            limits={limits}
            from={startOf(report.start_date).getTime()}
            to={startOf(addDays(report.end_date, 1)).getTime()}
          />
        </section>
      )}

      {report.work_impact_analysis && (
        <section className="block" aria-labelledby="work">
          <h2 id="work">{t.work}</h2>
          <p className="lede" lang="pt-PT">
            {report.work_impact_analysis}
          </p>
        </section>
      )}

      {/* On paper everything is in sight: what Iris wrote and every figure. */}
      <div className={children ? 'print-only' : undefined}>
        <section className="block" aria-labelledby="numbers">
          <h2 id="numbers">{t.numbers}</h2>
          <ReportTable report={report} />
        </section>
      </div>
      {children && report.iris_summary && (
        <section className="block print-only">
          <h2>{t.iris}</h2>
          <p lang="pt-PT">{report.iris_summary}</p>
        </section>
      )}

      <p className="muted">{t.note}</p>
    </article>
  );
}

/** While the browser prints, the page is in the light theme, whatever the one on the screen. */
function useWhitePaper() {
  useEffect(() => {
    const root = document.documentElement;
    let theme: string | null = null;
    const before = () => {
      theme = root.getAttribute('data-theme');
      root.setAttribute('data-theme', 'light');
    };
    const after = () => (theme ? root.setAttribute('data-theme', theme) : root.removeAttribute('data-theme'));
    window.addEventListener('beforeprint', before);
    window.addEventListener('afterprint', after);
    return () => {
      window.removeEventListener('beforeprint', before);
      window.removeEventListener('afterprint', after);
    };
  }, []);
}

function Fact({ name, children }: { name: string; children: ReactNode }) {
  return (
    <div>
      <dt>{name}</dt>
      <dd>{children}</dd>
    </div>
  );
}
