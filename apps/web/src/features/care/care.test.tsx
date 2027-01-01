import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { change, newDevice } from '../../demo/db';
import { ACCOUNTS, joaquim, manuel, maria, teresa } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, settled, startDemoApi } from '../../test/portal';

startDemoApi();

const user = userEvent.setup();
const page = (id: string) => `/portal/cuidador/pessoas/${id}`;
const main = () => within(screen.getByRole('main'));

test('lists who is followed, whoever needs a look first, and says who it is', async () => {
  change((db) => (db.situation = { patientId: maria.id, kind: 'low', since: Date.now() }));
  const { container } = await openAs('ines', '/portal/cuidador');
  const names = main().getAllByRole('listitem').map((row) => within(row).getByText(/^\w+ \w+$/, { selector: 'strong' }).textContent);
  expect(names[0]).toBe('Maria Fernandes');
  expect(names).toHaveLength(3);
  expect(main().getByRole('status')).toHaveTextContent(/^Precisa de atenção: Maria/);
  expect(await axeViolations(container)).toEqual([]);
});

test('says only about the alerts for who shares only the alerts', async () => {
  await openAs('ines', '/portal/cuidador');
  const row = main().getByRole('link', { name: /Joaquim Alves/ });
  expect(row).toHaveTextContent('Só recebe alertas desta pessoa');
  expect(row).not.toHaveTextContent('mg/dL');

  await user.click(row);
  expect(await screen.findByRole('heading', { level: 1, name: 'Joaquim Alves' })).toBeInTheDocument();
  await settled();
  expect(main().getByRole('heading', { name: 'Alertas recentes' })).toBeInTheDocument();
  expect(main().getByText('Só recebe alertas desta pessoa.')).toBeInTheDocument();
  for (const hidden of ['Últimas 24 horas', 'Registos das últimas 24 horas', 'Relatórios', 'Contactos de emergência']) {
    expect(main().queryByRole('heading', { name: hidden })).not.toBeInTheDocument();
  }
  expect(screen.getByRole('main')).not.toHaveTextContent('mg/dL');
});

test('shows the values, but not the diary, to who may see alerts and values', async () => {
  await openAs('ines', page(maria.id));
  expect(main().getByRole('heading', { name: 'Últimas 24 horas' })).toBeInTheDocument();
  expect(main().getByText('Pode ver alertas e valores. Não vê o diário completo.')).toBeInTheDocument();
  for (const hidden of ['Registos das últimas 24 horas', 'Relatórios', 'Contactos de emergência']) {
    expect(main().queryByRole('heading', { name: hidden })).not.toBeInTheDocument();
  }
});

test('shows the diary, the contacts and the reports to who may see everything', async () => {
  const { container } = await openAs('ines', page(manuel.id));
  expect(main().getByRole('heading', { name: 'Registos das últimas 24 horas' })).toBeInTheDocument();
  expect(main().queryByRole('button', { name: /^Apagar/ })).not.toBeInTheDocument();
  expect(main().getByRole('link', { name: 'Ligar a Pedro Sousa' })).toHaveAttribute('href', 'tel:+351912000002');
  expect(await axeViolations(container)).toEqual([]);

  await user.click(within(main().getByRole('region', { name: 'Relatórios' })).getAllByRole('link')[0]!);
  expect(await screen.findByRole('heading', { level: 1, name: 'Relatório de glicemia' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Manuel Sousa' })).toBeInTheDocument();
  expect(screen.queryByText('Data de nascimento')).not.toBeInTheDocument(); // the API does not give it to a caregiver
});

test('says that no alert comes from a Dexcom account', async () => {
  change((db) => db.devices.push(newDevice(joaquim.id, 'cgm_sensor', 'Dexcom', { connected_account: 'dexcom' })));
  await openAs('ines', page(joaquim.id));
  expect(await screen.findByRole('heading', { name: 'A Voltik não avisa dos valores do sensor' })).toBeInTheDocument();
});

test('warns that a value may drop, and says what to do', async () => {
  change((db) => (db.situation = { patientId: manuel.id, kind: 'falling', since: Date.now() - 10 * 60_000 }));
  await openAs('ines', page(manuel.id));
  expect(main().getByRole('heading', { name: 'Risco de valor baixo', level: 2 })).toBeInTheDocument();
});

test('says whose each alert is, and marks it as seen', async () => {
  change((db) => (db.situation = { patientId: manuel.id, kind: 'low', since: Date.now() - 20 * 60_000 }));
  await openAs('ines', '/portal/cuidador/alertas');
  const pending = () => within(screen.getByRole('region', { name: 'Por ver' }));
  const alert = pending().getAllByRole('listitem').find((row) => row.textContent.includes('Manuel Sousa: valor muito baixo'))!;
  const before = pending().getAllByRole('listitem').length;
  await user.click(within(alert).getByRole('button', { name: /^Já vi/ }));
  await waitFor(() => expect(pending().queryAllByRole('listitem')).toHaveLength(before - 1));
  expect(within(screen.getByRole('region', { name: 'Já vistos' })).getAllByText('Visto por Inês Sousa').length).toBeGreaterThan(0);
});

test('an alert from before the invitation can be seen, but not confirmed', async () => {
  change((db) => {
    db.situation = { patientId: manuel.id, kind: 'low', since: Date.now() - 20 * 60_000 };
    db.links.find((link) => link.patient_id === manuel.id && link.user_id === ACCOUNTS.ines.id)!.linked_at = new Date().toISOString();
  });
  await openAs('ines', page(manuel.id));
  const pending = within(main().getByRole('region', { name: 'Alertas por ver' }));
  expect(pending.getByText('Valor muito baixo')).toBeInTheDocument();
  expect(pending.getByText('Só quem a Voltik avisou pode dizer que já viu.')).toBeInTheDocument();
  expect(pending.queryByRole('button', { name: /^Já vi/ })).not.toBeInTheDocument();
});

test('stops following someone only after a yes, and leaves this part of the portal with the last one', async () => {
  change((db) => (db.links = db.links.filter((link) => link.patient_id === joaquim.id)));
  const { router } = await openAs('ines', page(joaquim.id));
  await user.click(main().getByRole('button', { name: 'Deixar de acompanhar' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Deixar de acompanhar Joaquim Alves?' }));
  await user.click(dialog.getByRole('button', { name: 'Sim, deixar de acompanhar' }));
  expect(await screen.findByText('Já não acompanha Joaquim Alves')).toBeInTheDocument();
  await waitFor(() => expect(router.state.location.pathname).toBe('/portal/comecar'));
});

test('has nothing about someone who is not followed', async () => {
  await openAs('ines', page(teresa.id));
  expect(screen.getByRole('heading', { level: 1, name: 'Não acompanha esta pessoa' })).toBeInTheDocument();
  expect(screen.getByRole('main')).not.toHaveTextContent('Teresa');
});

test('takes a caregiver who opens the patient’s pages back to their own', async () => {
  const { router } = await openAs('ines', '/portal/paciente/diario');
  await waitFor(() => expect(router.state.location.pathname).toBe('/portal/cuidador'));
});
