// Sign-in with Microsoft: the authorization code flow with PKCE, the one for apps
// that run in the browser and cannot keep a secret.
// https://learn.microsoft.com/entra/identity-platform/v2-oauth2-auth-code-flow
//
// 1. microsoftAddress() makes up a secret for this one sign-in (the verifier), which
//    stays in this tab. Only its hash goes to Microsoft's page.
// 2. Microsoft comes back to /entrar with a code in the address.
// 3. exchangeCode() gives the code and the secret, and gets the ID token. A code
//    stolen on the way is worth nothing without the secret.
import { base64url, returnAddress, startAttempt } from './attempt';
import { MICROSOFT_CLIENT_ID } from './config';

const SERVER = 'https://login.microsoftonline.com/common/oauth2/v2.0';
const SCOPE = 'openid profile email';

const sha256 = async (text: string) => base64url(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))));

/** The address of Microsoft's page for a new sign-in. */
export async function microsoftAddress(): Promise<string> {
  const { state, nonce, verifier } = startAttempt('microsoft');
  const params = new URLSearchParams({
    client_id: MICROSOFT_CLIENT_ID,
    response_type: 'code',
    response_mode: 'fragment', // the answer after the '#'
    redirect_uri: returnAddress(),
    scope: SCOPE,
    prompt: 'select_account',
    state,
    nonce,
    code_challenge: await sha256(verifier),
    code_challenge_method: 'S256',
  });
  return `${SERVER}/authorize?${params}`;
}

export async function exchangeCode(code: string, verifier: string): Promise<string> {
  const response = await fetch(`${SERVER}/token`, {
    method: 'POST',
    body: new URLSearchParams({
      client_id: MICROSOFT_CLIENT_ID, grant_type: 'authorization_code', code, redirect_uri: returnAddress(), code_verifier: verifier, scope: SCOPE,
    }),
  });
  if (!response.ok) throw new Error(`Microsoft: HTTP ${response.status}`);
  return ((await response.json()) as { id_token: string }).id_token;
}
