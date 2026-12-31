// Signing in leaves for the page of Google or of Microsoft, which comes back to
// /entrar with its answer after the '#', the part of an address that browsers never
// send to a server. These random values wait in this tab until then:
//
//   state     comes back in the address: the answer is for a sign-in that started here
//   nonce     comes back inside the ID token: the token was made for this sign-in
//   verifier  goes with the code of Microsoft (microsoft.ts)
export type Provider = 'google' | 'microsoft';
export type Attempt = { provider: Provider; state: string; nonce: string; verifier: string };

const KEY = 'voltik-sign-in';

export const returnAddress = () => `${location.origin}/entrar`;

export const base64url = (bytes: Uint8Array) =>
  btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const random = () => base64url(crypto.getRandomValues(new Uint8Array(32)));

export function startAttempt(provider: Provider): Attempt {
  const attempt = { provider, state: random(), nonce: random(), verifier: random() };
  sessionStorage.setItem(KEY, JSON.stringify(attempt));
  return attempt;
}

/** The sign-in that was waiting. Reading it also forgets it, so an answer only works once. */
export function takeAttempt(): Attempt | null {
  const attempt = JSON.parse(sessionStorage.getItem(KEY) ?? 'null') as Attempt | null;
  sessionStorage.removeItem(KEY);
  return attempt;
}
