import type { CarePermission } from '../../api/types';
import type { Locale } from '../i18n/locale';

type Permission = { name: string; invite: string; sees: string };

/** The three levels of access, in the words of the Android app. */
export const permissionTexts = {
  pt: {
    alerts_only: { name: 'Só alertas', invite: 'Sabe quando precisa de ajuda', sees: 'Só recebe alertas. Não vê os valores.' },
    alerts_and_values: { name: 'Alertas e valores', invite: 'Vê também o valor e o gráfico', sees: 'Vê os alertas e os valores. Não vê o diário.' },
    full_access: { name: 'Tudo', invite: 'Vê também o diário e os relatórios', sees: 'Vê os valores, os alertas, o diário e os relatórios.' },
  } satisfies Record<CarePermission, Permission>,
  en: {
    alerts_only: { name: 'Alerts only', invite: 'Knows when you need help', sees: 'Only gets alerts. Does not see readings.' },
    alerts_and_values: { name: 'Alerts and readings', invite: 'Also sees your glucose and chart', sees: 'Sees alerts and readings. Does not see your diary.' },
    full_access: { name: 'Everything', invite: 'Also sees your diary and reports', sees: 'Sees readings, alerts, diary and reports.' },
  } satisfies Record<CarePermission, Permission>,
};

// What someone is to the person. The API keeps the words, so the web and the app
// save the same ones, in Portuguese, and show them in the language of who is looking.
const RELATIONS = [
  { pt: 'Filho/a', en: 'Child' },
  { pt: 'Marido/mulher', en: 'Partner' },
  { pt: 'Irmão/ã', en: 'Sibling' },
  { pt: 'Vizinho/a', en: 'Neighbour' },
  { pt: 'Colega de trabalho', en: 'Colleague' },
  { pt: 'Outra pessoa', en: 'Someone else' },
];
const OLDER = [
  { pt: 'Filha', en: 'Daughter' },
  { pt: 'Filho', en: 'Son' },
  { pt: 'Pai', en: 'Father' },
  { pt: 'Mãe', en: 'Mother' },
];

/** The choices of a form. What was saved in other words stays as the first one. */
export function relationOptions(locale: Locale, saved?: string | null) {
  const known = RELATIONS.map((r) => ({ value: r.pt, label: r[locale] }));
  return saved && !known.some((o) => o.value === saved) ? [{ value: saved, label: relationText(saved, locale) }, ...known] : known;
}

export const relationText = (saved: string, locale: Locale): string => [...RELATIONS, ...OLDER].find((r) => r.pt === saved || r.en === saved)?.[locale] ?? saved;

/** 'K7MQ2XRP' as people read it out: 'K7MQ 2XRP'. */
export const codeText = (code: string): string => code.replace(/(.{4})(?=.)/g, '$1 ');
