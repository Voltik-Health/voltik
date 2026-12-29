import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { readDb } from '../../demo/db';
import { manuel } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';
import { codeText, relationOptions, relationText } from './texts';

startDemoApi();

const user = userEvent.setup();
const TEAM = '/portal/paciente/perfil/equipa';
const CONTACTS = '/portal/paciente/perfil/emergencia';
const dialog = () => within(screen.getAllByRole('dialog').at(-1)!);
const row = (text: string) => within(screen.getByText(text, { selector: 'strong' }).closest('li')!);
const press = (name: string | RegExp) => user.click(dialog().getByRole('button', { name }));

test('shows in words what each person sees', async () => {
  const { container } = await openAs('manuel', TEAM);
  expect(row('Inês Sousa').getByText('Vê os valores, os alertas, o diário e os relatórios.')).toBeInTheDocument();
  expect(row('Pedro Sousa').getByText('Só recebe alertas. Não vê os valores.')).toBeInTheDocument();
  expect(row('Ana Ribeiro').getByText('Endocrinologia, Clínica do Vale')).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});

test('changes what a relative can see', async () => {
  await openAs('manuel', TEAM);
  await user.click(screen.getByRole('button', { name: 'Mudar Pedro Sousa' }));
  await user.click(dialog().getByRole('radio', { name: /Alertas e valores/ }));
  await press('Guardar');
  expect(await screen.findByText('Alterações guardadas')).toBeInTheDocument();
  expect(await row('Pedro Sousa').findByText('Vê os alertas e os valores. Não vê o diário.')).toBeInTheDocument();
});

test('takes the access away, after asking', async () => {
  await openAs('manuel', TEAM);
  await user.click(screen.getByRole('button', { name: 'Mudar Pedro Sousa' }));
  await press('Tirar o acesso');
  await user.type(dialog().getByLabelText('Motivo (opcional)'), 'Já não vive comigo');
  await press('Sim, tirar o acesso');
  expect(await screen.findByText('Pedro Sousa já não vê os seus dados')).toBeInTheDocument();
  await waitFor(() => expect(screen.queryByText('Pedro Sousa')).not.toBeInTheDocument());
  expect(readDb().links.find((l) => l.full_name === 'Pedro Sousa')).toMatchObject({ status: 'revoked', revocation_reason: 'Já não vive comigo' });
});

test('invites a relative, gets a code that can be sent, and cancels it', async () => {
  const { container } = await openAs('manuel', TEAM);
  await user.click(screen.getByRole('button', { name: 'Convidar alguém' }));
  await user.selectOptions(dialog().getByLabelText('O que é seu? (opcional)'), 'Vizinho/a');
  await user.click(dialog().getByRole('radio', { name: /Só alertas/ }));
  expect(await axeViolations(container)).toEqual([]);
  await press('Criar código');

  expect(await dialog().findByText(/^Só funciona uma vez, até/)).toBeInTheDocument();
  const invite = readDb().invites.find((i) => i.patient_id === manuel.id)!;
  expect(invite).toMatchObject({ invite_type: 'caregiver', permission_level: 'alerts_only', relationship: 'Vizinho/a' });
  await press('Copiar mensagem');
  expect(await navigator.clipboard.readText()).toContain(codeText(invite.code));
  await press('Fechar');

  await user.click(await screen.findByRole('button', { name: `Cancelar ${codeText(invite.code)}` }));
  await press('Sim, cancelar o convite');
  await waitFor(() => expect(readDb().invites.some((i) => i.patient_id === manuel.id)).toBe(false));
});

test('an invitation for a professional has no level, because they see everything', async () => {
  await openAs('manuel', TEAM);
  await user.click(screen.getByRole('button', { name: 'Convidar alguém' }));
  await user.click(dialog().getByRole('radio', { name: /Profissional de saúde/ }));
  expect(dialog().queryByRole('radio', { name: /Só alertas/ })).not.toBeInTheDocument();
  await press('Criar código');
  await dialog().findByText(/^Só funciona uma vez, até/);
  expect(readDb().invites.find((i) => i.patient_id === manuel.id)).toMatchObject({ invite_type: 'health_professional', permission_level: null });
});

test('adds an emergency contact, with the number as the API keeps it', async () => {
  const { container } = await openAs('manuel', CONTACTS);
  expect(await axeViolations(container)).toEqual([]);
  await user.click(screen.getByRole('button', { name: 'Juntar contacto' }));
  await user.type(dialog().getByLabelText('Nome'), 'Rosa Lima');
  await press('Guardar contacto');
  expect(dialog().getByLabelText('Telefone')).toHaveAccessibleDescription(/^Faltam números/);

  await user.type(dialog().getByLabelText('Telefone'), '912 000 001');
  await press('Guardar contacto');
  expect(await dialog().findByText('Já tem um contacto com este número.')).toBeInTheDocument();

  await user.clear(dialog().getByLabelText('Telefone'));
  await user.type(dialog().getByLabelText('Telefone'), '913 555 777');
  await press('Guardar contacto');
  expect(await screen.findByText('Contacto guardado: Rosa Lima')).toBeInTheDocument();
  expect(readDb().contacts.find((c) => c.full_name === 'Rosa Lima')).toMatchObject({ phone: '+351913555777', notify_by_sms: true, call_priority: 3 });
});

test('puts a contact first, changes it and takes it out', async () => {
  await openAs('manuel', CONTACTS);
  await user.click(screen.getByRole('button', { name: 'Pôr primeiro Pedro Sousa' }));
  await waitFor(() => expect(within(screen.getByRole('main')).getAllByRole('listitem')[0]).toHaveTextContent('Pedro Sousa'));

  await user.click(screen.getByRole('button', { name: 'Mudar Pedro Sousa' }));
  await user.click(dialog().getByRole('checkbox'));
  expect(dialog().getByText(/^Ao guardar, esta pessoa recebe uma mensagem/)).toBeInTheDocument();
  await press('Guardar contacto');
  await waitFor(() => expect(row('Pedro Sousa').queryByText('Só para ligar, sem mensagens')).not.toBeInTheDocument());

  await user.click(screen.getByRole('button', { name: 'Tirar Inês Sousa' }));
  await press('Sim, tirar');
  await waitFor(() => expect(screen.queryByText('Inês Sousa')).not.toBeInTheDocument());
  expect(readDb().contacts.map((c) => [c.full_name, c.call_priority])).toEqual([['Pedro Sousa', 1]]);
});

test('relations are saved in one language and shown in the one of the page', () => {
  expect(relationText('Filha', 'en')).toBe('Daughter');
  expect(relationText('Padrinho', 'en')).toBe('Padrinho');
  expect(relationOptions('en', 'Filha')[0]).toEqual({ value: 'Filha', label: 'Daughter' });
  expect(relationOptions('en', 'Vizinho/a').map((o) => o.value)).toHaveLength(6);
});
