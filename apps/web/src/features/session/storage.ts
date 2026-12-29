// The session token, kept in the browser so that a reload does not sign the
// person out. It lasts 7 days and the API has no refresh token. Scripts of other
// sites cannot read it: the Content-Security-Policy only runs our own.
import type { Session } from '../../api/types';

export const SESSION_KEY = 'voltik-session';

type Stored = { token: string; expiresAt: string };

export function readToken(now = Date.now()): string | null {
  try {
    const stored = JSON.parse(localStorage.getItem(SESSION_KEY) ?? 'null') as Stored | null;
    return stored && Date.parse(stored.expiresAt) > now ? stored.token : null;
  } catch {
    return null; // storage blocked, or something else wrote there
  }
}

export function saveSession({ access_token, expires_at }: Session): void {
  localStorage.setItem(SESSION_KEY, JSON.stringify({ token: access_token, expiresAt: expires_at } satisfies Stored));
}

export function clearSession(): void {
  try {
    localStorage.removeItem(SESSION_KEY);
  } catch {
    // Storage blocked: there was nothing to remove.
  }
}
