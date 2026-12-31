import { useState } from 'react';

import { ArrowRightIcon } from '../components/icons';
import { clearChoice } from '../features/auth/choice';
import { useCopy } from '../features/i18n/useLocale';
import { useSession } from '../features/session/sessionContext';
import type { AccountKey } from './people';
import { demoSession } from './signIn';
import { demoTexts } from './texts';
import './demo.css';

const KEYS: AccountKey[] = ['manuel', 'ines', 'ana', 'nova'];

/** The people of the demo, as buttons: on the sign-in page and in the panel. */
export function DemoAccounts({ onSignIn }: { onSignIn?: () => void }) {
  const t = useCopy(demoTexts);
  const { state, signIn } = useSession();
  const [busy, setBusy] = useState(false);

  async function enter(key: AccountKey) {
    setBusy(true);
    try {
      clearChoice();
      signIn(await demoSession(key));
      onSignIn?.();
    } finally {
      setBusy(false);
    }
  }

  return (
    <ul className="demo__accounts">
      {KEYS.map((key) => {
        const { name, about } = t.accounts[key];
        const current = state.status === 'signedIn' && state.me.email === `${key}@example.com`;
        return (
          <li key={key}>
            <button type="button" disabled={busy} aria-current={current || undefined} onClick={() => void enter(key)}>
              <span>
                <strong lang="pt-PT">{name}</strong>
                <small>{about}</small>
              </span>
              {current ? <em>{t.now}</em> : <ArrowRightIcon width={18} height={18} />}
            </button>
          </li>
        );
      })}
    </ul>
  );
}
