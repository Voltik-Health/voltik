import { useState } from 'react';

import type { GlucoseLimits } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { dayName, dayOf } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { entriesOf, type Records } from './entries';
import { EntryRow } from './EntryRow';
import './diary.css';

const copy = {
  pt: { none: 'Nada registado nestes dias.', all: (n: number) => `Ver os ${n} registos` },
  en: { none: 'Nothing logged on these days.', all: (n: number) => `See all ${n} entries` },
};
const FEW = 6;

/** The diary of someone who is followed, day by day, the newest first. It is only to be read. */
export function RecordDays({ records, limits }: { records: Records; limits: GlucoseLimits }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const [all, setAll] = useState(false);
  const { done } = entriesOf(records);
  if (!done.length) return <p className="muted">{t.none}</p>;
  const days = Map.groupBy(all ? done : done.slice(0, FEW), (entry) => dayOf(entry.at));
  return (
    <>
      {[...days].map(([day, entries]) => (
        <section key={day} className="record-day">
          <h3>{dayName(day, locale)}</h3>
          <ul className="rows">
            {entries.map((entry) => (
              <EntryRow key={entry.id} entry={entry} limits={limits} />
            ))}
          </ul>
        </section>
      ))}
      {!all && done.length > FEW && (
        <Button look="quiet" onClick={() => setAll(true)}>
          {t.all(done.length)}
        </Button>
      )}
    </>
  );
}
