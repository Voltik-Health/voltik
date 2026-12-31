import type { Attempt } from './attempt';
import { exchangeCode } from './microsoft';

/** Is this page open because Google or Microsoft came back? */
export const isAnswer = (hash: string): boolean => /[#&]state=/.test(hash) && /[#&](id_token|code|error)=/.test(hash);

/** The ID token, or `null` if the person gave up on the page of Google or Microsoft. */
export async function tokenFrom(hash: string, attempt: Attempt): Promise<string | null> {
  const answer = new URLSearchParams(hash.replace(/^#/, ''));
  if (answer.get('state') !== attempt.state) throw new Error('This answer is not for a sign-in that started in this tab');
  if (answer.get('error') === 'access_denied') return null;

  const code = answer.get('code'); // Microsoft
  const idToken = code ? await exchangeCode(code, attempt.verifier) : answer.get('id_token');
  if (!idToken) throw new Error(`${attempt.provider}: ${answer.get('error')}`);
  if (nonceOf(idToken) !== attempt.nonce) throw new Error('This token is not for this sign-in');
  return idToken;
}

/** Only to compare the nonce. Whether the token is genuine is checked by the API, with its signature. */
function nonceOf(idToken: string): unknown {
  const payload = atob(idToken.split('.')[1]!.replace(/-/g, '+').replace(/_/g, '/'));
  return (JSON.parse(payload) as { nonce?: unknown }).nonce;
}
