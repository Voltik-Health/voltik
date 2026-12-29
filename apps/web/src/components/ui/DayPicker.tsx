import { useState } from 'react';

import { useCopy } from '../../features/i18n/useLocale';
import { addDays } from '../../lib/dates';
import { ChevronLeftIcon, ChevronRightIcon } from '../icons';

const copy = {
  pt: { before: 'Dia anterior', after: 'Dia seguinte', day: 'Dia' },
  en: { before: 'Previous day', after: 'Next day', day: 'Day' },
};

type Props = {
  /** 'YYYY-MM-DD'. */
  day: string;
  min: string;
  max: string;
  onChange: (day: string) => void;
};

/** One day: the one before, the one after, or any other in the calendar of the browser. */
export function DayPicker({ day, min, max, onChange }: Props) {
  const t = useCopy(copy);
  // What is being typed, while it is not a day yet ('2' of 2026 is the year 2).
  const [draft, setDraft] = useState<string | null>(null);

  function type(text: string) {
    const valid = text >= min && text <= max;
    setDraft(valid ? null : text);
    if (valid) onChange(text);
  }

  return (
    <div className="day-picker">
      <button type="button" className="round" aria-label={t.before} disabled={day <= min} onClick={() => onChange(addDays(day, -1))}>
        <ChevronLeftIcon />
      </button>
      <input
        type="date"
        aria-label={t.day}
        value={draft ?? day}
        min={min}
        max={max}
        onChange={(e) => type(e.target.value)}
        onBlur={() => setDraft(null)}
      />
      <button type="button" className="round" aria-label={t.after} disabled={day >= max} onClick={() => onChange(addDays(day, 1))}>
        <ChevronRightIcon />
      </button>
    </div>
  );
}
