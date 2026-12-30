import { useState } from 'react';

import type { ClinicalRecord } from '../../api/types';
import { DayPicker } from '../../components/ui/DayPicker';
import { Loaded } from '../../components/ui/states';
import { addDays, dayName, dayOf } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { entriesOf } from '../diary/entries';
import { EntryRow } from '../diary/EntryRow';
import { GlucoseChart } from '../glucose/GlucoseChart';
import { lineOf } from '../glucose/series';
import { useCopy, useLocale } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';
import { recordPath } from './paths';
import '../diary/diary.css';

const copy = {
  pt: { title: 'Dia a dia', chart: 'Glicemia', none: 'Nada registado neste dia.' },
  en: { title: 'Day by day', chart: 'Glucose', none: 'Nothing logged on this day.' },
};

/** One day: the glucose beside what was eaten, taken and done, to see what made it move. */
export function PatientDay({ base }: { base: string }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const now = useNow();
  const today = dayOf(now);
  const [day, setDay] = useState(today);
  const record = useGet<ClinicalRecord>(recordPath(base, { from: day, to: day }, '15m'), { every: LISTS, keep: true });
  return (
    <section className="block" aria-labelledby="day">
      <header className="block__head">
        <h2 id="day">{t.title}</h2>
        <DayPicker day={day} today={today} min={addDays(today, -365)} max={today} onChange={setDay} />
      </header>
      <Loaded query={record} tall>
        {({ from, to, profile, glucose_series: series, meals, insulin_logs: insulin, activities }) => {
          const { done } = entriesOf({ meals, insulin, activities, readings: [] });
          return (
            <div className="cols" aria-busy={record.isPlaceholderData}>
              <GlucoseChart
                title={`${t.chart}, ${dayName(dayOf(from), locale)}`}
                line={lineOf(series, 1)}
                limits={profile}
                from={Date.parse(from)}
                to={Math.min(now, Date.parse(to))}
                updating={record.isPlaceholderData}
              />
              {done.length ? (
                <ul className="rows">
                  {done.map((entry) => (
                    <EntryRow key={entry.id} entry={entry} limits={profile} />
                  ))}
                </ul>
              ) : (
                <p className="muted">{t.none}</p>
              )}
            </div>
          );
        }}
      </Loaded>
    </section>
  );
}
