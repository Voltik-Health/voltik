import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { Me } from '../../api/types';
import { renderRoute } from '../../test/renderRoute';
import { readToken, saveSession } from '../session/storage';
import { isAnswer, tokenFrom } from './answer';
import { startAttempt, takeAttempt, type Attempt, type Provider } from './attempt';
import { readChoice } from './choice';
import { googleAddress } from './google';
import { microsoftAddress } from './microsoft';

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

/** Opens /entrar as Google or Microsoft would, with the answer to a sign-in that started in this tab. */
function comeBack(provider: Provider, answer: (attempt: Attempt) => Record<string, string>) {
  const attempt = startAttempt(provider);
  const { router } = renderRoute(`/entrar#${new URLSearchParams({ state: attempt.state, ...answer(attempt) })}`);
  return { attempt, router };
}

describe('leaving for the page of Google or Microsoft', () => {
  it('asks Google for the ID token, and for nothing else', () => {
    const url = new URL(googleAddress());
    const { provider, state, nonce } = takeAttempt()!;
    expect(provider).toBe('google');
    expect(url.origin + url.pathname).toBe('https://accounts.google.com/o/oauth2/v2/auth');
    expect(Object.fromEntries(url.searchParams)).toMatchObject({
      response_type: 'id_token', redirect_uri: `${location.origin}/entrar`, scope: 'openid email profile', state, nonce,
    });
  });

  it('gives Microsoft only the hash of the secret that stays in the tab', async () => {
    const url = new URL(await microsoftAddress());
    const { provider, state, nonce, verifier } = takeAttempt()!;
    expect(provider).toBe('microsoft');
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

  it('keeps what was chosen for the way back, and can be tried again after the Back button', async () => {
    const assign = vi.fn();
    vi.stubGlobal('location', { origin: location.origin, assign });
    renderRoute('/registar');
    await userEvent.click(screen.getByText('Cuido de alguém'));
    await userEvent.type(screen.getByLabelText('Código de convite'), 'K7MQ 2XRP');
    const button = screen.getByRole('button', { name: 'Continuar com Google' });
    await userEvent.click(button);
    expect(assign).toHaveBeenCalledExactlyOnceWith(expect.stringMatching(/^https:\/\/accounts\.google\.com\//));
    expect(readChoice()).toEqual({ role: 'cuidador', code: 'K7MQ 2XRP' });
    expect(takeAttempt()?.provider).toBe('google');
    expect(button).toBeDisabled();

    fireEvent(window, new PageTransitionEvent('pageshow', { persisted: true }));
    expect(button).toBeEnabled();
  });
});

describe('coming back', () => {
  it('from Google: exchanges the token for a session and opens the portal, without leaving the token in the address', async () => {
    answers(200, session());
    const { attempt, router } = comeBack('google', ({ nonce }) => ({ id_token: jwt({ nonce }) }));
    await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));
    const [path, init] = fetchMock.mock.calls[0]!;
    expect([path, init?.method, init?.body]).toEqual(['/v1/auth/google', 'POST', JSON.stringify({ id_token: jwt({ nonce: attempt.nonce }) })]);
    expect(readToken()).toBe('voltik-token');
    expect(router.state.location.hash).toBe('');
  });

  it('from Microsoft: exchanges the code for the token, and the token for a session', async () => {
    let idToken = '';
    fetchMock.mockImplementation((path) => Promise.resolve(new Response(JSON.stringify(String(path).startsWith('https:') ? { id_token: idToken } : session()))));
    const { attempt, router } = comeBack('microsoft', ({ nonce }) => {
      idToken = jwt({ nonce });
      return { code: 'abc' };
    });
    await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));
    const [exchange, signIn] = fetchMock.mock.calls;
    expect(exchange![0]).toBe('https://login.microsoftonline.com/common/oauth2/v2.0/token');
    expect(Object.fromEntries(exchange![1]!.body as URLSearchParams)).toMatchObject({ grant_type: 'authorization_code', code: 'abc', code_verifier: attempt.verifier });
    expect([signIn![0], signIn![1]?.body]).toEqual(['/v1/auth/microsoft', JSON.stringify({ id_token: idToken })]);
    expect(router.state.location.hash).toBe('');
  });

  it.each([
    [409, 'email_in_use', 'Este email já tem conta na Voltik.'],
    [403, 'account_pending_deletion', 'Esta conta está desativada.'],
    [503, 'provider_unavailable', 'Entrar com Google encontra-se atualmente indisponível.'],
    [401, 'invalid_provider_token', 'Não foi possível entrar.'],
  ])('says what went wrong: %i %s', async (status, code, text) => {
    answers(status, { code, message: '', details: [] });
    comeBack('google', ({ nonce }) => ({ id_token: jwt({ nonce }) }));
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(readToken()).toBeNull();
  });

  it('refuses the answer to a sign-in that did not start in this tab', async () => {
    renderRoute(`/entrar#state=forged&id_token=${jwt({})}`);
    expect(await screen.findByText('Não foi possível entrar.')).toBeInTheDocument();
    await expect(tokenFrom('#state=forged&id_token=a.b.c', startAttempt('google'))).rejects.toThrow(/started in this tab/);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('refuses a token that was made for another sign-in', async () => {
    const attempt = startAttempt('google');
    await expect(tokenFrom(`#state=${attempt.state}&id_token=${jwt({ nonce: 'another' })}`, attempt)).rejects.toThrow(/not for this sign-in/);
  });

  it('says nothing when the person gives up on the page of the provider', async () => {
    const { router } = comeBack('microsoft', () => ({ error: 'access_denied' }));
    await waitFor(() => expect(router.state.location.hash).toBe(''));
    expect(await screen.findByRole('button', { name: 'Continuar com Microsoft' })).toBeEnabled();
    expect(screen.queryByText('Não foi possível entrar.')).toBeNull();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('is not confused with a link to a section of a page', () => {
    expect(isAnswer('#code=a&state=b')).toBe(true);
    expect(isAnswer('#state=b&id_token=a')).toBe(true);
    expect(isAnswer('#error=access_denied&state=b')).toBe(true);
    expect(isAnswer('#como-funciona')).toBe(false);
  });
});

it('whoever is signed in goes straight to the portal, or to where they were going', async () => {
  saveSession(session());
  answers(200, me);
  const { router } = renderRoute('/entrar');
  await waitFor(() => expect(router.state.location.pathname).toMatch(/^\/portal/));
});
