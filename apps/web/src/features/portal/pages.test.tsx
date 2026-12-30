// Goes through every page of the portal, in both languages. The list comes from the
// routes, so a new page is in it from the first day.
import { act, cleanup, screen } from '@testing-library/react';
import type { RouteObject } from 'react-router';
import { beforeEach, describe, expect, test, vi } from 'vitest';

import { readDb } from '../../demo/db';
import { reportsOf } from '../../demo/handlers/reports';
import { manuel, type AccountKey } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';
import { applyLocale, type Locale } from '../i18n/locale';
import { portalRoute } from './routes';

startDemoApi();
beforeEach(() => vi.setSystemTime('2026-12-29T15:00:00Z'));

/** '/portal/paciente/historico/:reportId', for each route that is a page. */
function pagesOf(route: RouteObject, above = ''): string[] {
  const path = route.path ? `${above}/${route.path}` : above;
  if (route.children) return route.children.flatMap((child) => pagesOf(child, path));
  return route.index && path === '/portal' ? [] : [path]; // '/portal' only sends each one to their part
}
const dialogs = ['insulina', 'atividade', 'picada'].map((what) => `/portal/paciente/diario?registar=${what}`);
const PAGES = [...pagesOf(portalRoute), ...dialogs];

const WHO: Record<string, AccountKey> = { paciente: 'manuel', cuidador: 'ines', clinico: 'ana' };
const whoSees = (page: string): AccountKey => WHO[page.split('/')[2]!] ?? 'nova';

/** The address with the ids of the demo in it. */
const addressOf = (page: string) => page.replace(':patientId', manuel.id).replace(':reportId', reportsOf(readDb(), manuel, Date.now())[0]!.id);

async function open(page: string, locale: Locale) {
  act(() => applyLocale(locale));
  return openAs(whoSees(page), addressOf(page));
}

/** What is on the page in the language of the page: without what is marked as Portuguese, what people wrote and their names. */
function ownText() {
  const copy = document.body.cloneNode(true) as HTMLElement;
  copy.querySelectorAll('[lang="pt-PT"], textarea, .tele__notes p').forEach((el) => el.remove());
  return copy.textContent.replaceAll('Inês', '');
}

/** How many of each element: a text that is missing in one language shows up here. */
const shape = () => ['h1', 'h2', 'h3', 'a', 'button', 'li', 'p', 'input, select, textarea', 'table'].map((name) => `${name}: ${document.body.querySelectorAll(name).length}`);

test('there are pages for the four kinds of people', () => {
  expect(PAGES.length).toBeGreaterThan(30);
  expect(new Set(PAGES.map(whoSees))).toEqual(new Set(['nova', 'manuel', 'ines', 'ana']));
});

describe.each(PAGES)('%s', (page) => {
  test('has a title, and nothing that a screen reader or a keyboard cannot use', async () => {
    const { container, router } = await open(page, 'pt');
    expect(router.state.location.pathname).toBe(addressOf(page).split('?')[0]);
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);
    expect(document.title).toMatch(/.+ \| Voltik$/);
    expect(await axeViolations(container)).toEqual([]);
  });

  test('says the same in English', async () => {
    await open(page, 'pt');
    const portuguese = shape();
    const title = document.title;
    const aName = [manuel.name, 'Iris'].includes(screen.getByRole('heading', { level: 1 }).textContent); // the same in every language
    cleanup();
    await open(page, 'en');
    expect(shape()).toEqual(portuguese);
    expect(ownText()).not.toMatch(/[ãõçáàâéêíóôú]/i);
    expect(ownText()).not.toMatch(/\b(para|uma|dias|desde|você|está|glicemia)\b/i);
    if (!aName) expect(document.title).not.toBe(title);
  });
});
