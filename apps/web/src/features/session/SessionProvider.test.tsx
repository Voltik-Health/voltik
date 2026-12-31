import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import type { Me, Session } from '../../api/types';
import { useSession } from './sessionContext';
import { SessionProvider } from './SessionProvider';
import { readToken, saveSession, SESSION_KEY } from './storage';

const me: Me = {
  id: 'u1', email: 'ana@example.com', full_name: 'Ana', phone: null, profile_photo_url: null, account_status: 'active', profile_types: ['patient'], created_at: '2026-10-01T09:00:00Z',
};
const session = (hours: number): Session => ({ access_token: 'abc', token_type: 'Bearer', expires_at: new Date(Date.now() + hours * 3_600_000).toISOString(), user: me });

function Probe() {
  const { state, signIn, signOut, request, retry } = useSession();
  return (
    <>
      <output>{state.status === 'signedIn' ? `signedIn ${state.me.full_name}` : state.status}</output>
      <button onClick={() => signIn(session(1))}>in</button>
      <button onClick={signOut}>out</button>
      <button onClick={() => void request('/v1/me/meals')}>ask</button>
      <button onClick={retry}>retry</button>
    </>
  );
}

const show = () => render(<SessionProvider><Probe /></SessionProvider>);
const fetchMock = vi.fn<typeof fetch>();
const answers = (status: number, body: unknown = {}) => fetchMock.mockResolvedValue(new Response(JSON.stringify(body), { status }));

beforeEach(() => {
  localStorage.clear();
  vi.stubGlobal('fetch', fetchMock.mockReset());
});
afterEach(() => vi.unstubAllGlobals());

test('without a saved token there is nothing to ask', () => {
  show();
  expect(screen.getByRole('status')).toHaveTextContent('signedOut');
  expect(fetchMock).not.toHaveBeenCalled();
});

test('a saved token is checked with GET /v1/me before anything else', async () => {
  saveSession(session(1));
  answers(200, me);
  show();
  expect(screen.getByRole('status')).toHaveTextContent('checking');
  expect(await screen.findByText('signedIn Ana')).toBeInTheDocument();
  const [path, init] = fetchMock.mock.calls[0]!;
  expect(path).toBe('/v1/me');
  expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer abc');
});

test('a token the API refuses is forgotten; without an answer it is kept', async () => {
  saveSession(session(1));
  answers(401, { code: 'unauthenticated' });
  const { unmount } = show();
  expect(await screen.findByText('expired')).toBeInTheDocument();
  expect(readToken()).toBeNull();
  unmount();

  saveSession(session(1));
  fetchMock.mockRejectedValue(new TypeError('offline'));
  show();
  expect(await screen.findByText('unreachable')).toBeInTheDocument();
  expect(readToken()).toBe('abc');
  answers(200, me);
  await userEvent.click(screen.getByRole('button', { name: 'retry' }));
  expect(await screen.findByText('signedIn Ana')).toBeInTheDocument();
});

test('a token past its date is not used', () => {
  saveSession(session(-1));
  show();
  expect(screen.getByRole('status')).toHaveTextContent('signedOut');
});

test('signs in and out, and any 401 ends the session', async () => {
  show();
  await userEvent.click(screen.getByRole('button', { name: 'in' }));
  expect(screen.getByRole('status')).toHaveTextContent('signedIn Ana');
  answers(401);
  await userEvent.click(screen.getByRole('button', { name: 'ask' }));
  expect(await screen.findByText('expired')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'in' }));
  await userEvent.click(screen.getByRole('button', { name: 'out' }));
  expect(screen.getByRole('status')).toHaveTextContent('signedOut');
  expect(localStorage.getItem(SESSION_KEY)).toBeNull();
});

test('signing out in another tab signs out here too', async () => {
  show();
  await userEvent.click(screen.getByRole('button', { name: 'in' }));
  localStorage.removeItem(SESSION_KEY);
  act(() => void window.dispatchEvent(new StorageEvent('storage', { key: SESSION_KEY })));
  expect(screen.getByRole('status')).toHaveTextContent('signedOut');
});
