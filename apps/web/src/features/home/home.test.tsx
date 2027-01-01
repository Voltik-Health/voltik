import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { change, newDevice } from '../../demo/db';
import { manuel } from '../../demo/people';
import { HOUR } from '../../lib/dates';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

const simulate = (kind: 'normal' | 'low' | 'high' | 'falling' | 'silent') => change((db) => (db.situation = { patientId: manuel.id, kind, since: Date.now() }));

test('says how the glucose is, where it comes from and what the day has so far', async () => {
  const { container } = await openAs('manuel', '/portal/paciente');
  expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Olá, Manuel');
  expect(screen.getByText(/^Sensor de glicemia, /)).toBeInTheDocument();
  expect(screen.getByText('O seu intervalo: 70 a 180 mg/dL')).toBeInTheDocument();
  expect(screen.getByText('Hidratos comidos')).toBeInTheDocument();
  expect(within(screen.getByRole('navigation', { name: 'Registar' })).getAllByRole('link')).toHaveLength(4);
  expect(await axeViolations(container)).toEqual([]);
});

test('a very low value comes first, with 112 and without a forecast', async () => {
  simulate('low');
  await openAs('manuel', '/portal/paciente');
  const warning = await screen.findByRole('alert');
  expect(warning).toHaveTextContent('Trate agora do valor baixo');
  expect(within(warning).getByRole('link', { name: 'Ligar 112' })).toHaveAttribute('href', 'tel:112');
  expect(screen.getByRole('heading', { name: 'Valor muito baixo', level: 2 })).toBeInTheDocument();
});

test('an old value is never shown as fine', async () => {
  simulate('silent');
  await openAs('manuel', '/portal/paciente');
  expect(await screen.findByRole('heading', { name: 'Sem valores recentes' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'O sensor deixou de responder' })).toBeInTheDocument();
  expect(screen.queryByText(/Previsão experimental/)).not.toBeInTheDocument();
});

test('values that always come late from a Dexcom account are not a sensor that stopped', async () => {
  simulate('normal');
  change((db) => {
    db.devices = [newDevice(manuel.id, 'cgm_sensor', 'Dexcom', { connected_account: 'dexcom' })];
    db.sensors[manuel.id] = { from: db.sensors[manuel.id]!.from, until: Date.now() - 4 * HOUR };
  });
  await openAs('manuel', '/portal/paciente');
  expect(await screen.findByRole('heading', { name: 'Sem valores de agora' })).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'O sensor deixou de responder' })).not.toBeInTheDocument();
  // Nothing in the last 3 hours: the chart opens on the day.
  expect(await screen.findByRole('button', { name: '24 horas', pressed: true })).toBeInTheDocument();
});

test('an alert leaves the page once it was seen', async () => {
  simulate('high');
  await openAs('manuel', '/portal/paciente');
  expect(await screen.findByText(/^Alerta por ver/)).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Já vi' }));
  expect(await screen.findByText('Alerta visto.')).toBeInTheDocument();
  await waitFor(() => expect(screen.queryByText(/^Alerta por ver/)).not.toBeInTheDocument());
});
