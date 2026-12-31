import { Link } from 'react-router';

import type { IrisInsight } from '../../api/types';
import { ApiError } from '../../api/client';
import { IrisMark } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';

const copy = {
  pt: { talk: 'Falar com a Iris', consent: 'A Iris pode resumir os seus registos e responder a perguntas sobre eles. Só começa se autorizar.' },
  en: { talk: 'Talk to Iris', consent: 'Iris can sum up your records and answer questions about them. It only starts if you agree.' },
};

/** The sentence of the day, written by Iris. Without one there is nothing to show; without consent, what Iris can do. */
export function IrisTip() {
  const t = useCopy(copy);
  const tip = useGet<IrisInsight | null>(`/v1/me/iris/insight?language=${useLocale()}`);
  const needsConsent = tip.error instanceof ApiError && tip.error.code === 'consent_required';
  if (!tip.data && !needsConsent) return null;
  return (
    <aside className="iris-tip" aria-label="Iris">
      <IrisMark size={56} />
      <div>
        <p>{tip.data?.text ?? t.consent}</p>
        <Link to="/portal/paciente/iris">{t.talk}</Link>
      </div>
    </aside>
  );
}
