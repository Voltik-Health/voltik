import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

import { buildCss } from './generate-tokens.mjs';

const tokens = JSON.parse(readFileSync(resolve(import.meta.dirname, '../../../docs/design/tokens.json'), 'utf8'));

describe('generate-tokens', () => {
  const css = buildCss(tokens);

  it('emits light colours on :root and dark colours for both the system and the toggle', () => {
    expect(css).toContain(`--v-background: ${tokens.color.light.background};`);
    expect(css).toContain('@media (prefers-color-scheme: dark)');
    expect(css).toContain(':root[data-theme="dark"]');
    expect(css.split(`--v-background: ${tokens.color.dark.background};`)).toHaveLength(3);
  });

  it('flattens nested groups and keeps type sizes in rem', () => {
    expect(css).toContain(`--v-chart-prediction-line: ${tokens.color.light.chart.predictionLine};`);
    expect(css).toContain(`--v-type-body-md-size: ${tokens.typography.scale.bodyMd.sizePx / 16}rem;`);
  });

  it.each(['src/styles', 'public/apresentacao'])('matches the committed %s/tokens.css (run `npm run tokens` if this fails)', (folder) => {
    const committed = readFileSync(resolve(import.meta.dirname, '..', folder, 'tokens.css'), 'utf8');
    expect(committed).toBe(css);
  });
});
