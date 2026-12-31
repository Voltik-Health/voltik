import type { Alert } from '../../api/types';
import { useCopy } from '../i18n/useLocale';
import { useMe } from '../session/sessionContext';
import { canConfirm } from './canConfirm';

const copy = {
  pt: {
    about: 'Ao tocar em «Já vi», a Voltik deixa de avisar as outras pessoas. Confirme primeiro que está tudo bem.',
    others: 'Só quem a Voltik avisou pode dizer que já viu.',
  },
  en: {
    about: 'When you tap “Got it”, Voltik stops notifying the other people. First make sure everything is all right.',
    others: 'Only the people that Voltik notified can say they have seen it.',
  },
};

/** What 'Já vi' does, above the alerts that nobody has seen yet. */
export function AboutPending({ alerts }: { alerts: Alert[] }) {
  const t = useCopy(copy);
  const me = useMe();
  return <p className="lede">{alerts.some((alert) => canConfirm(alert, me.id)) ? t.about : t.others}</p>;
}
