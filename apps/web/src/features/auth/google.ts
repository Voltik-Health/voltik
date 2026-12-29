// Sign-in with Google: OpenID Connect, with the ID token already in the answer.
// https://developers.google.com/identity/openid-connect/openid-connect
//
// Google only exchanges a code for an app that has a secret, and a page cannot keep
// one. So we ask for the ID token itself, and for nothing else: this page never gets
// an access token, so it can do nothing in the person's Google account.
import { returnAddress, startAttempt } from './attempt';
import { GOOGLE_CLIENT_ID } from './config';

/** The address of Google's page for a new sign-in. */
export function googleAddress(): string {
  const { state, nonce } = startAttempt('google');
  const params = new URLSearchParams({
    client_id: GOOGLE_CLIENT_ID,
    response_type: 'id_token',
    redirect_uri: returnAddress(),
    scope: 'openid email profile',
    prompt: 'select_account',
    state,
    nonce,
  });
  return `https://accounts.google.com/o/oauth2/v2/auth?${params}`;
}
