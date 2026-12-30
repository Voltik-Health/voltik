import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, expect, test, vi } from 'vitest';

import { change, readDb } from '../../demo/db';
import { DEMO_CODES, manuel, maria, teresa } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, settled, startDemoApi } from '../../test/portal';

const server = startDemoApi();
beforeEach(() => vi.setSystemTime('2026-12-29T15:00:00Z'));

const user = userEvent.setup();
const HOME = '/portal/clinico';
const file = (id: string) => `${HOME}/pacientes/${id}`;
const main = () => within(screen.getByRole('main'));
const names = () => main().getAllByRole('row').flatMap((row) => within(row).queryByRole('link')?.querySelector('strong')?.textContent ?? []);
const region = (name: string) => within(main().getByRole('region', { name }));

test('lists the patients, whoever needs a look first, with the numbers of each one', async () => {
  change((db) => (db.situation = { patientId: maria.id, kind: 'low', since: Date.now() }));
  const { container } = await openAs('ana', HOME);
  expect(main().getByRole('rowheader', { name: 'Ver primeiro' })).toBeInTheDocument();
  expect(names()).toHaveLength(6);
  expect(names()[0]).toBe('Maria Fernandes');
  const row = main().getByRole('row', { name: /Maria Fernandes/ });
  expect(row).toHaveTextContent('81 anos, tipo 2');
  expect(row).toHaveTextContent('Muito baixo');
  expect(row).toHaveTextContent(/\d+% abaixo, \d+% acima/);
  expect(main().getByRole('status')).toHaveTextContent('6 com acesso autorizado');
  expect(await axeViolations(container)).toEqual([]);
});

test('finds a patient by name or by what is happening, and keeps the list when coming back', async () => {
  change((db) => (db.situation = { patientId: maria.id, kind: 'low', since: Date.now() }));
  const { router } = await openAs('ana', HOME);
  await user.click(screen.getByRole('button', { name: /^Com alertas/ }));
  expect(names()).toContain('Maria Fernandes');
  expect(main().getByRole('status')).toHaveTextContent(/^\d de 6 pacientes$/);

  await user.type(screen.getByRole('searchbox', { name: 'Procurar paciente' }), 'mária');
  expect(names()).toEqual(['Maria Fernandes']);
  expect(router.state.location.search).toBe('?ver=alertas&nome=m%C3%A1ria');

  await user.click(screen.getByRole('link', { name: /Maria Fernandes/ }));
  await screen.findByRole('heading', { level: 1, name: 'Maria Fernandes' });
  await settled();
  await user.click(region('Resumo').getByRole('button', { name: '7 dias' })); // another address, and still the way back
  await user.click(screen.getByRole('link', { name: 'Pacientes', current: false }));
  await waitFor(() => expect(names()).toEqual(['Maria Fernandes']));
  expect(screen.getByRole('searchbox')).toHaveValue('mária');

  await user.type(screen.getByRole('searchbox'), 'xyz');
  expect(main().getByText('Nenhum paciente nesta lista')).toBeInTheDocument();
});

test('the file has the figures of whole days, and the days are in the address', async () => {
  const { container, router } = await openAs('ana', file(manuel.id));
  const summary = () => region('Resumo');
  expect(summary().getByRole('heading', { name: /^\d+% do tempo no intervalo$/ })).toBeInTheDocument();
  expect(summary().getByText(/^15–28 de dezembro de 2026, com leituras em \d+% do tempo\.$/)).toBeInTheDocument();
  expect(summary().getByText('GMI').nextElementSibling).toHaveTextContent(/^\d,\d+%/);
  expect(summary().getByRole('heading', { name: 'Dia típico' })).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);

  await user.click(summary().getByRole('button', { name: '7 dias' }));
  expect(router.state.location.search).toBe('?dias=7');
  expect(await summary().findByText(/^22–28 de dezembro de 2026, com/)).toBeInTheDocument();
  expect(summary().getByText('GMI').nextElementSibling).toHaveTextContent('—precisa de 14 dias com leituras');

  await user.click(summary().getByRole('button', { name: 'Datas' }));
  const from = summary().getByLabelText('De');
  await user.clear(from);
  await user.type(from, '2026-12-27');
  await user.click(summary().getByRole('button', { name: 'Ver estes dias' }));
  expect(await summary().findByText(/^27–28 de dezembro de 2026, com/)).toBeInTheDocument();
  expect(summary().queryByRole('heading', { name: 'Dia típico' })).not.toBeInTheDocument(); // two days are not enough
});

test('shows one day at a time, with the diary beside the glucose', async () => {
  await openAs('ana', file(manuel.id));
  const day = () => region('Dia a dia');
  expect(day().getByRole('figure')).toHaveTextContent(/^Glicemia, Hoje\. Entre \d+ e \d+ mg\/dL/);
  await user.click(day().getByRole('button', { name: 'segunda-feira, 28 de dezembro' }));
  await waitFor(() => expect(day().getByRole('figure')).toHaveTextContent(/^Glicemia, Ontem\./));
  expect(day().getByText('Jantar')).toBeInTheDocument();
  expect(day().queryByRole('button', { name: /^Apagar/ })).not.toBeInTheDocument();
});

test('sees the alerts, but closing them is for the patient and the family', async () => {
  change((db) => (db.situation = { patientId: manuel.id, kind: 'low', since: Date.now() - 20 * 60_000 }));
  await openAs('ana', file(manuel.id));
  const alerts = region('Alertas recentes');
  expect(alerts.getAllByRole('listitem')).toHaveLength(3);
  expect(alerts.getAllByText('Por ver').length).toBeGreaterThan(0);
  expect(screen.queryByRole('button', { name: /^Já vi/ })).not.toBeInTheDocument();
  await user.click(alerts.getByRole('button', { name: /^Ver os \d+ alertas$/ }));
  expect(alerts.getAllByRole('listitem').length).toBeGreaterThan(3);
});

test('saves the notes, and an empty text clears them', async () => {
  await openAs('ana', file(manuel.id));
  const notes = screen.getByLabelText('O que quer guardar sobre este paciente');
  expect(notes).toHaveAccessibleDescription('O paciente também pode ler estas notas.');
  await user.clear(notes);
  await user.type(notes, 'Rever o jantar.');
  await user.click(screen.getByRole('button', { name: 'Guardar notas' }));
  expect(await screen.findByText('Notas guardadas')).toBeInTheDocument();
  expect(readDb().patients[manuel.id]!.clinical_notes).toBe('Rever o jantar.');

  await user.clear(notes);
  await user.click(screen.getByRole('button', { name: 'Guardar notas' }));
  await waitFor(() => expect(readDb().patients[manuel.id]!.clinical_notes).toBeNull());
});

test('makes a report of the chosen days and opens it', async () => {
  const { router } = await openAs('ana', `${file(manuel.id)}?dias=7`);
  await user.click(screen.getByRole('button', { name: 'Criar relatório' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Criar relatório' }));
  expect(dialog.getByLabelText('De')).toHaveValue('2026-12-22');
  await user.click(dialog.getByRole('button', { name: 'Criar relatório' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Relatório de glicemia' })).toBeInTheDocument();
  expect(router.state.location.pathname).toMatch(new RegExp(`^${file(manuel.id)}/relatorios/`));
  expect(screen.getByText('2 de março de 1968')).toBeInTheDocument(); // only a clinician gets the date of birth
  expect(readDb().reports.at(-1)).toMatchObject({ generated_by_role: 'professional', start_date: '2026-12-22', end_date: '2026-12-28' });
});

test('says that no more reports can be made today', async () => {
  server.use(http.post('*/v1/patients/:id/reports', () => HttpResponse.json({ code: 'rate_limited', message: '', details: [] }, { status: 429 })));
  await openAs('ana', file(manuel.id));
  await user.click(screen.getByRole('button', { name: 'Criar relatório' }));
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Criar relatório' }));
  expect(await screen.findByRole('alert')).toHaveTextContent(/^Já se criaram 20 relatórios/);
});

test('ends the follow-up only after a yes', async () => {
  const { router } = await openAs('ana', file(maria.id));
  await user.click(screen.getByRole('button', { name: 'Terminar acompanhamento' }));
  await user.click(within(screen.getByRole('dialog', { name: 'Terminar o acompanhamento de Maria Fernandes?' })).getByRole('button', { name: 'Sim, terminar' }));
  expect(await screen.findByText('Já não acompanha Maria Fernandes')).toBeInTheDocument();
  await waitFor(() => expect(router.state.location.pathname).toBe(HOME));
  await waitFor(() => expect(names()).toHaveLength(5));
  expect(names()).not.toContain('Maria Fernandes');
});

test('has nothing about someone who is not a patient, until they send a code', async () => {
  change((db) => db.invites.forEach((invite) => Object.assign(invite, { invite_type: 'health_professional', permission_level: null })));
  const { router } = await openAs('ana', file(teresa.id));
  expect(screen.getByRole('heading', { level: 1, name: 'Não acompanha este paciente' })).toBeInTheDocument();
  expect(screen.getByRole('main')).not.toHaveTextContent('Teresa');

  await user.click(screen.getByRole('link', { name: 'Pacientes', current: false }));
  await user.click(await screen.findByRole('link', { name: 'Juntar paciente com código' }));
  await user.type(await screen.findByLabelText('Escreva o código que a pessoa lhe enviou'), DEMO_CODES.invite);
  await user.click(screen.getByRole('button', { name: 'Acompanhar' }));
  await waitFor(() => expect(router.state.location.pathname).toBe(file(teresa.id)));
  expect(await screen.findByRole('heading', { level: 1, name: 'Teresa Lopes' })).toBeInTheDocument();
});

test('someone without patients is told how they arrive', async () => {
  change((db) => (db.assignments = []));
  await openAs('ana', HOME);
  expect(main().getByText('Ainda não segue nenhum paciente')).toBeInTheDocument();
  expect(main().getByRole('link', { name: 'Juntar paciente com código' })).toBeInTheDocument();
  expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
});

test('takes a clinician who opens the pages of a caregiver back to their own', async () => {
  const { router } = await openAs('ana', '/portal/cuidador/alertas');
  await waitFor(() => expect(router.state.location.pathname).toBe(HOME));
});
