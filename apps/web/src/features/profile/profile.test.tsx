import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { readDb } from '../../demo/db';
import { ACCOUNTS, manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

const user = userEvent.setup();
const patient = () => readDb().patients[manuel.id]!;

async function retype(label: string, text: string) {
  await user.clear(screen.getByLabelText(label));
  if (text) await user.type(screen.getByLabelText(label), text);
}

test('the profile says how everything is now', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/perfil');
  expect(await screen.findByRole('link', { name: /Dados pessoais.*Tipo 1, Injeções de insulina/ })).toHaveAttribute('href', '/portal/paciente/perfil/dados');
  expect(await screen.findByRole('link', { name: /Limites.*70 a 180 mg\/dL/ })).toBeInTheDocument();
  expect(await screen.findByRole('link', { name: /Quem vê os meus dados.*3 pessoas/ })).toBeInTheDocument();
  expect(await screen.findByRole('link', { name: /Contactos de emergência.*Inês Sousa, Pedro Sousa/ })).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});

test('changes the name and the phone, also in the menu', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/perfil/dados');
  expect(await axeViolations(container)).toEqual([]);
  await retype('Nome', '  Manuel  António Sousa ');
  await retype('Telefone (opcional)', '+34 612 345 678');
  await user.click(screen.getByRole('button', { name: 'Guardar conta' }));
  expect(await screen.findByText('Conta guardada')).toBeInTheDocument();
  expect(readDb().accounts[ACCOUNTS.manuel.id]).toMatchObject({ full_name: 'Manuel António Sousa', phone: '+34612345678' });
  expect(within(screen.getByRole('navigation', { name: 'Portal' })).getByText('Manuel António Sousa')).toBeInTheDocument();
});

test('a phone that cannot be right is explained and not sent', async () => {
  await openAs('manuel', '/portal/paciente/perfil/dados');
  await retype('Telefone (opcional)', '912 345 67');
  await user.click(screen.getByRole('button', { name: 'Guardar conta' }));
  expect(screen.getByLabelText('Telefone (opcional)')).toHaveFocus();
  expect(screen.getByLabelText('Telefone (opcional)')).toHaveAccessibleDescription(/^Faltam números/);
  expect(readDb().accounts[ACCOUNTS.manuel.id]!.phone).toBe('+351912345678');
});

test('changes what the profile says about the person', async () => {
  await openAs('manuel', '/portal/paciente/perfil/dados');
  await user.selectOptions(screen.getByLabelText('Tratamento'), 'Bomba de insulina');
  await retype('Peso', '81,25');
  await retype('Altura', '1,75');
  await retype('Profissão', '');
  await user.click(screen.getByRole('button', { name: 'Guardar dados' }));
  expect(await screen.findByText('Dados guardados')).toBeInTheDocument();
  expect(patient()).toMatchObject({ current_therapy: 'insulin_pump', weight_kg: 81.25, height_cm: 175, occupation: null, diabetes_type: 'type_1' });
});

test('changes the limits, which have to make sense', async () => {
  const view = await openAs('manuel', '/portal/paciente/perfil/limites');
  await retype('Alto, acima de', '80');
  await user.click(screen.getByRole('button', { name: 'Guardar limites' }));
  expect(screen.getByLabelText('Alto, acima de')).toHaveAccessibleDescription('Escreva um número inteiro de 90 a 245.');

  await retype('Alto, acima de', '160');
  await user.click(screen.getByRole('button', { name: 'Guardar limites' }));
  await waitFor(() => expect(view.router.state.location.pathname).toBe('/portal/paciente/perfil'));
  expect(patient()).toMatchObject({ target_min_mg_dl: 70, target_max_mg_dl: 160 });
});

test('a company code changes the plan', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/perfil/subscricao');
  expect(await axeViolations(container)).toEqual([]);
  await user.type(screen.getByLabelText('Código da empresa'), 'OUTRO');
  await user.click(screen.getByRole('button', { name: 'Usar código' }));
  expect(await screen.findByText('Este código não existe. Confirme-o com a sua empresa.')).toBeInTheDocument();
  await retype('Código da empresa', 'mvale-7q4k');
  await user.click(screen.getByRole('button', { name: 'Usar código' }));
  expect(await screen.findByText('Oferecido por Metalúrgica do Vale')).toBeInTheDocument();
  expect(screen.queryByLabelText('Código da empresa')).not.toBeInTheDocument();
});

test('deleting the account asks first, and then signs out', async () => {
  const view = await openAs('manuel', '/portal/paciente/perfil');
  await user.click(screen.getByRole('button', { name: 'Apagar conta' }));
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Sim, apagar a conta' }));
  await waitFor(() => expect(view.router.state.location.pathname).toBe('/'));
  expect(readDb().accounts[ACCOUNTS.manuel.id]).toBeUndefined();
  expect(localStorage.getItem('voltik-session')).toBeNull();
});
