import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

// The Content-Security-Policy of the web container (security-headers.conf)
// allows the one inline script of index.html by its hash. If the script
// changes and the hash does not, browsers refuse to run it and the saved
// theme and language stop applying before the first paint.

const web = resolve(import.meta.dirname, '..');
const html = readFileSync(resolve(web, 'index.html'), 'utf8');
const headers = readFileSync(resolve(web, 'security-headers.conf'), 'utf8');
const nginx = readFileSync(resolve(web, 'nginx.conf'), 'utf8');

const inlineScripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1]);
const csp = headers.match(/Content-Security-Policy "([^"]+)"/)?.[1] ?? '';

describe('Content-Security-Policy', () => {
  it('allows each inline script of index.html by its sha256 hash', () => {
    expect(inlineScripts.length).toBeGreaterThan(0);
    for (const script of inlineScripts) {
      const hash = createHash('sha256').update(script, 'utf8').digest('base64');
      expect(csp).toContain(`'sha256-${hash}'`);
    }
  });

  it('only allows the site itself, and no framing or posting elsewhere', () => {
    expect(csp).toMatch(/default-src 'self'/);
    expect(csp).toMatch(/frame-ancestors 'self'/);
    expect(csp).toMatch(/form-action 'self'/);
    expect(csp).not.toMatch(/unsafe-inline|unsafe-eval/);
  });

  it('sends the security headers from every location that sets its own headers', () => {
    // nginx drops the server-level add_header lines in a location with its own add_header.
    const locations = nginx.split(/\n\s*location /).slice(1);
    for (const block of locations) {
      if (block.includes('add_header')) expect(block).toContain('include /etc/nginx/voltik/security-headers.conf;');
    }
  });
});
