import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';

import { api, ApiError, type Request } from '../../api/client';
import type { Me, Session } from '../../api/types';
import { SessionContext, type SessionState } from './sessionContext';
import { clearSession, readToken, saveSession, SESSION_KEY } from './storage';

/** `fetch` with the token of whoever is signed in at that moment. */
const authorised: Request = (path, init = {}) => {
  const headers = new Headers(init.headers);
  const token = readToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  return fetch(path, { ...init, headers });
};

/**
 * Who is signed in, for the whole site. When the page opens with a saved token,
 * the API says who it belongs to (`GET /v1/me`); until then the state is
 * 'checking', so a protected page does not send the person to sign in by mistake.
 */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<SessionState>(() => ({ status: readToken() ? 'checking' : 'signedOut' }));
  // Changing this number runs the check again (retry, or another tab signed in or out).
  const [check, setCheck] = useState(0);

  useEffect(() => {
    if (!readToken()) return;
    const controller = new AbortController();
    api<Me>(authorised, '/v1/me', { signal: controller.signal })
      .then((me) => setState({ status: 'signedIn', me }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return;
        const refused = error instanceof ApiError && (error.status === 401 || error.status === 403);
        if (refused) clearSession();
        setState({ status: refused ? 'expired' : 'unreachable' });
      });
    return () => controller.abort();
  }, [check]);

  // Signing out in one tab signs out in all of them.
  useEffect(() => {
    const onStorage = (event: StorageEvent) => {
      if (event.key !== SESSION_KEY && event.key !== null) return;
      setState({ status: readToken() ? 'checking' : 'signedOut' });
      setCheck((n) => n + 1);
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  const request = useCallback<Request>(async (path, init) => {
    const response = await authorised(path, init);
    if (response.status === 401) {
      clearSession();
      setState({ status: 'expired' });
    }
    return response;
  }, []);

  const signIn = useCallback((session: Session) => {
    saveSession(session);
    setState({ status: 'signedIn', me: session.user });
  }, []);

  const signOut = useCallback(() => {
    clearSession();
    setState({ status: 'signedOut' });
  }, []);

  const retry = useCallback(() => {
    setState({ status: readToken() ? 'checking' : 'signedOut' });
    setCheck((n) => n + 1);
  }, []);

  /** After the account changed (a new profile, another name), without asking the API again. */
  const updateMe = useCallback((me: Me) => setState({ status: 'signedIn', me }), []);

  const value = useMemo(
    () => ({ state, request, signIn, signOut, retry, updateMe }),
    [state, request, signIn, signOut, retry, updateMe],
  );
  return <SessionContext value={value}>{children}</SessionContext>;
}
