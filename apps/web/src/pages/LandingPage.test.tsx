import { existsSync } from 'node:fs';
import { resolve } from 'node:path';

import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { axeViolations } from '../test/axe';
import { renderRoute } from '../test/renderRoute';

describe('LandingPage', () => {
  it('leads with the promise as the only h1', () => {
    renderRoute('/');
    const h1s = screen.getAllByRole('heading', { level: 1 });
    expect(h1s).toHaveLength(1);
    expect(h1s[0]).toHaveTextContent('Avisamos antes de a glicemia baixar.');
  });

  it('offers "Começar agora" in the header, hero, steps, closing and footer, all to /registar', () => {
    renderRoute('/');
    const ctas = screen.getAllByRole('link', { name: 'Começar agora' });
    expect(ctas.length).toBeGreaterThanOrEqual(5);
    for (const cta of ctas) expect(cta).toHaveAttribute('href', '/registar');
    expect(within(screen.getByRole('banner')).getAllByRole('link', { name: 'Começar agora' }).length).toBeGreaterThan(0);
    expect(within(screen.getByRole('contentinfo')).getByRole('link', { name: 'Começar agora' })).toBeInTheDocument();
    // Sign-in methods are chosen on /entrar, not on the landing page.
    expect(screen.queryByRole('link', { name: /Entrar com Google/ })).toBeNull();
  });

  it('links each header item to a section that exists', () => {
    renderRoute('/');
    const nav = screen.getByRole('navigation', { name: 'Principal' });
    for (const [label, id] of [
      ['Como funciona', 'como-funciona'],
      ['Iris', 'iris'],
      ['Perguntas frequentes', 'perguntas'],
    ]) {
      expect(within(nav).getByRole('link', { name: label })).toHaveAttribute('href', `/#${id}`);
      expect(document.getElementById(id!)).not.toBeNull();
    }
    expect(screen.getByText('Plano individual')).toBeInTheDocument();
    expect(screen.getByText('Plano empresarial')).toBeInTheDocument();
  });

  it('answers the FAQ in native, keyboard-friendly disclosures', () => {
    renderRoute('/');
    const faq = document.getElementById('perguntas')!;
    expect(within(faq).getAllByText(/\?$/).length).toBeGreaterThanOrEqual(5);
    expect(faq.querySelectorAll('details > summary').length).toBeGreaterThanOrEqual(5);
  });

  it('shows the founders with their roles in English', () => {
    renderRoute('/');
    expect(screen.getByText('Afonso Carvalho')).toBeInTheDocument();
    expect(screen.getByText('Rui Passos')).toBeInTheDocument();
    const roles = screen.getAllByText('Co-Founder & Software Engineer');
    expect(roles).toHaveLength(2);
    for (const r of roles) expect(r).toHaveAttribute('lang', 'en');
  });

  it('shows a photo of each founder, served from public/team', () => {
    renderRoute('/');
    for (const [name, file] of [
      ['Afonso Carvalho', 'afonso-carvalho.jpg'],
      ['Rui Passos', 'rui-passos.jpg'],
    ] as const) {
      const img = screen.getByRole('img', { name: `Fotografia de ${name}` });
      expect(img).toHaveAttribute('src', `/team/${file}`);
      expect(img).toHaveAttribute('loading', 'lazy');
      // Width and height reserve the 4:5 space, so the page does not jump when it loads.
      expect(img).toHaveAttribute('width', '800');
      expect(img).toHaveAttribute('height', '1000');
      // Vitest runs from apps/web (npm test), as in Jenkins.
      expect(existsSync(resolve('public/team', file))).toBe(true);
    }
  });

  it('links the legal pages from the footer', () => {
    renderRoute('/');
    const footer = screen.getByRole('contentinfo');
    for (const [name, href] of [
      ['Termos e condições', '/termos'],
      ['Política de privacidade', '/privacidade'],
      ['Segurança', '/seguranca'],
      ['Cookies', '/cookies'],
    ]) {
      expect(within(footer).getByRole('link', { name })).toHaveAttribute('href', href);
    }
  });

  it('does not mention the CTeSP anywhere', () => {
    renderRoute('/');
    expect(document.body.textContent).not.toMatch(/ctesp|ipmaia/i);
  });

  it('shows the medical-device disclaimer in the footer', () => {
    renderRoute('/');
    const footer = screen.getByRole('contentinfo');
    expect(within(footer).getByText('A Voltik não é um dispositivo médico.')).toBeInTheDocument();
  });

  it('describes the illustrative chart for screen readers and offers a table', () => {
    renderRoute('/');
    const chart = screen.getByRole('img', { name: /Glicemia medida e prevista/ });
    expect(chart).toHaveAccessibleName(expect.stringContaining('abaixo de 70 mg/dL'));
    expect(screen.getByText('Exemplo ilustrativo. Intervalo-alvo 70–180 mg/dL.')).toBeInTheDocument();
    expect(screen.getByRole('table', { hidden: true })).toBeInTheDocument();
  });

  it('has a skip link to the main content', () => {
    renderRoute('/');
    expect(screen.getByRole('link', { name: 'Saltar para o conteúdo principal' })).toHaveAttribute(
      'href',
      '#conteudo',
    );
    expect(screen.getByRole('main')).toHaveAttribute('id', 'conteudo');
  });

  it('switches theme, remembers the choice and keeps both toggles in sync', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    await user.click(screen.getAllByRole('button', { name: 'Mudar para o tema escuro' })[0]!);
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(window.localStorage.getItem('voltik-theme')).toBe('dark');
    expect(screen.getAllByRole('button', { name: 'Mudar para o tema claro', hidden: true })).toHaveLength(2);
    await user.click(screen.getAllByRole('button', { name: 'Mudar para o tema claro' })[0]!);
    expect(document.documentElement.dataset.theme).toBe('light');
  });

  it('opens and closes the mobile menu', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    const burger = screen.getByRole('button', { name: 'Abrir menu' });
    expect(burger).toHaveAttribute('aria-expanded', 'false');
    await user.click(burger);
    expect(screen.getByRole('button', { name: 'Fechar menu' })).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByRole('navigation', { name: 'Menu' })).toBeVisible();
    await user.keyboard('{Escape}');
    expect(screen.getByRole('button', { name: 'Abrir menu' })).toHaveAttribute('aria-expanded', 'false');
  });

  it('explains why warning early matters', () => {
    renderRoute('/');
    const why = document.getElementById('porque')!;
    expect(within(why).getByRole('heading', { level: 2 })).toHaveTextContent('Avisar antes muda tudo');
    expect(within(why).getByText(/abaixo de 70 mg\/dL/, { selector: 'p' })).toBeInTheDocument();
  });

  it('has no axe violations', async () => {
    const { container } = renderRoute('/');
    expect(await axeViolations(container)).toEqual([]);
  });
});
