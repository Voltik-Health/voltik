// The three pages inside the portal, with the demo API behind them. What each view
// does with the answers is in telemedicine.test.tsx.
import { cleanup, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, expect, test, vi } from 'vitest';

import { change } from '../../demo/db';
import { manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();
beforeEach(() => vi.setSystemTime('2026-12-30T15:00:00Z')); // a Wednesday

const user = userEvent.setup();
const press = async (name: string | RegExp) => user.click(await screen.findByRole('button', { name }));

test('"Médico" shows the next consultation, who follows the person and the notes of the past ones', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/medico');
  const next = within(screen.getByRole('region', { name: 'Próxima consulta' }));
  expect(next.getByText('amanhã, às 10:00')).toBeInTheDocument();
  expect(next.getByText('Ana Ribeiro')).toBeInTheDocument();
  expect(within(screen.getByRole('region', { name: 'Quem o acompanha' })).getAllByRole('listitem')).toHaveLength(1);
  expect(within(screen.getByRole('region', { name: 'Consultas anteriores' })).getAllByText('Notas do médico')).toHaveLength(2);
  expect(await axeViolations(container)).toEqual([]);
});

test('without a doctor, it says how to invite one', async () => {
  change((db) => (db.assignments = db.assignments.filter((a) => a.patient_id !== manuel.id)));
  await openAs('manuel', '/portal/paciente/medico');
  expect(screen.getByRole('link', { name: 'Convidar um profissional' })).toHaveAttribute('href', '/portal/paciente/perfil/equipa');
});

test('what Manuel books is in the agenda of Ana', async () => {
  await openAs('manuel', '/portal/paciente/medico');
  await press('Marcar outra consulta');
  await press('sexta-feira, 1 de janeiro');
  await press('11:00');
  await press('Confirmar consulta');
  expect(await screen.findByText(/^sexta-feira, 1 de janeiro às 11:00$/)).toBeInTheDocument();
  cleanup();

  await openAs('ana', '/portal/clinico/consultas');
  expect(document.title).toBe('Consultas | Voltik');
  await press('sexta-feira, 1 de janeiro');
  expect(await screen.findByRole('button', { name: /^11:00 Manuel Sousa/ })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /^09:30 Sofia Martins/ })).toBeInTheDocument();
});

test('a message goes from one to the other', async () => {
  await openAs('ana', '/portal/clinico/mensagens');
  await press(/^Manuel Sousa/);
  await user.type(await screen.findByLabelText('Escrever mensagem'), 'Até amanhã, Manuel.');
  await press('Enviar');
  expect(await within(screen.getByRole('log')).findByText('Até amanhã, Manuel.')).toBeInTheDocument();
  cleanup();

  await openAs('manuel', '/portal/paciente/medico');
  await press(/^Mensagens 2 por ler/);
  expect(await within(await screen.findByRole('log')).findByText('Até amanhã, Manuel.')).toBeInTheDocument();
});
