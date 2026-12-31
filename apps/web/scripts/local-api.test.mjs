import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { expect, test } from 'vitest';

import { newEnv } from './local-api.mjs';

const example = readFileSync(resolve(import.meta.dirname, '../../../.env.example'), 'utf8');

/** The lines NAME=value of an .env file. */
const read = (text) => Object.fromEntries([...text.matchAll(/^(\w+)=(.*)$/gm)].map(([, name, value]) => [name, value]));

test('the .env that `npm run api` writes has everything that the API needs', () => {
  const env = read(newEnv(example));
  const secrets = [env.POSTGRES_PASSWORD, env.VOLTIK_MIGRATIONS_PASSWORD, env.VOLTIK_API_PASSWORD, env.VOLTIK_READONLY_PASSWORD, env.JWT_SECRET];
  for (const secret of secrets) expect(secret).toMatch(/^[0-9a-f]{48}$/);
  expect(new Set(secrets).size).toBe(secrets.length);

  expect(env.DATABASE_URL).toBe(`postgres://voltik_api:${env.VOLTIK_API_PASSWORD}@localhost:${env.VOLTIK_DB_PORT}/voltik?sslmode=disable`);
  expect(env.VOLTIK_TEST_DATABASE_URL).toContain(`voltik_migrations:${env.VOLTIK_MIGRATIONS_PASSWORD}@localhost:${env.VOLTIK_DB_PORT}/voltik_test`);
  expect(env.VOLTIK_TEST_API_DATABASE_URL).toContain(`voltik_api:${env.VOLTIK_API_PASSWORD}@localhost:${env.VOLTIK_DB_PORT}/voltik_test`);
  expect(env.GOOGLE_CLIENT_IDS).not.toBe('');
  expect(env.MICROSOFT_CLIENT_ID).not.toBe('');
});

test('it keeps every other line of the example', () => {
  const lines = newEnv(example, () => 'x').split('\n');
  expect(lines).toHaveLength(example.split('\n').length);
  expect(lines.filter((line) => line.startsWith('#'))).toEqual(example.split('\n').filter((line) => line.startsWith('#')));
  expect(read(lines.join('\n')).SMS_PROVIDER).toBe('log');
});
