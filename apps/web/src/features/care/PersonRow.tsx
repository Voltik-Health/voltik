import { Link } from 'react-router';

import type { FollowedPatient } from '../../api/types';
import { ArrowRightIcon, BellIcon, ChevronRightIcon } from '../../components/icons';
import { Avatar } from '../../components/ui/Avatar';
import { Chip } from '../../components/ui/Chip';
import { agoText } from '../../lib/dates';
import { snapshotState } from '../../lib/glucose';
import { Sparkline } from '../glucose/Sparkline';
import { glucoseTexts, toneOf } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { seesValues } from './followed';
import { HOME } from './paths';

const pt = {
  measured: (when: string) => `Medido ${when}`,
  onlyAlerts: 'Só recebe alertas desta pessoa',
  toSee: (n: number) => (n === 0 ? 'Sem alertas por ver' : n === 1 ? '1 alerta por ver' : `${n} alertas por ver`),
};
const en: typeof pt = {
  measured: (when) => `Measured ${when}`,
  onlyAlerts: 'You only get alerts from this person',
  toSee: (n) => (n === 0 ? 'No unseen alerts' : n === 1 ? '1 unseen alert' : `${n} unseen alerts`),
};

/** One person who is followed: the state in words, the last hours in a small line and the value of now. */
export function PersonRow({ person, now }: { person: FollowedPatient; now: number }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts);
  const locale = useLocale();
  const { full_name: name, latest_glucose: latest, recent_series: series, pending_alerts: pending } = person;
  const values = seesValues(person);
  const state = snapshotState(latest, now);
  return (
    <li>
      <Link className="row row--link person" to={`${HOME}/pessoas/${person.patient_id}`}>
        <Avatar name={name} />
        <span className="row__text">
          <strong>{name}</strong>
          <span>{!values ? t.onlyAlerts : latest ? t.measured(agoText(latest.measured_at, now, locale)) : names.noReadings}</span>
          <span className="person__states">
            {values && <Chip tone={toneOf[state]}>{names.states[state]}</Chip>}
            {(pending > 0 || !values) && (
              <Chip tone={person.pending_critical_alerts > 0 ? 'low' : pending > 0 ? 'high' : 'stale'} icon={<BellIcon />}>
                {t.toSee(pending)}
              </Chip>
            )}
          </span>
        </span>
        {series && <Sparkline points={series} />}
        {latest && (
          <span className={`person__value person__value--${state}`}>
            <strong>{latest.value_mg_dl}</strong>
            <small>
              mg/dL
              {/* Where an old value was going says nothing about now. */}
              {state !== 'stale' && latest.trend !== 'unknown' && (
                <>
                  <ArrowRightIcon className={`trend trend--${latest.trend}`} />
                  <span className="sr-only">, {names.trends[latest.trend]}</span>
                </>
              )}
            </small>
          </span>
        )}
        <ChevronRightIcon className="row__go" />
      </Link>
    </li>
  );
}
