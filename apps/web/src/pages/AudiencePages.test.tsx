import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { axeViolations } from '../test/axe';
import { renderRoute } from '../test/renderRoute';

describe('/medicos', () => {
  it('explains the portal and the licence verification, and links to professional sign-up', async () => {
    const { container } = renderRoute('/medicos');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Acompanhe os seus doentes');
    expect(screen.getByRole('heading', { level: 2, name: 'Verificamos cada profissional' })).toBeInTheDocument();
    for (const cta of screen.getAllByRole('link', { name: 'Criar conta de profissional' })) {
      expect(cta).toHaveAttribute('href', '/registar?perfil=profissional');
    }
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('/empresas', () => {
  it('explains the business flow and contacts the team by email', async () => {
    const { container } = renderRoute('/empresas');
    expect(screen.getByRole('heading', { level: 1, name: 'Proteja quem trabalha com diabetes' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'O que a empresa vê, e o que nunca vê' })).toBeInTheDocument();
    const ctas = screen.getAllByRole('link', { name: 'Falar com a equipa' });
    for (const cta of ctas) {
      expect(cta.getAttribute('href')).toMatch(/^mailto:voltik\.startup@gmail\.com\?subject=Plano%20empresarial/);
    }
    expect(await axeViolations(container)).toEqual([]);
  });
});

describe('header menu', () => {
  it('links to the doctors and companies pages', () => {
    renderRoute('/');
    const nav = screen.getByRole('navigation', { name: 'Principal' });
    expect(within(nav).getByRole('link', { name: 'Para médicos' })).toHaveAttribute('href', '/medicos');
    expect(within(nav).getByRole('link', { name: 'Para empresas' })).toHaveAttribute('href', '/empresas');
  });
});
