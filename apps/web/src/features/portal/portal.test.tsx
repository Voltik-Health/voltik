import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, test } from 'vitest';

import type { Me, ProfileType } from '../../api/types';
import { startDemoApi, openAs } from '../../test/portal';
import { renderRoute } from '../../test/renderRoute';
import { firstPage } from './firstPage';

startDemoApi();

describe('where someone goes after coming in', () => {
  const me = (...profile_types: ProfileType[]) => ({ profile_types }) as Me;

  test('to their own part, or to the last one they used', () => {
    expect(firstPage(me('patient'), {}, null)).toBe('/portal/paciente');
    expect(firstPage(me('patient', 'caregiver'), {}, 'cuidador')).toBe('/portal/cuidador');
    expect(firstPage(me('patient'), {}, 'cuidador')).toBe('/portal/paciente');
  });

  test('to the start, while there is no profile', () => {
    expect(firstPage(me(), {}, null)).toBe('/portal/comecar');
    expect(firstPage(me('caregiver'), { role: 'paciente' }, null)).toBe('/portal/comecar/paciente');
    expect(firstPage(me(), { role: 'profissional' }, null)).toBe('/portal/comecar/profissional');
  });

  test('to the invitation, with a code or with nobody to follow yet', () => {
    expect(firstPage(me(), { role: 'cuidador' }, null)).toBe('/portal/convite');
    expect(firstPage(me('caregiver'), { role: 'cuidador', code: 'K7MQ2XRP' }, null)).toBe('/portal/convite');
    expect(firstPage(me('caregiver'), { role: 'cuidador' }, null)).toBe('/portal/cuidador');
  });
});

test('without a session the portal asks to sign in, and remembers the page', async () => {
  const { router } = renderRoute('/portal/paciente');
  await waitFor(() => expect(router.state.location.pathname).toBe('/entrar'));
  expect(router.state.location.state).toEqual({ from: '/portal/paciente' });
});

test('the menu says where the person is', async () => {
  await openAs('manuel', '/portal/paciente');
  const nav = screen.getByRole('navigation', { name: 'Portal' });
  expect(within(nav).getAllByRole('link').map((a) => a.textContent)).toEqual(['Início', 'Diário', 'Histórico', 'Médico', 'Iris', 'MSManuel SousaPerfil']);
  expect(within(nav).getByRole('link', { name: 'Início' })).toHaveAttribute('aria-current', 'page');
});
