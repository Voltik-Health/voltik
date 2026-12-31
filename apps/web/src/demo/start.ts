import { setupWorker } from 'msw/browser';

import { handlers } from './handlers';

/** From here on, `fetch('/v1/...')` is answered inside the browser. */
export async function startDemo(): Promise<void> {
  await setupWorker(...handlers).start({ onUnhandledFrame: 'bypass', quiet: true });
}
