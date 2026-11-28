import { useEffect, useId, useRef, useState, type PointerEvent } from 'react';

import { useCopy, type Localized } from '../i18n/useLocale';
import {
  HIGH_THRESHOLD,
  LOW_THRESHOLD,
  NOW_MINUTE,
  clock,
  forecast,
  lowCrossing,
  measured,
  type Reading,
} from './forecast-data';

// Plain SVG on purpose: one small illustrative chart does not justify a
// charting library on the public landing page (DVT-83 brings Recharts for
// the portal). Colours come from the chart tokens; identity is never colour
// alone: the measured line is solid, the forecast dashed, both labelled.

const X_MAX = 120; // 13:30 -> 15:30
const Y_MIN = 40;
const Y_MAX = 200;

// The chart is drawn at its real pixel width (not a scaled viewBox) so the
// axis text stays readable on a phone instead of shrinking with the SVG.
function geometry(width: number) {
  const W = Math.max(240, Math.round(width));
  const H = W < 440 ? 220 : 260;
  const M = { top: 18, right: W < 360 ? 66 : 82, bottom: 32, left: 36 };
  const x = (minute: number) => M.left + (minute / X_MAX) * (W - M.left - M.right);
  const y = (value: number) => M.top + ((Y_MAX - value) / (Y_MAX - Y_MIN)) * (H - M.top - M.bottom);
  const path = (points: Reading[]) =>
    points.map((p, i) => `${i === 0 ? 'M' : 'L'}${x(p.minute).toFixed(1)},${y(p.value).toFixed(1)}`).join(' ');
  return { W, H, M, x, y, path };
}

function useWidth<T extends HTMLElement>(fallback: number) {
  const ref = useRef<T>(null);
  const [width, setWidth] = useState(fallback);
  useEffect(() => {
    const el = ref.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(([entry]) => {
      if (entry) setWidth(entry.contentRect.width);
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, []);
  return [ref, width] as const;
}

type Point = Reading & { kind: 'measured' | 'forecast' };
// The "now" reading belongs to the measured series; the forecast starts after it.
const allPoints: Point[] = [
  ...measured.map((r) => ({ ...r, kind: 'measured' as const })),
  ...forecast.slice(1).map((r) => ({ ...r, kind: 'forecast' as const })),
];

const Y_TICKS = [LOW_THRESHOLD, 100, 140, HIGH_THRESHOLD];
const X_TICKS = [0, 30, 60, NOW_MINUTE, 120];
const X_TICKS_NARROW = [0, 45, NOW_MINUTE]; // fewer labels so they never collide on small phones

const pt = {
  title: 'Glicemia medida e prevista, das 13:30 às 15:30',
  desc: (now: number, crossing: string, end: number) =>
    `Depois do almoço a glicemia subiu até 168 mg/dL e começou a descer. Às 15:00 está em ${now} mg/dL. A previsão indica que passa abaixo de ${LOW_THRESHOLD} mg/dL por volta das ${crossing} e chega a cerca de ${end} mg/dL às 15:30.`,
  now: 'Agora',
  forecastLabel: 'Previsão',
  measuredLabel: 'Medido',
  about: (v: number) => `cerca de ${v}`,
  forecastKind: 'previsto',
  measuredKind: 'medido',
  caption: 'Exemplo ilustrativo. Intervalo-alvo 70–180 mg/dL.',
  showValues: 'Ver os valores',
  tableCaption: 'Glicemia medida e prevista, em mg/dL',
  time: 'Hora',
  kind: 'Tipo',
  forecastRow: 'Previsto',
  measuredRow: 'Medido',
};

const en: typeof pt = {
  title: 'Measured and forecast glucose, 13:30 to 15:30',
  desc: (now: number, crossing: string, end: number) =>
    `After lunch, glucose rose to 168 mg/dL and started to fall. At 15:00 it is ${now} mg/dL. The forecast shows it dropping below ${LOW_THRESHOLD} mg/dL at around ${crossing} and reaching about ${end} mg/dL at 15:30.`,
  now: 'Now',
  forecastLabel: 'Forecast',
  measuredLabel: 'Measured',
  about: (v: number) => `about ${v}`,
  forecastKind: 'forecast',
  measuredKind: 'measured',
  caption: 'Illustrative example. Target range 70–180 mg/dL.',
  showValues: 'Show the values',
  tableCaption: 'Measured and forecast glucose, in mg/dL',
  time: 'Time',
  kind: 'Type',
  forecastRow: 'Forecast',
  measuredRow: 'Measured',
};

const copy: Localized<typeof pt> = { pt, en };

export function ForecastChart() {
  const t = useCopy(copy);
  const titleId = useId();
  const descId = useId();
  const clipId = useId();
  const [plotRef, plotWidth] = useWidth<HTMLDivElement>(560);
  const [active, setActive] = useState<Point | null>(null);
  const { W, H, M, x, y, path } = geometry(plotWidth);

  function onPointerMove(event: PointerEvent<SVGSVGElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const minute = ((event.clientX - box.left - M.left) / (W - M.left - M.right)) * X_MAX;
    let nearest = allPoints[0]!;
    for (const p of allPoints) if (Math.abs(p.minute - minute) < Math.abs(nearest.minute - minute)) nearest = p;
    setActive(nearest);
  }

  const last = measured[measured.length - 1]!;
  const end = forecast[forecast.length - 1]!;

  return (
    <figure className="forecast-chart">
      <div className="forecast-chart__plot" ref={plotRef}>
        <svg
          width={W}
          height={H}
          viewBox={`0 0 ${W} ${H}`}
          role="img"
          aria-labelledby={`${titleId} ${descId}`}
          onPointerMove={onPointerMove}
          onPointerLeave={() => setActive(null)}
        >
          <title id={titleId}>{t.title}</title>
          <desc id={descId}>{t.desc(last.value, lowCrossing ? clock(lowCrossing.minute) : '15:25', end.value)}</desc>

          <defs>
            <clipPath id={clipId}>
              {/* Grows from "now" to the right on load: the one animated moment on the page. */}
              <rect className="fc-reveal" x={x(NOW_MINUTE) - 8} y={0} width={W - x(NOW_MINUTE) + 8} height={H} />
            </clipPath>
          </defs>

          {/* Target range 70–180 */}
          <rect
            className="fc-band"
            x={M.left}
            y={y(HIGH_THRESHOLD)}
            width={W - M.left - M.right}
            height={y(LOW_THRESHOLD) - y(HIGH_THRESHOLD)}
          />

          {Y_TICKS.map((v) => (
            <g key={v}>
              <line className={v === LOW_THRESHOLD ? 'fc-threshold' : 'fc-grid'} x1={M.left} x2={W - M.right} y1={y(v)} y2={y(v)} />
              <text className="fc-axis" x={M.left - 8} y={y(v)} dy="0.32em" textAnchor="end">
                {v}
              </text>
            </g>
          ))}

          {(W < 400 ? X_TICKS_NARROW : X_TICKS).map((m) => (
            <text key={m} className="fc-axis" x={x(m)} y={H - 10} textAnchor="middle">
              {m === NOW_MINUTE ? t.now : clock(m)}
            </text>
          ))}

          <line className="fc-now" x1={x(NOW_MINUTE)} x2={x(NOW_MINUTE)} y1={M.top} y2={H - M.bottom} />

          <path className="fc-measured" d={path(measured)} />

          <g clipPath={`url(#${clipId})`}>
            <path className="fc-forecast" d={path(forecast)} />
            {lowCrossing && (
              <circle className="fc-crossing" cx={x(lowCrossing.minute)} cy={y(lowCrossing.value)} r={5} />
            )}
            <text className="fc-label" x={x(end.minute) + 10} y={y(end.value)} dy="0.32em">
              {t.forecastLabel}
            </text>
          </g>

          <text className="fc-label" x={x(30)} y={y(168) - 12} textAnchor="middle">
            {t.measuredLabel}
          </text>

          <circle className="fc-current" cx={x(last.minute)} cy={y(last.value)} r={6} />

          {active && (
            <g className="fc-hover" aria-hidden>
              <line x1={x(active.minute)} x2={x(active.minute)} y1={M.top} y2={H - M.bottom} />
              <circle cx={x(active.minute)} cy={y(active.value)} r={5} />
            </g>
          )}
        </svg>

        {active && (
          <div
            className="fc-tooltip"
            aria-hidden
            style={{
              left: x(active.minute),
              top: y(active.value),
            }}
            data-side={active.minute > 80 ? 'left' : 'right'}
          >
            <strong>{clock(active.minute)}</strong>
            <span>
              {active.kind === 'forecast' ? t.about(active.value) : active.value} mg/dL
            </span>
            <span className="fc-tooltip__kind">{active.kind === 'forecast' ? t.forecastKind : t.measuredKind}</span>
          </div>
        )}
      </div>

      <figcaption className="forecast-chart__caption">
        <span>{t.caption}</span>
        <details className="forecast-chart__table">
          <summary>{t.showValues}</summary>
          <table>
            <caption className="sr-only">{t.tableCaption}</caption>
            <thead>
              <tr>
                <th scope="col">{t.time}</th>
                <th scope="col">mg/dL</th>
                <th scope="col">{t.kind}</th>
              </tr>
            </thead>
            <tbody>
              {allPoints
                .filter((p) => p.minute % 15 === 0 || p.kind === 'forecast')
                .map((p) => (
                  <tr key={`${p.kind}-${p.minute}`}>
                    <td>{clock(p.minute)}</td>
                    <td>{p.value}</td>
                    <td>{p.kind === 'forecast' ? t.forecastRow : t.measuredRow}</td>
                  </tr>
                ))}
            </tbody>
          </table>
        </details>
      </figcaption>
    </figure>
  );
}
