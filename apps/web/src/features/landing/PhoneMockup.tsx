import { useId, type ReactNode } from 'react';

import { CheckIcon, TrendDownIcon, WarningIcon } from '../../components/icons';
import { useCopy, type Localized } from '../i18n/useLocale';

// Phone mockups of the Android app, redrawn in HTML/CSS from the prototype
// (_docs/_Documentação/Protótipo). Decorative: the surrounding text says what
// they show, so the whole frame is hidden from screen readers.

const pt = {
  tabs: ['Início', 'Diário', 'Histórico', 'Médico', 'Iris'],
  hello: 'Olá, Manuel',
  date: 'Sexta-feira, 27 de novembro',
  fallingSlowly: 'a descer devagar',
  falling: 'a descer',
  allGood: 'Tudo bem',
  in30: 'Daqui a 30 min: cerca de 98 mg/dL',
  inRange: 'Continua dentro do intervalo.',
  alertTitle: 'Risco de hipoglicemia em cerca de 25 minutos',
  alertWhy: 'Com o ritmo de trabalho atual, a glicemia vai descer.',
  alertDo: 'Faça uma pausa e siga o seu plano para hipoglicemia.',
  experimental: 'Previsão experimental.',
  ok: 'Vi o alerta',
  details: 'Ver detalhes',
};

const en: typeof pt = {
  tabs: ['Home', 'Diary', 'History', 'Doctor', 'Iris'],
  hello: 'Hi, Manuel',
  date: 'Friday, 27 November',
  fallingSlowly: 'falling slowly',
  falling: 'falling',
  allGood: 'All good',
  in30: 'In 30 min: about 98 mg/dL',
  inRange: 'Still within range.',
  alertTitle: 'Risk of a hypo in about 25 minutes',
  alertWhy: 'At your current work pace, your glucose will drop.',
  alertDo: 'Take a break and follow your hypo plan.',
  experimental: 'Experimental forecast.',
  ok: 'Got it',
  details: 'See details',
};

const copy: Localized<typeof pt> = { pt, en };

function Phone({ children, time, className = '' }: { children: ReactNode; time: string; className?: string }) {
  return (
    <div className={`phone ${className}`.trim()} aria-hidden>
      <div className="phone__screen">
        <div className="phone__status">
          <span>{time}</span>
          <span className="phone__status-icons">
            <i />
            <i />
          </span>
        </div>
        {children}
      </div>
    </div>
  );
}

function Gauge({ value, trend }: { value: number; trend: string }) {
  const id = useId();
  const r = 70;
  const c = 2 * Math.PI * r;
  return (
    <div className="gauge">
      <svg viewBox="0 0 180 180" width="100%" height="100%">
        <defs>
          <linearGradient id={id} x1="0" y1="1" x2="1" y2="0">
            <stop offset="0%" stopColor="#4FCFB0" />
            <stop offset="100%" stopColor="#7DB9EC" />
          </linearGradient>
        </defs>
        <circle cx="90" cy="90" r={r} fill="none" className="gauge__track" strokeWidth="14" />
        <circle
          cx="90"
          cy="90"
          r={r}
          fill="none"
          stroke={`url(#${id})`}
          strokeWidth="14"
          strokeLinecap="round"
          strokeDasharray={`${c * 0.78} ${c}`}
          transform="rotate(130 90 90)"
        />
      </svg>
      <div className="gauge__readout">
        <span className="gauge__value">{value}</span>
        <span className="gauge__unit">mg/dL</span>
      </div>
      <span className="gauge__trend">
        <TrendDownIcon width={14} height={14} />
        {trend}
      </span>
    </div>
  );
}

function TabBar({ tabs }: { tabs: string[] }) {
  return (
    <div className="app-tabs">
      {tabs.map((tab, i) => (
        <span key={tab} className={i === 0 ? 'is-active' : undefined}>
          <i />
          {tab}
        </span>
      ))}
    </div>
  );
}

/** Home screen at 14:40: in range, falling slowly. */
export function PhoneHome({ className }: { className?: string }) {
  const t = useCopy(copy);
  return (
    <Phone time="14:40" className={className}>
      <div className="app-home">
        <div className="app-home__hello">
          <strong>{t.hello}</strong>
          <span>{t.date}</span>
        </div>
        <div className="app-card">
          <Gauge value={112} trend={t.fallingSlowly} />
          <span className="app-chip app-chip--ok">
            <CheckIcon width={14} height={14} /> {t.allGood}
          </span>
          <div className="app-note">
            <strong>{t.in30}</strong>
            <span>{t.inRange}</span>
          </div>
        </div>
      </div>
      <TabBar tabs={t.tabs} />
    </Phone>
  );
}

/**
 * Same phone at 15:00, when the forecast (DVT-81) predicts a low: the alert
 * sheet. Like the backend's alert text, it gives no quantities, and it says
 * the forecast is experimental (SRS RNF07, UC113).
 */
export function PhoneAlert({ className }: { className?: string }) {
  const t = useCopy(copy);
  return (
    <Phone time="15:00" className={className}>
      <div className="app-home app-home--dimmed">
        <div className="app-home__hello">
          <strong>{t.hello}</strong>
          <span>{t.date}</span>
        </div>
        <div className="app-card">
          <Gauge value={104} trend={t.falling} />
        </div>
      </div>
      <div className="app-sheet">
        <span className="app-sheet__icon">
          <WarningIcon width={22} height={22} />
        </span>
        <strong className="app-sheet__title">{t.alertTitle}</strong>
        <p>{t.alertWhy}</p>
        <p>
          <b>{t.alertDo}</b>
        </p>
        <p className="app-sheet__note">{t.experimental}</p>
        <span className="app-sheet__actions">
          <span className="app-btn app-btn--primary">
            <CheckIcon width={14} height={14} /> {t.ok}
          </span>
          <span className="app-btn">{t.details}</span>
        </span>
      </div>
    </Phone>
  );
}
