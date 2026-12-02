import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { applyLocale } from '../features/i18n/locale';
import { axeViolations } from '../test/axe';
import { renderRoute } from '../test/renderRoute';

describe('/medicos', () => {
  it('explains the portal and how a professional joins, and asks for access by email', async () => {
    const { container } = renderRoute('/medicos');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Acompanhe os seus doentes');
    expect(screen.getByRole('heading', { level: 2, name: 'Como entra um profissional' })).toBeInTheDocument();
    const ctas = screen.getAllByRole('link', { name: 'Pedir acesso de profissional' });
    expect(ctas.length).toBeGreaterThan(0);
    for (const cta of ctas) {
      expect(cta.getAttribute('href')).toMatch(/^mailto:voltik\.startup@gmail\.com\?subject=Acesso%20de%20profissional/);
    }
    expect(await axeViolations(container)).toEqual([]);
  });

  it('promises nothing the SRS does not do: no self-registration, email notice, badge or monitoring', () => {
    renderRoute('/medicos');
    const page = document.body.textContent!;
    expect(page).toMatch(/Os profissionais não se registam sozinhos/);
    expect(page).not.toMatch(/avisamos por email|acesso é suspenso|"Verificado"|previsões que a Iris fez/);
  });
});

describe('/empresas', () => {
  it('explains the business flow and contacts the team by email', async () => {
    const { container } = renderRoute('/empresas');
    expect(screen.getByRole('heading', { level: 1, name: 'Proteja quem trabalha com diabetes' })).toBeInTheDocument();
    // The company sees seats and codes only (SRS UC030, UC031), never health figures.
    const page = document.body.textContent!;
    expect(page).not.toMatch(/total de alertas|agregados e anónimos/);
    expect(page).toMatch(/medicina do trabalho/);
    expect(page).toMatch(/menos de 5/);
    expect(screen.getByRole('heading', { level: 2, name: 'O que a empresa vê, e o que nunca vê' })).toBeInTheDocument();
    const ctas = screen.getAllByRole('link', { name: 'Falar com a equipa' });
    for (const cta of ctas) {
      expect(cta.getAttribute('href')).toMatch(/^mailto:voltik\.startup@gmail\.com\?subject=Plano%20empresarial/);
    }
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('/empresas in English', () => {
  it('pre-fills the email in English too', () => {
    act(() => applyLocale('en'));
    renderRoute('/empresas');
    for (const cta of screen.getAllByRole('link', { name: 'Talk to the team' })) {
      const href = cta.getAttribute('href')!;
      expect(href).toMatch(/^mailto:voltik\.startup@gmail\.com\?subject=Voltik%20business%20plan/);
      expect(decodeURIComponent(href)).toContain('Approximate number of employees:');
      expect(decodeURIComponent(href)).not.toContain('with diabetes');
    }
  });
});

describe('/familias', () => {
  it('explains how caregivers start, what to do on an alert and what they never see', async () => {
    const { container } = renderRoute('/familias');
    expect(screen.getByRole('heading', { level: 1, name: 'Saiba que está tudo bem, mesmo à distância' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Recebeu um alerta. E agora?' })).toBeInTheDocument();
    expect(screen.getByText(/Se a pessoa estiver confusa ou inconsciente, ligue 112/)).toBeInTheDocument();
    // Only what the SRS has: three access levels, no "Já comi", no value in the example.
    const page = document.body.textContent!;
    expect(page).toMatch(/só alertas; alertas e valores .*; ou acesso completo/);
    expect(page).not.toMatch(/Já comi|mg\/dL/);
    for (const cta of screen.getAllByRole('link', { name: 'Criar conta de cuidador' })) {
      expect(cta).toHaveAttribute('href', '/registar?perfil=cuidador');
    }
    expect(await axeViolations(container)).toEqual([]);
  });

  it('opens sign-up with the caregiver profile picked', () => {
    renderRoute('/registar?perfil=cuidador');
    expect(screen.getByLabelText(/Cuido de alguém/)).toBeChecked();
  });
});

describe('header "Para quem" menu', () => {
  it('opens a list of the four audiences and closes with Escape', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    const nav = screen.getByRole('navigation', { name: 'Principal' });
    const button = within(nav).getByRole('button', { name: 'Para quem' });
    expect(button).toHaveAttribute('aria-expanded', 'false');
    await user.click(button);
    expect(button).toHaveAttribute('aria-expanded', 'true');
    for (const [name, href] of [
      [/Pessoas com diabetes/, '/'],
      [/Famílias e cuidadores/, '/familias'],
      [/Médicos/, '/medicos'],
      [/Empresas/, '/empresas'],
    ] as const) {
      expect(within(nav).getByRole('link', { name })).toHaveAttribute('href', href);
    }
    await user.keyboard('{Escape}');
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });

  it('closes when focus or a click goes elsewhere', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    const button = screen.getByRole('button', { name: 'Para quem' });
    await user.click(button);
    await user.click(screen.getByRole('heading', { level: 1 }));
    expect(button).toHaveAttribute('aria-expanded', 'false');
    await user.click(button);
    await user.tab({ shift: true });
    await user.tab({ shift: true });
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });

  it('closes after choosing an audience', async () => {
    const user = userEvent.setup();
    const { router } = renderRoute('/');
    const nav = screen.getByRole('navigation', { name: 'Principal' });
    await user.click(within(nav).getByRole('button', { name: 'Para quem' }));
    await user.click(within(nav).getByRole('link', { name: /Médicos/ }));
    expect(router.state.location.pathname).toBe('/medicos');
    expect(within(nav).getByRole('button', { name: 'Para quem' })).toHaveAttribute('aria-expanded', 'false');
  });

  it('lists the same four audiences in the mobile menu', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    await user.click(screen.getByRole('button', { name: 'Abrir menu' }));
    const group = screen.getByRole('list', { name: 'Para quem' });
    expect(within(group).getAllByRole('link')).toHaveLength(4);
  });
});
