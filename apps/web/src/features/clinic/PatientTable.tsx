import { Link, useLocation } from 'react-router';

import type { ClinicianPatient } from '../../api/types';
import { BellIcon } from '../../components/icons';
import { Avatar } from '../../components/ui/Avatar';
import { Chip } from '../../components/ui/Chip';
import { agoText } from '../../lib/dates';
import { snapshotState } from '../../lib/glucose';
import { num } from '../../lib/numbers';
import { RangeStrip } from '../glucose/RangeBar';
import { glucoseTexts, toneOf } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { diabetesNames, inSentence } from '../profile/texts';
import { HOME } from './paths';
import { inOrder, TIME_BELOW_GOAL } from './patients';

const pt = {
  caption: 'Pacientes que acompanha',
  columns: { name: 'Paciente', now: 'Glicemia agora', range: 'Tempo no intervalo, em 14 dias', alerts: 'Alertas', last: 'Última leitura' },
  first: 'Ver primeiro',
  others: 'Outros pacientes',
  age: (years: number) => `${years} anos`,
  inRange: 'no intervalo',
  below: (percent: string) => `${percent}% abaixo`,
  above: (percent: string) => `${percent}% acima`,
  pending: (n: number) => `${n} por ver`,
  critical: (n: number) => (n === 1 ? '1 crítico em 7 dias' : `${n} críticos em 7 dias`),
  noAlerts: 'Sem alertas',
  noData: 'Sem dados',
};
const en: typeof pt = {
  caption: 'Patients you follow',
  columns: { name: 'Patient', now: 'Glucose now', range: 'Time in range, over 14 days', alerts: 'Alerts', last: 'Last reading' },
  first: 'See first',
  others: 'Other patients',
  age: (years) => `${years} years old`,
  inRange: 'in range',
  below: (percent) => `${percent}% below`,
  above: (percent) => `${percent}% above`,
  pending: (n) => `${n} not seen yet`,
  critical: (n) => (n === 1 ? '1 critical in 7 days' : `${n} critical in 7 days`),
  noAlerts: 'No alerts',
  noData: 'No data',
};

/** A table when there is room, and a list on a phone (clinic.css). Whoever needs a look first is at the top. */
export function PatientTable({ patients, now }: { patients: ClinicianPatient[]; now: number }) {
  const t = useCopy({ pt, en });
  const { first, others } = inOrder(patients, now);
  const groups = [
    { title: t.first, people: first },
    { title: t.others, people: others },
  ].filter(({ people }) => people.length > 0);
  return (
    <table className="patients">
      <caption className="sr-only">{t.caption}</caption>
      <thead>
        <tr>
          {Object.values(t.columns).map((name) => (
            <th key={name} scope="col">
              {name}
            </th>
          ))}
        </tr>
      </thead>
      {groups.map(({ title, people }) => (
        <tbody key={title}>
          {first.length > 0 && (
            <tr className="patients__group">
              <th scope="rowgroup" colSpan={5}>
                {title}
              </th>
            </tr>
          )}
          {people.map((patient) => (
            <PatientRow key={patient.patient_id} patient={patient} now={now} />
          ))}
        </tbody>
      ))}
    </table>
  );
}

function PatientRow({ patient, now }: { patient: ClinicianPatient; now: number }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts);
  const diabetes = useCopy(diabetesNames);
  const locale = useLocale();
  const { search } = useLocation();
  const { full_name: name, latest_glucose: latest, time_in_range_percent: inside, time_below_range_percent: below, pending_alerts: pending, critical_alerts_7d: critical } = patient;
  const state = snapshotState(latest, now);
  return (
    <tr>
      <th scope="row" className="patients__who">
        {/* The page of the patient knows from which list the person came, to go back to it. */}
        <Link to={`${HOME}/pacientes/${patient.patient_id}`} state={{ list: search }}>
          <Avatar name={name} small />
          <span className="row__text">
            <strong>{name}</strong>
            <span>
              {t.age(patient.age)}, {inSentence(diabetes[patient.diabetes_type])}
            </span>
          </span>
        </Link>
      </th>
      <td className="patients__now">
        {latest ? (
          <>
            <span>
              <strong>{latest.value_mg_dl}</strong> mg/dL
            </span>
            <Chip tone={toneOf[state]}>{names.states[state]}</Chip>
          </>
        ) : (
          names.noReadings
        )}
      </td>
      <td className="patients__range">
        {inside === null || below === null ? (
          t.noData
        ) : (
          <>
            <strong>{num(inside, locale, 0)}%</strong> <span className="patients__label">{t.inRange}</span>
            <RangeStrip inside={inside} below={below} />
            <small className={below >= TIME_BELOW_GOAL ? 'patients__below' : undefined}>
              <span>{t.below(num(below, locale, 0))}</span>, {t.above(num(Math.max(0, 100 - inside - below), locale, 0))}
            </small>
          </>
        )}
      </td>
      <td className="patients__alerts">
        {pending > 0 && (
          <Chip tone="high" icon={<BellIcon />}>
            {t.pending(pending)}
          </Chip>
        )}
        {critical > 0 && <Chip tone="low">{t.critical(critical)}</Chip>}
        {pending + critical === 0 && <span className="muted">{t.noAlerts}</span>}
      </td>
      <td className="patients__last">{latest && agoText(latest.measured_at, now, locale)}</td>
    </tr>
  );
}
