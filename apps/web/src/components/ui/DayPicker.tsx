import { useState } from 'react';

import { useCopy, useLocale } from '../../features/i18n/useLocale';
import { addDays, longDayText, mondayOf, weekdayText } from '../../lib/dates';
import { ChevronLeftIcon, ChevronRightIcon } from '../icons';

const copy = {
  pt: { before: 'Semana anterior', after: 'Semana seguinte', today: 'Hoje', short: 'hoje', other: 'Outro dia', week: 'Dias da semana' },
  en: { before: 'Previous week', after: 'Next week', today: 'Today', short: 'Today', other: 'Another day', week: 'Days of the week' },
};

type Props = {
  /** 'YYYY-MM-DD', as the other three. */
  day: string;
  today: string;
  min: string;
  max: string;
  onChange: (day: string) => void;
};

/**
 * One day: any of its week, the same one in the weeks beside it, or any other in the
 * calendar of the browser. Two pieces for the head of a page or of a block: the
 * buttons go beside the title and the week goes under them.
 */
export function DayPicker({ day, today, min, max, onChange }: Props) {
  const t = useCopy(copy);
  const locale = useLocale();
  // What is being typed, while it is not a day yet ('2' of 2026 is the year 2).
  const [draft, setDraft] = useState<string | null>(null);
  const monday = mondayOf(day);

  function type(text: string) {
    const valid = text >= min && text <= max;
    setDraft(valid ? null : text);
    if (valid) onChange(text);
  }

  /** The same day of another week, or the first or the last one that can be seen. */
  function moveWeek(weeks: number) {
    const next = addDays(day, 7 * weeks);
    onChange(next < min ? min : next > max ? max : next);
  }

  return (
    <>
      <div className="day-tools">
        <button type="button" className="round" aria-label={t.before} disabled={monday <= min} onClick={() => moveWeek(-1)}>
          <ChevronLeftIcon />
        </button>
        <button type="button" className="button button--soft" onClick={() => onChange(today)}>
          {t.today}
        </button>
        <button type="button" className="round" aria-label={t.after} disabled={addDays(monday, 7) > max} onClick={() => moveWeek(1)}>
          <ChevronRightIcon />
        </button>
        <input
          type="date"
          aria-label={t.other}
          value={draft ?? day}
          min={min}
          max={max}
          onChange={(e) => type(e.target.value)}
          onBlur={() => setDraft(null)}
        />
      </div>
      <div className="week-days" role="group" aria-label={t.week}>
        {[0, 1, 2, 3, 4, 5, 6].map((i) => {
          const d = addDays(monday, i);
          return (
            <button key={d} type="button" aria-pressed={d === day} disabled={d < min || d > max} onClick={() => onChange(d)}>
              <span className="sr-only">{(d === today ? `${t.today}, ` : '') + longDayText(d, locale)}</span>
              <span aria-hidden="true">{d === today ? t.short : weekdayText(d, locale)}</span>
              <strong aria-hidden="true">{Number(d.slice(8))}</strong>
            </button>
          );
        })}
      </div>
    </>
  );
}
