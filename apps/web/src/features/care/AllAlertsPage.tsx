import type { CaregivingAlertPage } from '../../api/types';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { AlertGroups } from '../alerts/AlertGroups';
import { useCopy } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';

const copy = { pt: { title: 'Alertas' }, en: { title: 'Alerts' } };

/** The alerts of everyone the caregiver follows, each one with the name of the person. */
export function AllAlertsPage() {
  const t = useCopy(copy);
  const alerts = useGet<CaregivingAlertPage>('/v1/caregiving/alerts', { every: LISTS });
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} />
      <Loaded query={alerts} tall>
        {({ items }) => <AlertGroups items={items.map(({ alert, patient_full_name: who }) => ({ alert, who }))} />}
      </Loaded>
    </div>
  );
}
