import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

// The Content-Security-Policy of the web container (security-headers.conf)
// allows the inline script of index.html, and the one of the presentation page,
// by their hashes. If a script changes and its hash does not, browsers refuse to
// run it and the saved theme stops applying before the first paint.

const web = resolve(import.meta.dirname, '..');
const pages = ['index.html', 'public/apresentacao/index.html'];
const headers = readFileSync(resolve(web, 'security-headers.conf'), 'utf8');
const nginx = readFileSync(resolve(web, 'nginx.conf'), 'utf8');

const inlineScripts = (page) => [...readFileSync(resolve(web, page), 'utf8').matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1]);
const csp = headers.match(/Content-Security-Policy "([^"]+)"/)?.[1] ?? '';

describe('Content-Security-Policy', () => {
  it.each(pages)('allows the inline script of %s by its sha256 hash', (page) => {
    const scripts = inlineScripts(page);
    expect(scripts).toHaveLength(1);
    const hash = createHash('sha256').update(scripts[0], 'utf8').digest('base64');
    expect(csp).toContain(`'sha256-${hash}'`);
  });

  it('allows no inline script that is gone', () => {
    expect(csp.match(/'sha256-/g)).toHaveLength(pages.length);
  });

  it('only allows the site itself, and no framing or posting elsewhere', () => {
    expect(csp).toMatch(/default-src 'self'/);
    expect(csp).toMatch(/frame-ancestors 'self'/);
    expect(csp).toMatch(/form-action 'self'/);
    expect(csp).not.toMatch(/unsafe-inline|unsafe-eval/);
  });

  it('lets in only the two sign-in providers, and only where each one is needed', () => {
    const outside = Object.fromEntries(
      csp
        .split(';')
        .map((directive) => directive.trim().split(' '))
        .map(([name, ...sources]) => [name, sources.filter((source) => source.startsWith('https:'))])
        .filter(([, sources]) => sources.length > 0),
    );
    expect(outside).toEqual({
      'script-src': ['https://accounts.google.com/gsi/client'],
      'style-src': ['https://accounts.google.com/gsi/style'],
      'connect-src': ['https://accounts.google.com/gsi/', 'https://login.microsoftonline.com'],
      'frame-src': ['https://accounts.google.com/gsi/'],
    });
  });

  it('sends the security headers from every location that sets its own headers', () => {
    // nginx drops the server-level add_header lines in a location with its own add_header.
    const locations = nginx.split(/\n\s*location /).slice(1);
    for (const block of locations) {
      if (block.includes('add_header')) expect(block).toContain('include /etc/nginx/voltik/security-headers.conf;');
    }
  });
});
