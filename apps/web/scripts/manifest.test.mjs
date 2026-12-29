import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

// What a phone or a computer reads to install the portal as an app.

const web = resolve(import.meta.dirname, '..');
const manifest = JSON.parse(readFileSync(resolve(web, 'public/manifest.webmanifest'), 'utf8'));
const index = readFileSync(resolve(web, 'index.html'), 'utf8');

/** The width and the height of a PNG are the first numbers of the file. */
function sizeOf(path) {
  const file = readFileSync(resolve(web, `public${path}`));
  expect(file.toString('latin1', 1, 4)).toBe('PNG');
  return `${file.readUInt32BE(16)}x${file.readUInt32BE(20)}`;
}

describe('the manifest', () => {
  it('has every icon with the size that it says', () => {
    for (const icon of manifest.icons) expect(sizeOf(icon.src), icon.src).toBe(icon.sizes);
  });

  it('has the two sizes that browsers ask for, and one that can be cut in any shape', () => {
    const plain = manifest.icons.filter((icon) => !icon.purpose).map((icon) => icon.sizes);
    expect(plain).toEqual(['192x192', '512x512']);
    expect(manifest.icons.some((icon) => icon.purpose === 'maskable')).toBe(true);
  });

  it('is in index.html, with the icon of the iPhone', () => {
    expect(index).toContain('<link rel="manifest" href="/manifest.webmanifest" />');
    expect(sizeOf(index.match(/rel="apple-touch-icon" href="([^"]+)"/)[1])).toBe('180x180');
  });
});
