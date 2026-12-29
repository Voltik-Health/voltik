// Starts the real API on this computer, in Docker: the database, the migrations, the Go
// API with the sensor simulator, and the forecast service (docker-compose.yml, profile
// `app`). Run with `npm run api`, and then `npm run dev` opens the web on top of it.
import { spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { setTimeout as wait } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';

const root = resolve(import.meta.dirname, '../../..');
const DB_PORT = 15432; // 5432 is the usual one, and another PostgreSQL may already use it

/** The text of a new .env: the example with a random password for each role. */
export function newEnv(example, secret = () => randomBytes(24).toString('hex')) {
  const values = { VOLTIK_DB_PORT: DB_PORT };
  for (const name of ['POSTGRES_PASSWORD', 'VOLTIK_MIGRATIONS_PASSWORD', 'VOLTIK_API_PASSWORD', 'VOLTIK_READONLY_PASSWORD', 'JWT_SECRET']) {
    values[name] = secret();
  }
  return example
    .replace(/^(\w+)=.*$/gm, (line, name) => (name in values ? `${name}=${values[name]}` : line))
    .replace(/(voltik_\w+):CHANGE_ME@localhost:5432/g, (_, role) => `${role}:${values[`${role.toUpperCase()}_PASSWORD`]}@localhost:${DB_PORT}`);
}

const docker = (args, stdio = 'inherit') => spawnSync('docker', args, { cwd: root, stdio }).status === 0;
const compose = (...args) => docker(['compose', '--profile', 'app', ...args]);

function stop(message) {
  console.error(`\n${message}`);
  process.exit(1);
}

async function answers(address) {
  for (let second = 0; second < 60; second++) {
    if (await fetch(address).then((response) => response.ok, () => false)) return true;
    await wait(1000);
  }
  return false;
}

async function start() {
  if (!docker(['version'], 'ignore')) {
    stop('Docker is not running. Open Docker Desktop, wait until it says that it is running, and try again.\nWithout Docker: npm run demo');
  }
  const file = resolve(root, '.env');
  if (!existsSync(file)) {
    writeFileSync(file, newEnv(readFileSync(resolve(root, '.env.example'), 'utf8')), { mode: 0o600 });
    console.log('Wrote .env, with new passwords for this computer. It never goes into Git.');
  }
  const port = readFileSync(file, 'utf8').match(/^PORT=(\d+)/m)?.[1] ?? '8080';
  const health = `http://127.0.0.1:${port}/v1/health`;

  console.log('Starting the API. The first time takes some minutes, to download and to build.\n');
  if (!compose('up', '--build', '--detach') || !(await answers(health))) {
    compose('logs', '--tail', '20', 'migrations', 'api');
    stop('The API did not start. The lines above say why, and apps/web/README.md has the common problems.');
  }
  const dev = port === '8080' ? 'npm run dev' : `VOLTIK_API_PROXY=http://127.0.0.1:${port} npm run dev`;
  console.log(`\nThe API is ready: ${health}\nNow open the web:  ${dev}\nTo stop the API:   npm run api:stop`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await start();
