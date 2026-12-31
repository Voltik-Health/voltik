import type { Patient } from '../../api/types';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { dayOf, longDayText } from '../../lib/dates';
import { firstName } from '../../lib/names';
import { useNow } from '../../lib/useNow';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { useMe } from '../session/sessionContext';
import { Connections } from './Connections';
import { IrisTip } from './IrisTip';
import { NowSection } from './NowSection';
import { Today } from './Today';
import './home.css';

const copy = { pt: { hello: (name: string) => `Olá, ${name}` }, en: { hello: (name: string) => `Hello, ${name}` } };

/**
 * "Início": the glucose now, what may happen next, what can be logged, the last
 * hours and the day so far. Each part asks for its own data, so a slow one never
 * holds back the value.
 */
export function HomePage() {
  const t = useCopy(copy);
  const locale = useLocale();
  const me = useMe();
  const today = dayOf(useNow());
  const patient = useGet<Patient>('/v1/me/patient');
  return (
    <div className="page">
      <PageHead title={t.hello(firstName(me.full_name))}>
        <p className="muted home__date">{longDayText(today, locale)}</p>
      </PageHead>
      <Loaded query={patient} tall>
        {(limits) => <NowSection limits={limits} />}
      </Loaded>
      <div className="cols">
        <Today day={today} />
        <Connections />
      </div>
      <IrisTip />
    </div>
  );
}
