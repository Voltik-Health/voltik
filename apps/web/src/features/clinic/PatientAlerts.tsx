import { useState } from 'react';

import type { AlertPage } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Loaded } from '../../components/ui/states';
import { AlertList } from '../alerts/AlertList';
import { useCopy } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';

const copy = {
  pt: { title: 'Alertas recentes', none: 'Ainda não houve alertas.', all: (n: number) => `Ver os ${n} alertas` },
  en: { title: 'Recent alerts', none: 'There have been no alerts yet.', all: (n: number) => `See all ${n} alerts` },
};
const FEW = 3;

/** The alerts of a patient, the newest first. */
export function PatientAlerts({ base }: { base: string }) {
  const t = useCopy(copy);
  const alerts = useGet<AlertPage>(`${base}/alerts`, { every: LISTS });
  const [all, setAll] = useState(false);
  return (
    <section className="block" aria-labelledby="alerts">
      <h2 id="alerts">{t.title}</h2>
      <Loaded query={alerts} isEmpty={({ items }) => items.length === 0} empty={<p className="muted">{t.none}</p>}>
        {({ items }) => (
          <>
            <AlertList readOnly items={items.slice(0, all ? undefined : FEW).map((alert) => ({ alert }))} />
            {items.length > FEW && !all && (
              <Button look="quiet" onClick={() => setAll(true)}>
                {t.all(items.length)}
              </Button>
            )}
          </>
        )}
      </Loaded>
    </section>
  );
}
