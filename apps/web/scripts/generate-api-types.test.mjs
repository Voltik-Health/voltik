import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { expect, it } from 'vitest';

import { buildTypes } from './generate-api-types.mjs';

it('schema.d.ts matches the contract (run `npm run api-types` if this fails)', async () => {
  const committed = readFileSync(resolve(import.meta.dirname, '../src/api/schema.d.ts'), 'utf8');
  // Not toBe: a diff of ten thousand lines would hide the message above.
  expect(committed === (await buildTypes())).toBe(true);
}, 30_000);
