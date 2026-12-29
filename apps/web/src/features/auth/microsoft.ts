// Sign-in with Microsoft: the authorization code flow with PKCE, the one for apps
// that run in the browser and cannot keep a secret.
// https://learn.microsoft.com/entra/identity-platform/v2-oauth2-auth-code-flow
//
// 1. goToMicrosoft() makes up a secret for this one sign-in (the verifier), keeps it
//    in this tab, and leaves for Microsoft's page with only its hash.
// 2. Microsoft comes back to /entrar with a code in the address.
// 3. tokenFromMicrosoft() exchanges the code, together with the secret, for the ID
//    token. A code stolen on the way is worth nothing without the secret.
import { MICROSOFT_CLIENT_ID } from './config';

const SERVER = 'https://login.microsoftonline.com/common/oauth2/v2.0';
const SCOPE = 'openid profile email';
const KEY = 'voltik-microsoft';

type Attempt = { state: string; nonce: string; verifier: string };

const returnAddress = () => `${location.origin}/entrar`;

const base64url = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const random = () => base64url(crypto.getRandomValues(new Uint8Array(32)));
const sha256 = async (text: string) => base64url(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))));

/** The address of Microsoft's page for a new sign-in. */
export async function microsoftAddress(): Promise<string> {
  const attempt: Attempt = { state: random(), nonce: random(), verifier: random() };
  sessionStorage.setItem(KEY, JSON.stringify(attempt));
  const params = new URLSearchParams({
    client_id: MICROSOFT_CLIENT_ID,
    response_type: 'code',
    response_mode: 'fragment', // after the '#', which browsers never send to a server
    redirect_uri: returnAddress(),
    scope: SCOPE,
    prompt: 'select_account',
    state: attempt.state,
    nonce: attempt.nonce,
    code_challenge: await sha256(attempt.verifier),
    code_challenge_method: 'S256',
  });
  return `${SERVER}/authorize?${params}`;
}

/** Is this page open because Microsoft came back? */
export const isReturn = (hash: string): boolean => /[#&]state=/.test(hash) && /[#&](code|error)=/.test(hash);

/** The ID token, or `null` if the person gave up on Microsoft's page. */
export async function tokenFromMicrosoft(hash: string): Promise<string | null> {
  const answer = new URLSearchParams(hash.replace(/^#/, ''));
  const attempt = JSON.parse(sessionStorage.getItem(KEY) ?? 'null') as Attempt | null;
  sessionStorage.removeItem(KEY);
  if (!attempt || answer.get('state') !== attempt.state) throw new Error('This answer is not for a sign-in that started in this tab');
  if (answer.get('error') === 'access_denied') return null;
  const code = answer.get('code');
  if (!code) throw new Error(`Microsoft: ${answer.get('error')}`);

  const response = await fetch(`${SERVER}/token`, {
    method: 'POST',
    body: new URLSearchParams({
      client_id: MICROSOFT_CLIENT_ID, grant_type: 'authorization_code', code, redirect_uri: returnAddress(), code_verifier: attempt.verifier, scope: SCOPE,
    }),
  });
  if (!response.ok) throw new Error(`Microsoft: HTTP ${response.status}`);
  const { id_token } = (await response.json()) as { id_token: string };
  if (nonceOf(id_token) !== attempt.nonce) throw new Error('This token is not for this sign-in');
  return id_token;
}

/** Only to compare the nonce. Whether the token is really from Microsoft is checked by the API, with its signature. */
function nonceOf(idToken: string): unknown {
  const payload = atob(idToken.split('.')[1]!.replace(/-/g, '+').replace(/_/g, '/'));
  return (JSON.parse(payload) as { nonce?: unknown }).nonce;
}
