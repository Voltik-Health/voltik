import type { ReactNode } from 'react';

import type { GlucoseLimits, Meal } from '../../api/types';
import { CheckIcon, CupIcon, DropIcon, RunIcon, SyringeIcon, TrashIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { Chip } from '../../components/ui/Chip';
import { durationText } from '../../lib/dates';
import { classify } from '../../lib/glucose';
import { num } from '../../lib/numbers';
import { glucoseTexts, toneOf } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import type { Entry } from './entries';
import { amountText } from './portions';
import { activityText, insulinNames, intensityNames, mealNames } from './texts';

const pt = {
  prick: 'Picada no dedo',
  effort: (word: string) => `Esforço ${word.toLowerCase()}`,
  onlyCarbs: 'Só hidratos',
  after: (delta: string) => `Duas horas depois: ${delta} mg/dL`,
  eaten: 'Já comi',
  remove: (what: string, clock: string) => `Apagar ${what}, ${clock}`,
};
const en: typeof pt = {
  prick: 'Finger-prick',
  effort: (word) => `${word} effort`,
  onlyCarbs: 'Carbs only',
  after: (delta) => `Two hours later: ${delta} mg/dL`,
  eaten: 'I ate this',
  remove: (what, clock) => `Delete ${what}, ${clock}`,
};

type Props = {
  entry: Entry;
  limits: GlucoseLimits;
  /** Without it the line is only to be read: the diary of someone else. */
  onRemove?: (entry: Entry) => void;
  /** For a planned meal. Without it there is no button. */
  onEaten?: (meal: Meal) => void;
  busy?: boolean;
};

/** One line of the day: the hour, what it was and how much. */
export function EntryRow({ entry, limits, onRemove, onEaten, busy }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const { icon, title, detail, value } = useWords(entry, limits);
  return (
    <li className="row entry">
      <time className="entry__clock">{entry.clock}</time>
      <span className="badge">{icon}</span>
      <div className="row__text">
        <strong>{title}</strong>
        {detail && <span>{detail}</span>}
        {entry.kind === 'meal' && entry.meal.postprandial_delta_mg_dl !== null && (
          <span>{t.after(`${entry.meal.postprandial_delta_mg_dl > 0 ? '+' : ''}${num(entry.meal.postprandial_delta_mg_dl, locale)}`)}</span>
        )}
      </div>
      <span className="entry__value">{value}</span>
      {onEaten && entry.kind === 'meal' && (
        <Button look="soft" icon={<CheckIcon width={20} height={20} />} busy={busy} onClick={() => onEaten(entry.meal)}>
          {t.eaten}
        </Button>
      )}
      {onRemove && (
        <button type="button" className="round round--bare" aria-label={t.remove(title, entry.clock)} onClick={() => onRemove(entry)}>
          <TrashIcon />
        </button>
      )}
    </li>
  );
}

/** The icon, the name, the details and the figure of each kind of record. */
function useWords(entry: Entry, limits: GlucoseLimits): { icon: ReactNode; title: string; detail: ReactNode; value: ReactNode } {
  const t = useCopy({ pt, en });
  const meals = useCopy(mealNames);
  const insulin = useCopy(insulinNames);
  const effort = useCopy(intensityNames);
  const states = useCopy(glucoseTexts).states;
  const locale = useLocale();
  switch (entry.kind) {
    case 'meal': {
      const { meal } = entry;
      // The names of the food stay in the language they have in the catalogue.
      const foods = meal.items.map((i) => `${i.food_name} (${amountText(i.serving_quantity, i.serving_description, locale)})`);
      return {
        icon: <CupIcon />,
        title: meals[meal.meal_type],
        detail: foods.length ? <span lang="pt-PT">{foods.join(', ')}</span> : t.onlyCarbs,
        value: `${num(meal.total_carbs_g, locale)} g`,
      };
    }
    case 'insulin':
      return { icon: <SyringeIcon />, title: insulin[entry.log.insulin_type], detail: null, value: `${num(entry.log.dose_units, locale)} U` };
    case 'activity':
      return {
        icon: <RunIcon />,
        title: activityText(entry.activity.activity_name, locale),
        detail: t.effort(effort[entry.activity.intensity]),
        value: durationText(entry.activity.duration_minutes),
      };
    case 'prick': {
      const state = classify(entry.reading.value_mg_dl, limits);
      return {
        icon: <DropIcon />,
        title: t.prick,
        detail: <Chip tone={toneOf[state]}>{states[state]}</Chip>,
        value: `${entry.reading.value_mg_dl} mg/dL`,
      };
    }
  }
}
