import { createContext, use } from 'react';

import type { Request } from '../../api/client';
import type { Me, Session } from '../../api/types';

export type SessionState =
  | { status: 'checking' }
  | { status: 'signedOut' }
  /** The API no longer accepts the token: 7 days went by, or the account was closed. */
  | { status: 'expired' }
  /** There is a token, but no answer from the API. */
  | { status: 'unreachable' }
  | { status: 'signedIn'; me: Me };

export type SessionValue = {
  state: SessionState;
  /** `fetch` with the token. The same function between renders. */
  request: Request;
  signIn: (session: Session) => void;
  signOut: () => void;
  retry: () => void;
  updateMe: (me: Me) => void;
};

export const SessionContext = createContext<SessionValue | null>(null);

export function useSession(): SessionValue {
  const value = use(SessionContext);
  if (!value) throw new Error('useSession needs a <SessionProvider> above it');
  return value;
}

/** Inside the portal, where someone is always signed in. */
export function useMe(): Me {
  const { state } = useSession();
  if (state.status !== 'signedIn') throw new Error('useMe is only for the pages behind RequireSession');
  return state.me;
}
