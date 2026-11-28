import { act, cleanup, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { axeViolations } from '../../test/axe';
import { renderRoute } from '../../test/renderRoute';
import { applyLocale, type Locale } from './locale';

const ROUTES = [
  '/',
  '/familias',
  '/medicos',
  '/empresas',
  '/registar',
  '/registar?perfil=profissional',
  '/entrar',
  '/termos',
  '/privacidade',
  '/seguranca',
  '/cookies',
  '/nao-existe',
];

function renderIn(locale: Locale, path: string) {
  act(() => applyLocale(locale));
  return renderRoute(path);
}

/** Visible text, minus anything deliberately marked as Portuguese (lang="pt-PT"). */
function textOutsidePortuguese(root: HTMLElement) {
  const clone = root.cloneNode(true) as HTMLElement;
  clone.querySelectorAll('[lang="pt-PT"]').forEach((el) => el.remove());
  return clone.textContent ?? '';
}

/** The page's skeleton: how many of each element. Both languages must match. */
function shape() {
  const count = (selector: string) => document.body.querySelectorAll(selector).length;
  return {
    headings: ['h1', 'h2', 'h3'].map(count),
    links: count('a[href]'),
    buttons: count('button'),
    listItems: count('li'),
    paragraphs: count('p'),
    inputs: count('input'),
    images: count('img'),
  };
}

describe('language menu in the header', () => {
  it('switches the whole page to English and back, and remembers the choice', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    const header = screen.getByRole('banner');
    const button = within(header).getByRole('button', { name: 'Idioma: PT' });
    expect(button).toHaveAttribute('aria-expanded', 'false');

    await user.click(button);
    expect(button).toHaveAttribute('aria-expanded', 'true');
    const list = within(header).getByRole('list', { name: 'Idioma' });
    expect(within(list).getByRole('button', { name: 'Português' })).toHaveAttribute('aria-current', 'true');
    await user.click(within(list).getByRole('button', { name: 'English' }));

    expect(document.documentElement.lang).toBe('en');
    expect(window.localStorage.getItem('voltik-locale')).toBe('en');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('We warn you before your glucose drops.');
    expect(within(header).getByRole('button', { name: 'Language: EN' })).toHaveAttribute('aria-expanded', 'false');
    expect(within(header).getByRole('button', { name: 'Language: EN' })).toHaveFocus();
    expect(within(screen.getByRole('navigation', { name: 'Main' })).getByRole('link', { name: 'How it works' })).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Get started' }).length).toBeGreaterThanOrEqual(5);

    await user.click(within(header).getByRole('button', { name: 'Language: EN' }));
    await user.click(within(header).getByRole('button', { name: 'Português' }));
    expect(document.documentElement.lang).toBe('pt-PT');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Avisamos antes de a glicemia baixar.');
  });

  it('closes with Escape and with a click outside', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    const button = screen.getByRole('button', { name: 'Idioma: PT' });
    await user.click(button);
    await user.keyboard('{Escape}');
    expect(button).toHaveAttribute('aria-expanded', 'false');
    await user.click(button);
    await user.click(screen.getByRole('heading', { level: 1 }));
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });

  it('names each language in itself, so it is read in the right accent', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    await user.click(screen.getByRole('button', { name: 'Idioma: PT' }));
    expect(screen.getAllByRole('button', { name: 'Português' })[0]).toHaveAttribute('lang', 'pt-PT');
    expect(screen.getAllByRole('button', { name: 'English' })[0]).toHaveAttribute('lang', 'en');
  });

  it('offers both languages in the mobile menu, with the current one pressed', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    await user.click(screen.getByRole('button', { name: 'Abrir menu' }));
    const group = screen.getByRole('group', { name: 'Idioma' });
    expect(within(group).getByRole('button', { name: 'Português' })).toHaveAttribute('aria-pressed', 'true');
    await user.click(within(group).getByRole('button', { name: 'English' }));
    const english = screen.getByRole('group', { name: 'Language' });
    expect(within(english).getByRole('button', { name: 'English' })).toHaveAttribute('aria-pressed', 'true');
    // The menu stays open, now in English.
    expect(screen.getByRole('button', { name: 'Close menu' })).toHaveAttribute('aria-expanded', 'true');
  });

  it('keeps what the person already picked on the sign-up form', async () => {
    const user = userEvent.setup();
    renderRoute('/registar');
    await user.click(screen.getByText('Cuido de alguém'));
    act(() => applyLocale('en'));
    expect(screen.getByLabelText(/I care for someone/)).toBeChecked();
    expect(screen.getByLabelText('Invitation code')).toBeInTheDocument();
  });
});

describe.each(ROUTES)('%s in English', (path) => {
  it('has no Portuguese left outside text marked lang="pt-PT"', () => {
    renderIn('en', path);
    const text = textOutsidePortuguese(document.body);
    expect(text).not.toMatch(/[ãõçáàâéêíóôú]/i);
    expect(text).not.toMatch(/\b(glicemia|para|uma|não|você|está)\b/i);
  });

  it('has the same structure as the Portuguese page', () => {
    renderIn('pt', path);
    const portuguese = shape();
    cleanup();
    renderIn('en', path);
    expect(shape()).toEqual(portuguese);
  });

  it('has no axe violations', async () => {
    const { container } = renderIn('en', path);
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('English page titles', () => {
  it.each([
    ['/', 'Voltik: we warn you before your glucose drops'],
    ['/medicos', 'For doctors | Voltik'],
    ['/registar', 'Create account | Voltik'],
    ['/privacidade', 'Privacy policy | Voltik'],
    ['/nao-existe', 'Page not found | Voltik'],
  ])('%s is titled "%s"', (path, title) => {
    renderIn('en', path);
    expect(document.title).toBe(title);
  });
});
