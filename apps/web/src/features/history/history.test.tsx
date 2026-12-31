import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, expect, test, vi } from 'vitest';

import type { ClinicalReport } from '../../api/types';
import { readDb } from '../../demo/db';
import { reportsOf } from '../../demo/handlers/reports';
import { manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, settled, startDemoApi } from '../../test/portal';

startDemoApi();
beforeEach(() => vi.setSystemTime('2026-12-29T15:00:00Z'));

const HISTORY = '/portal/paciente/historico';
const user = userEvent.setup();
const lastReport = (): ClinicalReport => reportsOf(readDb(), manuel, Date.now())[0]!;

test('says how the last seven days were, in words, in figures and in a list', async () => {
  const { container } = await openAs('manuel', HISTORY);
  expect(screen.getByRole('heading', { name: /^\d+% do tempo no intervalo$/ })).toBeInTheDocument();
  expect(screen.getByText(/^23–29 de dezembro de 2026\./, { selector: '.lede' })).toBeInTheDocument();
  expect(screen.getByText('No intervalo, 70 a 180')).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});

test('the period is in the address, and the dates are checked', async () => {
  const { router } = await openAs('manuel', HISTORY);
  await user.click(screen.getByRole('button', { name: 'Datas' }));
  await settled();
  const from = screen.getByLabelText('De');
  await user.clear(from);
  await user.type(from, '2026-12-31');
  await user.click(screen.getByRole('button', { name: 'Ver estes dias' }));
  expect(from).toHaveAccessibleDescription('O primeiro dia tem de ser antes do último.');

  await user.clear(from);
  await user.type(from, '2026-12-01');
  await user.click(screen.getByRole('button', { name: 'Ver estes dias' }));
  expect(router.state.location.search).toBe('?periodo=datas&de=2026-12-01&ate=2026-12-29');
  expect(await screen.findByText(/^1–29 de dezembro de 2026\./, { selector: '.lede' })).toBeInTheDocument();
});

test('a report shows the numbers of the API, as they are', async () => {
  const report = lastReport();
  const { container } = await openAs('manuel', `${HISTORY}/${report.id}`);
  await user.click(screen.getByRole('button', { name: 'Linguagem técnica' }));
  const [table] = screen.getAllByRole('table', { name: 'Todos os números do relatório' });
  const value = (name: RegExp) => within(within(table!).getByRole('rowheader', { name }).closest('tr')!).getByRole('cell').textContent;
  const text = (n: number) => String(n).replace('.', ',');
  expect(value(/TIR/)).toBe(`${text(report.time_in_range_percent)}%`);
  expect(value(/TBR/)).toBe(`${text(report.time_below_range_percent)}%`);
  expect(value(/TAR/)).toBe(`${text(report.time_above_range_percent)}%`);
  expect(value(/Glicemia média/)).toBe(`${report.mean_glucose_mg_dl} mg/dL`);
  expect(value(/CV/)).toBe(`${text(report.coefficient_of_variation_percent!)}%`);
  expect(value(/GMI/)).toBe('Sem dados suficientes'); // it needs 14 days
  expect(await axeViolations(container)).toEqual([]);
});

test('"Guardar PDF" prints, in the light theme', async () => {
  document.documentElement.setAttribute('data-theme', 'dark');
  const themes: (string | null)[] = [];
  vi.stubGlobal('print', () => {
    window.dispatchEvent(new Event('beforeprint'));
    themes.push(document.documentElement.getAttribute('data-theme'));
    window.dispatchEvent(new Event('afterprint'));
  });
  await openAs('manuel', `${HISTORY}/${lastReport().id}`);
  await user.click(screen.getByRole('button', { name: 'Guardar PDF' }));
  expect(themes).toEqual(['light']);
  expect(document.documentElement).toHaveAttribute('data-theme', 'dark');
  expect(document.title).toMatch(/^Relatório de glicemia · \d+–\d+ de dezembro de 2026/);
  vi.unstubAllGlobals();
});

test('creates a report of the days in sight, and deletes it', async () => {
  const { router } = await openAs('manuel', `${HISTORY}?periodo=mes`);
  await user.click(screen.getByRole('button', { name: 'Criar relatório' }));
  await user.click(within(screen.getByRole('dialog', { name: 'Criar relatório' })).getByRole('button', { name: 'Criar relatório' }));
  expect(await screen.findByText('Relatório criado')).toBeInTheDocument();
  expect(await screen.findByRole('heading', { name: 'Relatório de glicemia' })).toBeInTheDocument();
  expect(screen.getAllByText('30 de novembro – 29 de dezembro de 2026').length).toBeGreaterThan(0);

  await user.click(screen.getByRole('button', { name: 'Apagar' }));
  await user.click(screen.getByRole('button', { name: 'Sim, apagar' }));
  await waitFor(() => expect(router.state.location.pathname).toBe(HISTORY));
});

test('a report that does not exist says so, with the way back', async () => {
  await openAs('manuel', `${HISTORY}/nada`);
  expect(await screen.findByRole('heading', { name: 'Este relatório não existe', level: 1 })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Histórico', current: false })).toHaveAttribute('href', HISTORY);
});
