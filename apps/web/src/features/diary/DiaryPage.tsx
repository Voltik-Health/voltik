import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';

import type { ActivityList, GlucoseReadingPage, InsulinLogList, Meal, MealList, Patient } from '../../api/types';
import { query } from '../../api/client';
import { CupIcon, DiaryIcon, DropIcon, RunIcon, SyringeIcon } from '../../components/icons';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { DayPicker } from '../../components/ui/DayPicker';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useToast } from '../../components/ui/useToast';
import { addDays, dayName, dayOf, daysToInstants, durationText, longDayText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { useNow } from '../../lib/useNow';
import { useCopy, useLocale } from '../i18n/useLocale';
import { together, useGet, useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';
import { ActivityDialog } from './ActivityDialog';
import { CHANGES, entriesOf, PATHS, type Entry } from './entries';
import { EntryRow } from './EntryRow';
import { InsulinDialog } from './InsulinDialog';
import { PrickDialog } from './PrickDialog';
import { sumOf } from './sums';
import { mealNames } from './texts';
import './diary.css';

const pt = {
  title: 'Diário',
  log: 'Registar',
  meal: 'Refeição',
  mealAbout: 'Conta os hidratos por si',
  insulin: 'Insulina',
  insulinAbout: 'A dose que tomou',
  activity: 'Atividade',
  activityAbout: 'Caminhar, correr, trabalho',
  prick: 'Picada',
  prickAbout: 'O valor do medidor',
  plan: 'Planear refeição',
  planAbout: 'Fica pronta para esse dia',
  sums: 'O dia em números',
  eatenCarbs: (g: string) => `${g} g de hidratos comidos`,
  plannedCarbs: (g: string) => `${g} g planeados`,
  rapid: (units: string) => `${units} U de insulina rápida`,
  basal: (units: string) => `${units} U de insulina lenta`,
  active: (time: string) => `${time} de atividade`,
  hours: 'Por horas',
  planned: 'Planeado',
  empty: 'Ainda não há registos',
  emptyAbout: 'Registe uma refeição, a insulina, uma picada ou atividade.',
  emptyPlan: 'Nada planeado',
  emptyPlanAbout: 'Pode deixar as refeições já escolhidas.',
  sure: { meal: 'Apagar esta refeição?', insulin: 'Apagar esta insulina?', activity: 'Apagar esta atividade?', prick: 'Apagar esta picada?' } satisfies Record<Entry['kind'], string>,
  sureAbout: 'Deixa de contar para este dia e para os relatórios novos.',
  yes: 'Sim, apagar',
  removed: 'Apagado',
  eaten: (meal: string, g: string) => `${meal}: ${g} g guardados`,
};
const en: typeof pt = {
  title: 'Diary',
  log: 'Log',
  meal: 'Meal',
  mealAbout: 'Counts the carbs for you',
  insulin: 'Insulin',
  insulinAbout: 'The dose you took',
  activity: 'Activity',
  activityAbout: 'Walking, running, work',
  prick: 'Finger-prick',
  prickAbout: 'The value on your meter',
  plan: 'Plan a meal',
  planAbout: 'Ready for that day',
  sums: 'The day in figures',
  eatenCarbs: (g) => `${g} g of carbs eaten`,
  plannedCarbs: (g) => `${g} g planned`,
  rapid: (units) => `${units} U of rapid insulin`,
  basal: (units) => `${units} U of long-acting insulin`,
  active: (time) => `${time} of activity`,
  hours: 'By time',
  planned: 'Planned',
  empty: 'Nothing logged yet',
  emptyAbout: 'Log a meal, insulin, a finger-prick or activity.',
  emptyPlan: 'Nothing planned',
  emptyPlanAbout: 'You can choose your meals ahead of time.',
  sure: { meal: 'Delete this meal?', insulin: 'Delete this insulin?', activity: 'Delete this activity?', prick: 'Delete this finger-prick?' },
  sureAbout: 'It will no longer count for this day or for new reports.',
  yes: 'Yes, delete',
  removed: 'Deleted',
  eaten: (meal, g) => `${meal}: ${g} g saved`,
};

const FIRST_DAY = '2020-01-01';
/** How far ahead a meal can be planned. */
const DAYS_AHEAD = 14;

/**
 * "Diário": one day of records. The address says which day it is and which form is
 * open (`?dia=2026-12-29&registar=insulina`), so the home can link straight to a form.
 */
export function DiaryPage() {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const [params, setParams] = useSearchParams();
  const today = dayOf(useNow());
  const last = addDays(today, DAYS_AHEAD);
  const asked = params.get('dia') ?? today;
  const day = /^\d{4}-\d\d-\d\d$/.test(asked) && asked >= FIRST_DAY && asked <= last ? asked : today;
  // Nothing can have been taken or measured on a day that has not come yet.
  const future = day > today;
  const form = future ? null : params.get('registar');

  const range = query(daysToInstants(day, day));
  const records = together<[Patient, MealList, InsulinLogList, ActivityList, GlucoseReadingPage]>(
    useGet('/v1/me/patient'),
    useGet(`${PATHS.meal}?date=${day}`),
    useGet(PATHS.insulin + range),
    useGet(PATHS.activity + range),
    useGet(PATHS.prick + range),
  );

  const goTo = (next: string) => setParams(next === today ? {} : { dia: next }, { replace: true });
  const open = (name: string) => `?${new URLSearchParams({ ...(day !== today && { dia: day }), registar: name })}`;
  const close = () => goTo(day);

  return (
    <div className="page">
      <PageHead title={t.title} about={dayName(day, locale)}>
        <p className="muted diary__day">{longDayText(day, locale)}</p>
        <DayPicker day={day} today={today} min={FIRST_DAY} max={last} onChange={goTo} />
      </PageHead>

      <nav className="log-tiles" aria-label={t.log}>
        <Link to={`refeicao${day === today ? '' : `?dia=${day}`}`}>
          <CupIcon />
          <b>{future ? t.plan : t.meal}</b>
          <small>{future ? t.planAbout : t.mealAbout}</small>
        </Link>
        {!future && (
          <>
            <Link to={open('insulina')}>
              <SyringeIcon />
              <b>{t.insulin}</b>
              <small>{t.insulinAbout}</small>
            </Link>
            <Link to={open('atividade')}>
              <RunIcon />
              <b>{t.activity}</b>
              <small>{t.activityAbout}</small>
            </Link>
            <Link to={open('picada')}>
              <DropIcon />
              <b>{t.prick}</b>
              <small>{t.prickAbout}</small>
            </Link>
          </>
        )}
      </nav>

      <Loaded query={records} tall>
        {([limits, meals, insulin, activities, readings]) => (
          <>
            <Day limits={limits} meals={meals.items} insulin={insulin.items} activities={activities.items} readings={readings.items} future={future} />
            {form === 'insulina' && <InsulinDialog day={day} onClose={close} />}
            {form === 'atividade' && <ActivityDialog day={day} onClose={close} />}
            {form === 'picada' && <PrickDialog day={day} limits={limits} onClose={close} />}
          </>
        )}
      </Loaded>
    </div>
  );
}

type DayProps = Parameters<typeof entriesOf>[0] & { limits: Patient; future: boolean };

/** The sums of the day, what happened by hours and what is still planned. */
function Day({ limits, future, ...records }: DayProps) {
  const t = useCopy({ pt, en });
  const names = useCopy(mealNames);
  const locale = useLocale();
  const toast = useToast();
  const errorText = useErrorText();
  const [removing, setRemoving] = useState<Entry | null>(null);
  const remove = useSend(removing ? CHANGES[removing.kind] : []);
  const eat = useSend<Meal>(CHANGES.meal);

  const { done, planned } = entriesOf(records);
  const sum = sumOf(records.meals, records.insulin, records.activities);

  function eaten(meal: Meal) {
    eat.mutate(
      { method: 'POST', path: `${PATHS.meal}/${meal.id}/eaten`, body: {} },
      { onSuccess: (saved) => toast(t.eaten(names[saved.meal_type], num(saved.total_carbs_g, locale))), onError: (error) => toast(errorText(error)) },
    );
  }

  function confirmed(entry: Entry) {
    remove.mutate(
      { method: 'DELETE', path: `${PATHS[entry.kind]}/${entry.id}` },
      { onSuccess: () => toast(t.removed), onError: (error) => toast(errorText(error)), onSettled: () => setRemoving(null) },
    );
  }

  if (!done.length && !planned.length) {
    return (
      <EmptyState icon={<DiaryIcon />} title={future ? t.emptyPlan : t.empty}>
        {future ? t.emptyPlanAbout : t.emptyAbout}
      </EmptyState>
    );
  }

  return (
    <>
      <ul className="facts" aria-label={t.sums}>
        {(!future || sum.carbs > 0) && (
          <li>
            <CupIcon /> {t.eatenCarbs(num(sum.carbs, locale))}
          </li>
        )}
        {sum.planned > 0 && <li>{t.plannedCarbs(num(sum.planned, locale))}</li>}
        {sum.rapid > 0 && (
          <li>
            <SyringeIcon /> {t.rapid(num(sum.rapid, locale))}
          </li>
        )}
        {sum.basal > 0 && <li>{t.basal(num(sum.basal, locale))}</li>}
        {sum.minutes > 0 && (
          <li>
            <RunIcon /> {t.active(durationText(sum.minutes))}
          </li>
        )}
      </ul>

      {planned.length > 0 && (
        <section className="block" aria-labelledby="planned">
          <h2 id="planned">{t.planned}</h2>
          <ol className="rows">
            {planned.map((entry) => (
              <EntryRow key={entry.id} entry={entry} limits={limits} onRemove={setRemoving} onEaten={future ? undefined : eaten} busy={eat.isPending} />
            ))}
          </ol>
        </section>
      )}

      {done.length > 0 && (
        <section className="sheet" aria-labelledby="by-hour">
          <h2 id="by-hour">{t.hours}</h2>
          <ol className="rows">
            {done.map((entry) => (
              <EntryRow key={entry.id} entry={entry} limits={limits} onRemove={setRemoving} />
            ))}
          </ol>
        </section>
      )}

      {removing && (
        <ConfirmDialog title={t.sure[removing.kind]} yes={t.yes} onYes={() => confirmed(removing)} busy={remove.isPending} onClose={() => setRemoving(null)}>
          <p>{t.sureAbout}</p>
        </ConfirmDialog>
      )}
    </>
  );
}
