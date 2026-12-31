import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, expect, test, vi } from 'vitest';

import { change } from '../../demo/db';
import { addDays, dayOf } from '../../lib/dates';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

// Three in the afternoon in Portugal: the lunch was eaten and the dinner is still planned.
beforeEach(() => vi.setSystemTime('2026-12-29T15:00:00Z'));

const DIARY = '/portal/paciente/diario';
const user = userEvent.setup();
const line = (name: RegExp) => screen.getByText(name, { selector: '.entry strong' }).closest('li')!;

test('shows the day by hours, with what is planned apart', async () => {
  const { container } = await openAs('manuel', DIARY);
  expect(screen.getByText('terça-feira, 29 de dezembro', { selector: 'p' })).toBeInTheDocument();
  const planned = within(screen.getByRole('region', { name: 'Planeado' }));
  expect(planned.getByText('Jantar')).toBeInTheDocument();
  const done = within(screen.getByRole('region', { name: 'Por horas' }));
  expect(done.getByText('Almoço')).toBeInTheDocument();
  expect(done.queryByText('Jantar')).not.toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});

test('goes to another day of the week, and keeps it in the address', async () => {
  const { router } = await openAs('manuel', DIARY);
  await user.click(screen.getByRole('button', { name: 'segunda-feira, 28 de dezembro' }));
  expect(await screen.findByText('segunda-feira, 28 de dezembro', { selector: 'p' })).toBeInTheDocument();
  expect(router.state.location.search).toBe('?dia=2026-12-28');
  await user.click(screen.getByRole('button', { name: 'Hoje' }));
  expect(router.state.location.search).toBe('');
});

test('a day that has not come yet only takes plans', async () => {
  await openAs('manuel', `${DIARY}?dia=${addDays(dayOf(Date.now()), 3)}&registar=insulina`);
  expect(screen.getByText('Nada planeado')).toBeInTheDocument();
  expect(within(screen.getByRole('navigation', { name: 'Registar' })).getAllByRole('link')).toHaveLength(1);
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});

test('logs insulin: says what is wrong in the field, then saves', async () => {
  await openAs('manuel', `${DIARY}?registar=insulina`);
  const form = within(await screen.findByRole('dialog', { name: 'Registar insulina' }));
  await user.click(form.getByRole('button', { name: 'Guardar' }));
  expect(form.getByText('Escolha a insulina.')).toBeInTheDocument();
  expect(form.getByRole('radio', { name: /Rápida/ })).toHaveFocus();

  await user.click(form.getByRole('radio', { name: /Rápida/ }));
  const dose = form.getByRole('textbox', { name: 'Quantas unidades?' });
  await user.type(dose, '3,2');
  await user.click(form.getByRole('button', { name: 'Guardar' }));
  expect(dose).toHaveAccessibleDescription('Escreva de 0,5 a 100, de meia em meia unidade.');

  await user.clear(dose);
  await user.type(dose, '3,5');
  await user.click(form.getByRole('button', { name: 'Guardar' }));
  expect(await screen.findByText('Guardado: 3,5 U de insulina rápida')).toBeInTheDocument();
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument()); // the address changes a moment later
  expect(await screen.findByText('3,5 U')).toBeInTheDocument();
});

test('asks again before a dose that looks like a mistake', async () => {
  await openAs('manuel', `${DIARY}?registar=insulina`);
  const form = within(await screen.findByRole('dialog', { name: 'Registar insulina' }));
  await user.click(form.getByRole('radio', { name: /Rápida/ }));
  await user.type(form.getByRole('textbox', { name: 'Quantas unidades?' }), '40');
  await user.click(form.getByRole('button', { name: 'Guardar' }));
  const sure = within(await screen.findByRole('dialog', { name: 'São mesmo 40 unidades?' }));
  await user.click(sure.getByRole('button', { name: 'Voltar e corrigir' }));
  expect(screen.queryByText('40 U')).not.toBeInTheDocument();
});

test('a low finger-prick goes to the home, which says what to do', async () => {
  const { router } = await openAs('manuel', `${DIARY}?registar=picada`);
  const form = within(await screen.findByRole('dialog', { name: 'Registar picada' }));
  await user.type(form.getByRole('textbox', { name: 'Que valor deu o medidor?' }), '52');
  await user.click(form.getByRole('button', { name: 'Guardar picada' }));
  await waitFor(() => expect(router.state.location.pathname).toBe('/portal/paciente'));
  expect(await screen.findByText('Trate agora do valor baixo')).toBeInTheDocument();
});

test('puts a meal together from the catalogue and saves it', async () => {
  await openAs('manuel', `${DIARY}/refeicao`);
  await user.click(screen.getByRole('button', { name: 'Guardar refeição' }));
  expect(screen.getByText('Junte pelo menos um alimento.')).toBeInTheDocument();

  await user.type(screen.getByRole('searchbox', { name: 'Procurar comida' }), 'arroz');
  await user.click(await screen.findByRole('button', { name: 'Juntar Arroz branco cozido' }));
  const grams = screen.getByRole('textbox', { name: 'Quantidade de Arroz branco cozido' });
  await user.clear(grams);
  await user.type(grams, '150');
  expect(screen.getByText('42 g')).toBeInTheDocument();
  await user.selectOptions(screen.getByRole('combobox', { name: 'Que refeição é?' }), 'Ceia');
  await user.click(screen.getByRole('button', { name: 'Guardar refeição' }));

  expect(await screen.findByText('Ceia: 42 g guardados')).toBeInTheDocument();
  expect(await screen.findByText('Arroz branco cozido (150 g)')).toBeInTheDocument();
});

test('deletes a record only after asking', async () => {
  await openAs('manuel', DIARY);
  await user.click(within(line(/^Almoço$/)).getByRole('button', { name: /^Apagar Almoço/ }));
  await user.click(within(screen.getByRole('dialog', { name: 'Apagar esta refeição?' })).getByRole('button', { name: 'Sim, apagar' }));
  await waitFor(() => expect(screen.queryByText('Almoço')).not.toBeInTheDocument());
});

test('without a connection nothing is lost: the form stays, and says why', async () => {
  await openAs('manuel', `${DIARY}?registar=atividade`);
  const form = within(await screen.findByRole('dialog', { name: 'Registar atividade' }));
  await user.selectOptions(form.getByRole('combobox', { name: 'O que fez?' }), 'Caminhar');
  await user.click(form.getByRole('radio', { name: 'Leve' }));
  change((db) => (db.network = 'offline'));
  await user.click(form.getByRole('button', { name: 'Guardar atividade' }));
  expect(await form.findByRole('alert')).toHaveTextContent('Sem ligação à Voltik. Nada foi guardado.');
  expect(form.getByRole('combobox', { name: 'O que fez?' })).toHaveValue('Caminhar');
});
