import { useState } from 'react';

import type { Food, FoodList } from '../../api/types';
import { query } from '../../api/client';
import { PlusIcon, SearchIcon } from '../../components/icons';
import { TextField } from '../../components/ui/Field';
import { EmptyState, Loaded } from '../../components/ui/states';
import { num } from '../../lib/numbers';
import { useDebounced } from '../../lib/useDebounced';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { portionOf } from './portions';

const pt = {
  label: 'Procurar comida',
  example: 'Ex.: arroz de pato',
  hint: 'Escreva pelo menos 2 letras.',
  results: 'Alimentos encontrados',
  carbs: (g: string) => `${g} g de hidratos`,
  add: (name: string) => `Juntar ${name}`,
  none: 'Não encontrámos essa comida',
  noneAbout: 'Experimente outro nome ou registe só os hidratos.',
};
const en: typeof pt = {
  label: 'Search food',
  example: 'E.g. arroz de pato',
  hint: 'Type at least 2 letters. The food names are in Portuguese.',
  results: 'Foods found',
  carbs: (g) => `${g} g of carbs`,
  add: (name) => `Add ${name}`,
  none: 'We could not find that food',
  noneAbout: 'Try another name or log only the carbs.',
};

/** Finds a food in the catalogue of the API. `onPick` gets the one that was chosen. */
export function FoodSearch({ onPick }: { onPick: (food: Food) => void }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const [text, setText] = useState('');
  const asked = useDebounced(text.trim());
  const foods = useGet<FoodList>(asked.length < 2 ? null : `/v1/foods${query({ q: asked, limit: 12 })}`, { keep: true });

  return (
    <div className="block">
      <TextField label={t.label} type="search" placeholder={t.example} hint={t.hint} autoComplete="off" value={text} onChange={setText} />
      {asked.length >= 2 && (
        <Loaded
          query={foods}
          isEmpty={({ items }) => items.length === 0}
          empty={
            <EmptyState icon={<SearchIcon />} title={t.none}>
              {t.noneAbout}
            </EmptyState>
          }
        >
          {({ items }) => (
            <>
              <ul className="rows" aria-label={t.results}>
                {items.map((food) => {
                  const { serving } = portionOf(food);
                  return (
                    <li key={food.id}>
                      <button type="button" className="row food" onClick={() => onPick(food)} aria-label={t.add(food.food_name)}>
                        <span className="row__text">
                          <strong lang="pt-PT">{food.food_name}</strong>
                          <span>
                            <span lang="pt-PT">{serving.serving_description}</span>, {t.carbs(num(serving.carbs_g, locale))}
                          </span>
                        </span>
                        <PlusIcon />
                      </button>
                    </li>
                  );
                })}
              </ul>
              {/* The licences of the food tables ask for their name next to the values. */}
              {sourcesOf(items).map((source) => (
                <p key={source} className="muted" lang="pt-PT">
                  {source}
                </p>
              ))}
            </>
          )}
        </Loaded>
      )}
    </div>
  );
}

const sourcesOf = (foods: Food[]): string[] => [...new Set(foods.map((f) => f.source_attribution).filter((s) => s !== null))];
