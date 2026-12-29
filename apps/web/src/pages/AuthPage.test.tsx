import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { axeViolations } from '../test/axe';
import { renderRoute } from '../test/renderRoute';

describe('/registar (Começar agora)', () => {
  it('asks how the account will be used and explains each profile', async () => {
    const user = userEvent.setup();
    const { container } = renderRoute('/registar');
    expect(screen.getByRole('heading', { level: 1, name: 'Criar conta na Voltik' })).toBeInTheDocument();
    const group = screen.getByRole('group', { name: 'Como vai usar a Voltik?' });
    expect(within(group).getAllByRole('radio')).toHaveLength(3);
    expect(screen.getByLabelText(/Tenho diabetes/)).toBeChecked();

    await user.click(screen.getByText('Cuido de alguém'));
    expect(screen.getByLabelText(/Cuido de alguém/)).toBeChecked();
    expect(screen.getByText(/Recebe os alertas da pessoa que acompanha/)).toBeInTheDocument();
    expect(screen.getByLabelText('Código de convite')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Como funciona o círculo de cuidado' })).toBeInTheDocument();
    expect(await axeViolations(container)).toEqual([]);
  });

  it('only uses external accounts: no email or password fields', () => {
    renderRoute('/registar');
    for (const name of ['Google', 'Microsoft', 'Apple', 'Facebook']) {
      expect(screen.getByRole('button', { name: `Continuar com ${name}` })).toBeInTheDocument();
    }
    expect(document.querySelector('input[type="password"], input[type="email"]')).toBeNull();
  });

  it('says a provider is unavailable when chosen', async () => {
    const user = userEvent.setup();
    renderRoute('/registar');
    await user.click(screen.getByRole('button', { name: 'Continuar com Apple' }));
    expect(screen.getByRole('status')).toHaveTextContent('Criar conta com Apple encontra-se atualmente indisponível.');
  });

  it('turns the header button into "Entrar"', () => {
    renderRoute('/registar');
    const header = screen.getByRole('banner');
    expect(within(header).getAllByRole('link', { name: 'Entrar' })[0]).toHaveAttribute('href', '/entrar');
    expect(within(header).queryByRole('link', { name: 'Começar agora' })).toBeNull();
  });
});

describe('/entrar', () => {
  it('shows only the sign-in options and links to sign-up', async () => {
    const user = userEvent.setup();
    const { container } = renderRoute('/entrar');
    expect(screen.getByRole('heading', { level: 1, name: 'Entrar na Voltik' })).toBeInTheDocument();
    expect(screen.queryByRole('radio')).toBeNull();
    expect(screen.getAllByRole('link', { name: 'Criar conta' }).some((l) => l.getAttribute('href') === '/registar')).toBe(true);
    await user.click(screen.getByRole('button', { name: 'Continuar com Facebook' }));
    expect(screen.getByRole('status')).toHaveTextContent('Entrar com Facebook encontra-se atualmente indisponível.');
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('legal pages', () => {
  it.each([
    ['/termos', 'Termos e condições'],
    ['/privacidade', 'Política de privacidade'],
    ['/seguranca', 'Segurança'],
    ['/cookies', 'Cookies'],
  ])('%s renders as a provisional document', (path, title) => {
    renderRoute(path);
    expect(screen.getByRole('heading', { level: 1, name: title })).toBeInTheDocument();
    expect(screen.getByText(/Versão provisória/)).toBeInTheDocument();
  });

  it('says where the servers really are: Europe (Switzerland), not "in the EU"', () => {
    renderRoute('/privacidade');
    expect(screen.getByText(/servidores na Europa, atualmente na Suíça/)).toBeInTheDocument();
    expect(document.body.textContent).not.toMatch(/servidores na União Europeia/);
  });

  it('names the service providers and the retention periods (GDPR art. 13)', () => {
    renderRoute('/privacidade');
    const page = document.body.textContent!;
    for (const provider of ['Google Gemini', 'Firebase Cloud Messaging', 'Twilio', 'Jitsi Meet', 'Open Food Facts']) {
      expect(page).toContain(provider);
    }
    expect(screen.getByRole('heading', { level: 2, name: '4. Durante quanto tempo guardamos os dados' })).toBeInTheDocument();
    expect(page).toMatch(/apagada definitivamente 30 dias\s+depois/);
    expect(page).not.toMatch(/agregados e anónimos/);
  });

  it('says everything the site keeps in the browser', () => {
    renderRoute('/cookies');
    const names = [...document.querySelectorAll('code')].map((code) => code.textContent);
    expect(names).toEqual(['voltik-theme', 'voltik-locale', 'voltik-session', 'voltik-area', 'voltik-choice', 'voltik-microsoft']);
  });

  it('links every legal document from each one, marking the current page', () => {
    renderRoute('/seguranca');
    const nav = screen.getByRole('navigation', { name: 'Informação legal' });
    expect(within(nav).getAllByRole('link')).toHaveLength(4);
    expect(within(nav).getByRole('link', { name: 'Segurança' })).toHaveAttribute('aria-current', 'page');
    expect(within(nav).getByRole('link', { name: 'Cookies' })).not.toHaveAttribute('aria-current');
  });
});

describe('unknown routes', () => {
  it('render the 404 page inside the site layout', () => {
    renderRoute('/nao-existe');
    expect(screen.getByRole('heading', { level: 1, name: 'Esta página não existe' })).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
  });
});

describe('professional sign-up', () => {
  // Professionals don't sign themselves up (SRS UC039): the Voltik team
  // checks the licence and activates the profile of an existing account.
  it('asks for no licence on the form and says the Voltik team activates the profile', async () => {
    const user = userEvent.setup();
    const { container } = renderRoute('/registar');
    await user.click(screen.getByText('Sou profissional de saúde'));
    expect(screen.getByLabelText(/Sou profissional de saúde/)).toBeChecked();
    expect(screen.queryByLabelText(/cédula/i)).toBeNull();
    expect(screen.queryByText(/em verificação/)).toBeNull();
    expect(screen.getByText('O perfil de profissional é ativado pela equipa Voltik.')).toBeInTheDocument();
    const mail = container.querySelector('.auth__verify a[href^="mailto:"]');
    expect(mail).toHaveAttribute('href', 'mailto:voltik.startup@gmail.com');
    expect(await axeViolations(container)).toEqual([]);
  });

  it('still opens with the professional profile picked from a ?perfil=profissional link', () => {
    renderRoute('/registar?perfil=profissional');
    expect(screen.getByLabelText(/Sou profissional de saúde/)).toBeChecked();
    expect(screen.getByText('O perfil de profissional é ativado pela equipa Voltik.')).toBeInTheDocument();
  });

  it('points companies to the business plan', () => {
    renderRoute('/registar');
    expect(screen.getByRole('link', { name: 'Veja como funciona o plano empresarial' })).toHaveAttribute('href', '/empresas');
  });
});
