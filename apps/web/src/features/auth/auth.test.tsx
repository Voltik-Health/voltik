import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { Me } from '../../api/types';
import { renderRoute } from '../../test/renderRoute';
import { readToken, saveSession } from '../session/storage';
import { readChoice } from './choice';
import { isReturn, microsoftAddress, tokenFromMicrosoft } from './microsoft';

const me: Me = {
  id: 'u1', email: null, full_name: 'Ana', phone: null, profile_photo_url: null, account_status: 'active', profile_types: [], created_at: '2026-10-01T09:00:00Z',
};
const session = () => ({ access_token: 'voltik-token', token_type: 'Bearer' as const, expires_at: new Date(Date.now() + 3_600_000).toISOString(), user: me });
const jwt = (claims: object) => `x.${btoa(JSON.stringify(claims))}.x`;

const fetchMock = vi.fn<typeof fetch>();
const answers = (status: number, body: unknown) => fetchMock.mockImplementation(() => Promise.resolve(new Response(JSON.stringify(body), { status })));

beforeEach(() => {
  sessionStorage.clear();
  vi.stubGlobal('fetch', fetchMock.mockReset());
});
afterEach(() => vi.unstubAllGlobals());

/** Google's script, as far as the page uses it: a button that gives an ID token. */
async function withGoogle(credential: string) {
  let give: ((answer: { credential: string }) => void) | undefined;
  window.google = {
    accounts: {
      id: {
        initialize: ({ callback }) => (give = callback),
        renderButton: (parent) => {
          const button = document.createElement('button');
          button.textContent = 'Google';
          button.onclick = () => give!({ credential });
          parent.append(button);
        },
      },
    },
  };
  document.querySelector('script[src="https://accounts.google.com/gsi/client"]')?.dispatchEvent(new Event('load'));
  return screen.findByRole('button', { name: 'Google' });
}

describe('sign-in with Google', () => {
  it('exchanges the token of Google for a session and opens the portal', async () => {
    const { router } = renderRoute('/registar');
    await userEvent.click(screen.getByText('Cuido de alguém'));
    await userEvent.type(screen.getByLabelText('Código de convite'), 'K7MQ 2XRP');
    const button = await withGoogle('google-id-token');
    answers(200, session());
    await userEvent.click(button);

    await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));
    const [path, init] = fetchMock.mock.calls[0]!;
    expect([path, init?.method, init?.body]).toEqual(['/v1/auth/google', 'POST', '{"id_token":"google-id-token"}']);
    expect(readToken()).toBe('voltik-token');
    expect(readChoice()).toEqual({ role: 'cuidador', code: 'K7MQ 2XRP' });
  });

  it.each([
    [409, 'email_in_use', 'Este email já tem conta na Voltik.'],
    [403, 'account_pending_deletion', 'Esta conta está desativada.'],
    [503, 'provider_unavailable', 'Entrar com Google encontra-se atualmente indisponível.'],
    [401, 'invalid_provider_token', 'Não foi possível entrar.'],
  ])('says what went wrong: %i %s', async (status, code, text) => {
    renderRoute('/entrar');
    const button = await withGoogle('google-id-token');
    answers(status, { code, message: '', details: [] });
    await userEvent.click(button);
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(readToken()).toBeNull();
  });
});

describe('sign-in with Microsoft', () => {
  const attempt = () => JSON.parse(sessionStorage.getItem('voltik-microsoft')!) as { state: string; nonce: string; verifier: string };

  it('leaves with the hash of a secret that stays in the tab', async () => {
    const url = new URL(await microsoftAddress());
    const { state, nonce, verifier } = attempt();
    expect(url.origin + url.pathname).toBe('https://login.microsoftonline.com/common/oauth2/v2.0/authorize');
    expect(Object.fromEntries(url.searchParams)).toMatchObject({
      response_type: 'code', redirect_uri: `${location.origin}/entrar`, scope: 'openid profile email', code_challenge_method: 'S256', state, nonce,
    });
    const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier)));
    const challenge = url.searchParams.get('code_challenge')!;
    expect(challenge).toMatch(/^[\w-]{43}$/);
    expect(atob(challenge.replace(/-/g, '+').replace(/_/g, '/'))).toBe(String.fromCharCode(...hash));
    expect(url.href).not.toContain(verifier);
  });

  it('comes back with a code, exchanges it and opens the portal, without leaving the code in the address', async () => {
    await microsoftAddress();
    const { state, nonce, verifier } = attempt();
    const idToken = jwt({ nonce });
    fetchMock.mockImplementation((path) => Promise.resolve(new Response(JSON.stringify(String(path).startsWith('https:') ? { id_token: idToken } : session()))));
    const { router } = renderRoute(`/entrar#code=abc&state=${state}`);
    await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));

    const [exchange, signIn] = fetchMock.mock.calls;
    expect(exchange![0]).toBe('https://login.microsoftonline.com/common/oauth2/v2.0/token');
    expect(Object.fromEntries(exchange![1]!.body as URLSearchParams)).toMatchObject({ grant_type: 'authorization_code', code: 'abc', code_verifier: verifier });
    expect([signIn![0], signIn![1]?.body]).toEqual(['/v1/auth/microsoft', JSON.stringify({ id_token: idToken })]);
    expect(router.state.location.hash).toBe('');
  });

  it('refuses an answer that did not start in this tab, or a token of another sign-in', async () => {
    await expect(tokenFromMicrosoft('#code=abc&state=forged')).rejects.toThrow(/did not start|started in this tab/);
    await microsoftAddress();
    answers(200, { id_token: jwt({ nonce: 'another' }) });
    await expect(tokenFromMicrosoft(`#code=abc&state=${attempt().state}`)).rejects.toThrow(/not for this sign-in/);
  });

  it('gives nothing when the person gives up on Microsoft’s page', async () => {
    await microsoftAddress();
    await expect(tokenFromMicrosoft(`#error=access_denied&state=${attempt().state}`)).resolves.toBeNull();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('knows a return from a link to a section', () => {
    expect(isReturn('#code=a&state=b')).toBe(true);
    expect(isReturn('#error=access_denied&state=b')).toBe(true);
    expect(isReturn('#como-funciona')).toBe(false);
  });
});

it('whoever is signed in goes straight to the portal, or to where they were going', async () => {
  saveSession(session());
  answers(200, me);
  const { router } = renderRoute('/entrar');
  await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));
});
