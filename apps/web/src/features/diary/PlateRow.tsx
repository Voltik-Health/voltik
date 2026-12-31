import { useState } from 'react';

import { MinusIcon, PlusIcon, TrashIcon } from '../../components/icons';
import { num, parseNumber } from '../../lib/numbers';
import { useCopy, useLocale } from '../i18n/useLocale';
import { carbsOf, measureOf, roundQuantity, unitText, type Portion } from './portions';

const copy = {
  pt: { amount: (name: string) => `Quantidade de ${name}`, less: 'Menos', more: 'Mais', remove: (name: string) => `Tirar ${name}`, carbs: (g: string) => `${g} g de hidratos` },
  en: { amount: (name: string) => `Amount of ${name}`, less: 'Less', more: 'More', remove: (name: string) => `Remove ${name}`, carbs: (g: string) => `${g} g of carbs` },
};

type Props = { portion: Portion; onChange: (quantity: number) => void; onRemove: () => void };

/** A food on the plate, with how much of it: with the buttons, or by typing the number. */
export function PlateRow({ portion, onChange, onRemove }: Props) {
  const t = useCopy(copy);
  const locale = useLocale();
  const { food, serving, quantity } = portion;
  const { size, step } = measureOf(serving.serving_description);
  const amount = quantity * size;
  // What is being typed: '1,' is not a number yet.
  const [draft, setDraft] = useState<string | null>(null);

  const change = (next: number) => next > 0 && onChange(roundQuantity(next / size));

  return (
    <li className="row plate-row">
      <div className="row__text">
        <strong lang="pt-PT">{food.food_name}</strong>
        <span>{t.carbs(num(carbsOf(portion), locale))}</span>
      </div>
      <div className="stepper" role="group" aria-label={t.amount(food.food_name)}>
        <button type="button" className="round" aria-label={t.less} disabled={amount <= step} onClick={() => change(amount - step)}>
          <MinusIcon />
        </button>
        <input
          inputMode="decimal"
          autoComplete="off"
          aria-label={t.amount(food.food_name)}
          value={draft ?? num(amount, locale, 2)}
          onChange={(e) => {
            setDraft(e.target.value);
            change(parseNumber(e.target.value) ?? 0);
          }}
          onBlur={() => setDraft(null)}
        />
        <span lang="pt-PT">{unitText(quantity, serving.serving_description)}</span>
        <button type="button" className="round" aria-label={t.more} onClick={() => change(amount + step)}>
          <PlusIcon />
        </button>
      </div>
      <button type="button" className="round round--bare" aria-label={t.remove(food.food_name)} onClick={onRemove}>
        <TrashIcon />
      </button>
    </li>
  );
}
