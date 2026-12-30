import { useCallback, useId, useRef, useState } from 'react';

import { CloseIcon, SensorIcon } from '../components/icons';
import { useDismiss } from '../components/useDismiss';
import { useCopy } from '../features/i18n/useLocale';
import { queryClient } from '../features/portal/queryClient';
import { useSession } from '../features/session/sessionContext';
import { change, nameOf, patientIdOf, personOf, readDb, resetDb, type Network, type Situation } from './db';
import { DemoAccounts } from './DemoAccounts';
import { DEMO_CODES, manuel } from './people';
import { demoTexts } from './texts';

const SITUATIONS = ['normal', 'falling', 'low', 'high', 'silent'] as const satisfies Situation[];
const NETWORKS = ['normal', 'slow', 'offline', 'error'] as const satisfies Network[];

/** The controls of the demo, over every page: who is signed in, what the sensor does and how the server answers. */
export function DemoPanel() {
  const t = useCopy(demoTexts);
  const id = useId();
  const { state, signOut } = useSession();
  const [open, setOpen] = useState(false);
  const [db, setDb] = useState(readDb);
  const [value, setValue] = useState(120);
  const root = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const close = useCallback(() => setOpen(false), []);
  useDismiss(open, close, root, button);

  // The simulated sensor is the one of whoever is signed in. For who follows others, Manuel's.
  const own = state.status === 'signedIn' ? patientIdOf(db, state.me.id) : null;
  const patientId = own && db.sensors[own] ? own : manuel.id;
  const situation = db.situation.patientId === patientId ? db.situation.kind : 'normal';

  /** Saves the choice, and has the page ask for everything again. The consultations and the messages do it when the connection comes back. */
  function apply(edit: Parameters<typeof change>[0]) {
    change(edit);
    setDb(readDb());
    void queryClient.invalidateQueries();
    window.dispatchEvent(new Event('online'));
  }

  const simulate = (kind: Situation, manual?: number) => apply((d) => (d.situation = { patientId, kind, since: Date.now(), value: manual }));

  return (
    <div className="demo" ref={root}>
      <button
        ref={button}
        type="button"
        className="demo__open"
        aria-expanded={open}
        aria-controls={id}
        onClick={() => {
          setDb(readDb());
          setOpen(!open);
        }}
      >
        <SensorIcon width={20} height={20} />
        <span>{t.open}</span>
      </button>
      <section id={id} className="demo__panel" aria-label={t.title} hidden={!open}>
        <header>
          <p>{t.intro}</p>
          <button type="button" className="demo__close" aria-label={t.close} onClick={close}>
            <CloseIcon width={20} height={20} />
          </button>
        </header>

        <h2>{t.people}</h2>
        <DemoAccounts onSignIn={() => location.assign('/portal')} />

        <h2>{t.sensor}</h2>
        <p lang="pt-PT">{t.sensorOf(nameOf(db, personOf(db, patientId)!))}</p>
        <div className="demo__choices" role="group" aria-label={t.sensor}>
          {SITUATIONS.map((kind) => (
            <button key={kind} type="button" aria-pressed={situation === kind} onClick={() => simulate(kind)}>
              {t.situations[kind]}
            </button>
          ))}
        </div>
        <div className="demo__value">
          <label htmlFor={`${id}-value`}>
            {t.value}: <output>{value} mg/dL</output>
          </label>
          <input id={`${id}-value`} type="range" min={45} max={320} step={5} value={value} onChange={(e) => setValue(Number(e.target.value))} />
          <button type="button" aria-pressed={situation === 'manual'} onClick={() => simulate('manual', value)}>
            {t.use}
          </button>
        </div>

        <h2>{t.network}</h2>
        <div className="demo__choices" role="group" aria-label={t.network}>
          {NETWORKS.map((network) => (
            <button key={network} type="button" aria-pressed={db.network === network} onClick={() => apply((d) => (d.network = network))}>
              {t.networks[network]}
            </button>
          ))}
        </div>

        <h2>{t.codes}</h2>
        <dl>
          <dt>{t.invite}</dt>
          <dd>{DEMO_CODES.invite}</dd>
          <dt>{t.company}</dt>
          <dd>{DEMO_CODES.company}</dd>
        </dl>

        <button
          type="button"
          className="demo__reset"
          onClick={() => {
            resetDb();
            signOut();
            location.assign('/');
          }}
        >
          {t.reset}
        </button>
      </section>
    </div>
  );
}
