import { useId, type ReactNode } from 'react';

import { CheckIcon, TrendDownIcon, WarningIcon } from '../../components/icons';

// Phone mockups of the Android app, redrawn in HTML/CSS from the prototype
// (_docs/_Documentação/Protótipo). Decorative: the surrounding text says what
// they show, so the whole frame is hidden from screen readers.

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

/** Home screen at 14:40: in range, falling slowly. */
function TabBar() {
  return (
    <div className="app-tabs">
      {['Início', 'Diário', 'Histórico', 'Médico', 'Iris'].map((t, i) => (
        <span key={t} className={i === 0 ? 'is-active' : undefined}>
          <i />
          {t}
        </span>
      ))}
    </div>
  );
}

export function PhoneHome({ className }: { className?: string }) {
  return (
    <Phone time="14:40" className={className}>
      <div className="app-home">
        <div className="app-home__hello">
          <strong>Olá, Manuel</strong>
          <span>Sexta-feira, 27 de novembro</span>
        </div>
        <div className="app-card">
          <Gauge value={112} trend="a descer devagar" />
          <span className="app-chip app-chip--ok">
            <CheckIcon width={14} height={14} /> Tudo bem
          </span>
          <div className="app-note">
            <strong>Daqui a 30 min: cerca de 98 mg/dL</strong>
            <span>Continua dentro do intervalo.</span>
          </div>
        </div>
      </div>
      <TabBar />
    </Phone>
  );
}

/** Same phone at 15:00, when Iris predicts a low: the alert sheet. */
export function PhoneAlert({ className }: { className?: string }) {
  return (
    <Phone time="15:00" className={className}>
      <div className="app-home app-home--dimmed">
        <div className="app-home__hello">
          <strong>Olá, Manuel</strong>
          <span>Sexta-feira, 27 de novembro</span>
        </div>
        <div className="app-card">
          <Gauge value={104} trend="a descer" />
        </div>
      </div>
      <div className="app-sheet">
        <span className="app-sheet__icon">
          <WarningIcon width={22} height={22} />
        </span>
        <strong className="app-sheet__title">Risco de hipoglicemia em cerca de 25 minutos</strong>
        <p>Com o ritmo de trabalho atual, a glicemia vai descer.</p>
        <p>
          <b>Faça uma pausa e coma 15 g de hidratos</b>, por exemplo uma maçã.
        </p>
        <span className="app-sheet__actions">
          <span className="app-btn app-btn--primary">
            <CheckIcon width={14} height={14} /> Já comi
          </span>
          <span className="app-btn">Ver detalhes</span>
        </span>
      </div>
    </Phone>
  );
}
