import type { AlertPage } from '../../api/types';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { useCopy } from '../i18n/useLocale';
import { LIVE, useGet } from '../portal/data';
import { AlertGroups } from './AlertGroups';

const copy = { pt: { title: 'Alertas', back: 'Início' }, en: { title: 'Alerts', back: 'Home' } };

/** The alerts of whoever is signed in, as a patient. */
export function AlertsPage() {
  const t = useCopy(copy);
  const alerts = useGet<AlertPage>('/v1/me/alerts', { every: LIVE });
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente', label: t.back }} />
      <Loaded query={alerts} tall>
        {({ items }) => <AlertGroups items={items.map((alert) => ({ alert }))} />}
      </Loaded>
    </div>
  );
}
