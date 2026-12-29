import { Link } from 'react-router';

import type { ActivityList, InsulinLogList, MealList } from '../../api/types';
import { query } from '../../api/client';
import { Figure } from '../../components/ui/Figure';
import { Loaded } from '../../components/ui/states';
import { daysToInstants, durationText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { mealNames } from '../diary/texts';
import { sumOf } from '../diary/sums';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';

const copy = {
  pt: { title: 'Hoje', more: 'Ver o diário', carbs: 'Hidratos comidos', insulin: 'Insulina rápida', active: 'Atividade', next: 'Próxima refeição', noNext: 'Nada planeado', planned: (g: string) => `${g} g planeados` },
  en: { title: 'Today', more: 'See the diary', carbs: 'Carbs eaten', insulin: 'Rapid insulin', active: 'Activity', next: 'Next meal', noNext: 'Nothing planned', planned: (g: string) => `${g} g planned` },
};

/** What was logged today, in four figures. */
export function Today({ day }: { day: string }) {
  const t = useCopy(copy);
  const names = useCopy(mealNames);
  const locale = useLocale();
  const range = query(daysToInstants(day, day));
  const meals = useGet<MealList>(`/v1/me/meals?date=${day}`);
  const insulin = useGet<InsulinLogList>(`/v1/me/insulin-logs${range}`);
  const activities = useGet<ActivityList>(`/v1/me/activities${range}`);
  return (
    <section className="block" aria-labelledby="today">
      <header className="block__head">
        <h2 id="today">{t.title}</h2>
        <Link to="/portal/paciente/diario">{t.more}</Link>
      </header>
      <Loaded query={meals}>
        {({ items }) => {
          const sum = sumOf(items, insulin.data?.items ?? [], activities.data?.items ?? []);
          const next = items.find((m) => m.status === 'planned');
          return (
            <dl className="figures">
              <Figure label={t.carbs} value={num(sum.carbs, locale, 0)} unit="g" />
              <Figure label={t.insulin} value={num(sum.rapid, locale)} unit="U" />
              <Figure label={t.active} value={durationText(sum.minutes)} />
              <Figure label={t.next} value={next ? names[next.meal_type] : '–'} note={next ? t.planned(num(next.total_carbs_g, locale, 0)) : t.noNext} />
            </dl>
          );
        }}
      </Loaded>
    </section>
  );
}
