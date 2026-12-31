import { api } from '../api/client';
import type { Session } from '../api/types';
import type { AccountKey } from './people';

/** The same request as a real sign-in. Only the token is made up. */
export const demoSession = (key: AccountKey): Promise<Session> =>
  api<Session>((path, init) => fetch(path, init), '/v1/auth/google', { method: 'POST', body: { id_token: `demo:${key}` } });
