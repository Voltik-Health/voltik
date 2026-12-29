import { BellIcon } from '../../components/icons';
import { EmptyState } from '../../components/ui/states';
import { useCopy } from '../i18n/useLocale';
import { AlertList, type AlertItem } from './AlertList';

const pt = {
  pending: 'Por ver',
  seen: 'Já vistos',
  allSeen: 'Sem alertas por ver.',
  about: 'Ao tocar em «Já vi», a Voltik deixa de avisar as outras pessoas. Confirme primeiro que está tudo bem.',
  noneTitle: 'Sem alertas',
  none: 'Não houve alertas nos últimos dias.',
};
const en: typeof pt = {
  pending: 'Not seen yet',
  seen: 'Already seen',
  allSeen: 'No unseen alerts.',
  about: 'When you tap “Got it”, Voltik stops notifying the other people. First make sure everything is all right.',
  noneTitle: 'No alerts',
  none: 'There were no alerts in the last few days.',
};

/** Alerts, newest first: those that nobody saw yet, and then the others. */
export function AlertGroups({ items }: { items: AlertItem[] }) {
  const t = useCopy({ pt, en });
  const pending = items.filter(({ alert }) => alert.ack_status === 'pending');
  const seen = items.filter(({ alert }) => alert.ack_status !== 'pending');
  if (!items.length)
    return (
      <EmptyState icon={<BellIcon />} title={t.noneTitle}>
        {t.none}
      </EmptyState>
    );
  return (
    <>
      <section className="block" aria-labelledby="pending">
        <h2 id="pending">{t.pending}</h2>
        <p className="lede">{pending.length ? t.about : t.allSeen}</p>
        <AlertList items={pending} />
      </section>
      {seen.length > 0 && (
        <section className="block" aria-labelledby="seen">
          <h2 id="seen">{t.seen}</h2>
          <AlertList items={seen} />
        </section>
      )}
    </>
  );
}
