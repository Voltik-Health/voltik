// For the tests of the pages of the portal: the real pages, with the demo API
// behind them (src/demo), signed in as one of its people.
import { screen, waitFor } from '@testing-library/react';
import { setupServer } from 'msw/node';
import { afterAll, beforeAll, beforeEach, expect } from 'vitest';

import { resetDb } from '../demo/db';
import { handlers } from '../demo/handlers';
import type { AccountKey } from '../demo/people';
import { demoSession } from '../demo/signIn';
import { queryClient } from '../features/portal/queryClient';
import { saveSession } from '../features/session/storage';
import { renderRoute } from './renderRoute';

/** Call it once at the top of the file. */
export function startDemoApi() {
  const server = setupServer(...handlers);
  beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
  afterAll(() => server.close());
  beforeEach(() => {
    // The answers that one test changed (`server.use`) are not for the next one.
    server.resetHandlers();
    resetDb();
    queryClient.clear();
  });
  return server;
}

/** Opens a page of the portal as someone of the demo, and waits for the data of the page. */
export async function openAs(who: AccountKey, path: string) {
  saveSession(await demoSession(who));
  const view = renderRoute(path);
  await screen.findByRole('heading', { level: 1 });
  await settled();
  return view;
}

/** Waits until every answer of the API arrived and is on the page. */
export const settled = () =>
  waitFor(
    () => {
      expect(queryClient.isFetching()).toBe(0);
      expect(screen.queryAllByText(/^(A carregar|Loading|A abrir a Iris|Opening Iris)…$/)).toEqual([]);
    },
    { timeout: 5000 },
  );
