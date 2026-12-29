import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';

import type { Meal, MealCreate, MealType } from '../../api/types';
import { CupIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { ChoiceField, SelectField, TextField } from '../../components/ui/Field';
import { PageHead } from '../../components/ui/PageHead';
import { Segmented } from '../../components/ui/Segmented';
import { EmptyState } from '../../components/ui/states';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { addDays, clockOf, dayName, dayOf, instantOf } from '../../lib/dates';
import { num, parseNumber } from '../../lib/numbers';
import { useNow } from '../../lib/useNow';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { CHANGES, mealAt, PATHS } from './entries';
import { FoodSearch } from './FoodSearch';
import { PlateRow } from './PlateRow';
import { addTo, totalOf, type Portion } from './portions';
import { mealNames } from './texts';
import './diary.css';

const pt = {
  title: 'Registar refeição',
  plan: 'Planear refeição',
  back: 'Diário',
  how: 'Como quer registar',
  foods: 'Escolher alimentos',
  carbs: 'Só hidratos',
  grams: 'Hidratos da refeição',
  gramsHint: 'Se já sabe os gramas, por exemplo pelo rótulo.',
  noGrams: 'Escreva os gramas, de 0 a 2000.',
  plate: 'A sua refeição',
  empty: 'Ainda não juntou nada',
  emptyAbout: 'Procure um alimento e toque nele para o juntar.',
  noFood: 'Junte pelo menos um alimento.',
  total: 'Hidratos desta refeição',
  about: 'Valor aproximado',
  meal: 'Que refeição é?',
  when: 'Já comeu?',
  eaten: 'Já comi',
  planned: 'Para mais tarde',
  clock: (day: string) => `A que horas? (${day.toLowerCase()})`,
  noClock: 'Diga a que horas foi.',
  future: 'Essa hora ainda não chegou. Escolha “Para mais tarde”.',
  save: 'Guardar refeição',
  saved: (meal: string, g: string) => `${meal}: ${g} g guardados`,
};
const en: typeof pt = {
  title: 'Log a meal',
  plan: 'Plan a meal',
  back: 'Diary',
  how: 'How you want to log it',
  foods: 'Choose foods',
  carbs: 'Carbs only',
  grams: 'Carbs in the meal',
  gramsHint: 'If you already know the grams, for example from the label.',
  noGrams: 'Type the grams, from 0 to 2000.',
  plate: 'Your meal',
  empty: 'Nothing added yet',
  emptyAbout: 'Search for a food and press it to add it.',
  noFood: 'Add at least one food.',
  total: 'Carbs in this meal',
  about: 'Estimated',
  meal: 'Which meal is it?',
  when: 'Have you eaten it?',
  eaten: 'I ate this',
  planned: 'For later',
  clock: (day) => `What time? (${day.toLowerCase()})`,
  noClock: 'Say what time it was.',
  future: 'That time has not come yet. Choose “For later”.',
  save: 'Save meal',
  saved: (meal, g) => `${meal}: ${g} g saved`,
};

/** How many days ahead a meal can be planned. */
const DAYS_AHEAD = 14;

/** Puts a meal together from the food catalogue, or takes only the grams, and saves it as eaten or planned. */
export function MealPage() {
  const t = useCopy({ pt, en });
  const names = useCopy(mealNames);
  const locale = useLocale();
  const toast = useToast();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const send = useSend<Meal>(CHANGES.meal);

  const now = useNow();
  const today = dayOf(now);
  const asked = params.get('dia') ?? today;
  const day = /^\d{4}-\d\d-\d\d$/.test(asked) && asked <= addDays(today, DAYS_AHEAD) ? asked : today;
  const diary = `/portal/paciente/diario${day === today ? '' : `?dia=${day}`}`;

  const [way, setWay] = useState<'foods' | 'carbs'>('foods');
  const [plate, setPlate] = useState<Portion[]>([]);

  const { ref, values, field, onSubmit, showServerErrors } = useForm(
    {
      meal_type: mealAt(clockOf(now)) as string,
      status: day > today ? 'planned' : 'eaten',
      time: day === today ? clockOf(now) : '',
      total_carbs_g: '',
      items: '',
    },
    (v) => {
      const grams = parseNumber(v.total_carbs_g);
      return {
        items: way === 'foods' && !plate.length ? t.noFood : undefined,
        total_carbs_g: way === 'carbs' && (grams === null || grams < 0 || grams > 2000) ? t.noGrams : undefined,
        time: v.status === 'eaten' ? (!v.time ? t.noClock : instantOf(day, v.time).getTime() > Date.now() ? t.future : undefined) : undefined,
      };
    },
  );

  const total = way === 'foods' ? totalOf(plate) : (parseNumber(values.total_carbs_g) ?? 0);
  const changeAt = (index: number, quantity: number) => setPlate((all) => all.map((p, i) => (i === index ? { ...p, quantity } : p)));

  const save = onSubmit((v) => {
    const eaten = v.status === 'eaten';
    const body: MealCreate = {
      meal_type: v.meal_type as MealType,
      status: eaten ? 'eaten' : 'planned',
      meal_date: day,
      ...(eaten ? { eaten_at: instantOf(day, v.time).toISOString() } : v.time && { planned_time: v.time }),
      ...(way === 'foods'
        ? { items: plate.map((p) => ({ serving_id: p.serving.id, serving_quantity: p.quantity, is_eaten: eaten })) }
        : { total_carbs_g: total }),
    };
    send.mutate(
      { method: 'POST', path: PATHS.meal, body, once: true },
      {
        onSuccess: () => {
          toast(t.saved(names[body.meal_type], num(total, locale)));
          void navigate(diary);
        },
        onError: (error) => showServerErrors(error, t.noClock),
      },
    );
  });

  return (
    <div className="page">
      <PageHead title={day > today ? t.plan : t.title} back={{ to: diary, label: t.back }} />
      <form ref={ref} className="cols" noValidate onSubmit={save}>
        <div className="block">
          <Segmented label={t.how} options={[{ id: 'foods', label: t.foods }, { id: 'carbs', label: t.carbs }]} value={way} onChange={setWay} />
          {way === 'foods' ? (
            <FoodSearch onPick={(food) => setPlate((all) => addTo(all, food))} />
          ) : (
            <TextField label={t.grams} hint={t.gramsHint} unit="g" inputMode="decimal" autoComplete="off" {...field('total_carbs_g')} />
          )}
        </div>

        <section className="sheet" aria-labelledby="plate">
          <h2 id="plate">{t.plate}</h2>
          {way === 'foods' &&
            (plate.length ? (
              <ul className="rows">
                {plate.map((portion, i) => (
                  <PlateRow
                    key={portion.food.id}
                    portion={portion}
                    onChange={(quantity) => changeAt(i, quantity)}
                    onRemove={() => setPlate((all) => all.filter((p) => p !== portion))}
                  />
                ))}
              </ul>
            ) : (
              <EmptyState icon={<CupIcon />} title={t.empty}>
                {t.emptyAbout}
              </EmptyState>
            ))}
          <p className="total" role="status">
            <span>
              {t.total} <small>{t.about}</small>
            </span>
            <strong>{num(total, locale)} g</strong>
          </p>

          <SelectField label={t.meal} options={Object.entries(names).map(([value, label]) => ({ value, label }))} {...field('meal_type')} />
          {day === today && (
            <ChoiceField label={t.when} inline options={[{ value: 'eaten', label: t.eaten }, { value: 'planned', label: t.planned }]} {...field('status')} />
          )}
          <TextField label={t.clock(dayName(day, locale))} type="time" {...field('time')} />

          {field('items').error && (
            <p className="field__error" role="alert">
              {field('items').error}
            </p>
          )}
          <FormError error={send.error} />
          <Button type="submit" large busy={send.isPending}>
            {t.save}
          </Button>
        </section>
      </form>
    </div>
  );
}
