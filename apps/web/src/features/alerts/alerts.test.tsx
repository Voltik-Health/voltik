import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { change } from '../../demo/db';
import { manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

const section = (name: string) => within(screen.getByRole('region', { name }));

test('an alert goes from "Por ver" to "Já vistos" with the name of who saw it', async () => {
  change((db) => (db.situation = { patientId: manuel.id, kind: 'high', since: Date.now() }));
  const { container } = await openAs('manuel', '/portal/paciente/alertas');
  expect(section('Por ver').getAllByRole('listitem')).toHaveLength(1);
  expect(await axeViolations(container)).toEqual([]);

  await userEvent.click(section('Por ver').getByRole('button', { name: /^Já vi/ }));
  expect(await screen.findByText('Sem alertas por ver.')).toBeInTheDocument();
  expect(section('Já vistos').getAllByRole('listitem')[0]).toHaveTextContent(/Valor muito alto.*266 mg\/dL.*Visto por Manuel Sousa/);
});

test('with everything seen there is nothing left to confirm', async () => {
  await openAs('manuel', '/portal/paciente/alertas');
  expect(screen.getByText('Sem alertas por ver.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /^Já vi/ })).not.toBeInTheDocument();
  expect(section('Já vistos').getAllByRole('listitem').length).toBeGreaterThan(0);
});
