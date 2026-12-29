import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { change } from '../../demo/db';
import { manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

test('"Médico" shows who follows the person', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/medico');
  expect(screen.getByText('Ana Ribeiro')).toBeInTheDocument();
  expect(screen.getByText('Endocrinologia, Clínica do Vale')).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});

test('without a doctor, it says how to invite one', async () => {
  change((db) => (db.assignments = db.assignments.filter((a) => a.patient_id !== manuel.id)));
  await openAs('manuel', '/portal/paciente/medico');
  expect(screen.getByRole('link', { name: 'Convidar um profissional' })).toHaveAttribute('href', '/portal/paciente/perfil/equipa');
});

test('Iris answers inside the portal', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/iris');
  expect(screen.getByRole('heading', { level: 1, name: 'Iris' })).toBeInTheDocument();
  await userEvent.click(await screen.findByRole('button', { name: 'Como correu a semana?' }));
  expect(await screen.findByText('Esta resposta ajudou?')).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});
