import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { readDb } from '../../demo/db';
import { ACCOUNTS } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

const user = userEvent.setup();
const at = (view: { router: { state: { location: { pathname: string } } } }) => view.router.state.location.pathname;

test('an account without a profile chooses how to use Voltik', async () => {
  const view = await openAs('nova', '/portal');
  await waitFor(() => expect(at(view)).toBe('/portal/comecar'));
  expect(screen.getAllByRole('listitem')).toHaveLength(3);
  expect(await axeViolations(view.container)).toEqual([]);
  await user.click(screen.getByRole('link', { name: /Tenho diabetes/ }));
  expect(await screen.findByLabelText('Data de nascimento')).toBeInTheDocument();
});

test('creates the patient profile, with the consents and the company code', async () => {
  const view = await openAs('nova', '/portal/comecar/paciente');
  await user.type(screen.getByLabelText('Data de nascimento'), '1990-05-20');
  await user.click(screen.getByRole('radio', { name: 'Tipo 1' }));
  await user.selectOptions(screen.getByLabelText('Tratamento (opcional)'), 'Bomba de insulina');
  await user.type(screen.getByLabelText('Código da empresa (opcional)'), 'mvale-7q4k');
  await user.click(screen.getByRole('checkbox', { name: /Aceito os termos/ }));
  await user.click(screen.getByRole('checkbox', { name: /Autorizo o tratamento/ }));
  await user.click(screen.getByRole('button', { name: 'Criar perfil' }));

  await waitFor(() => expect(at(view)).toBe('/portal/paciente'));
  expect(screen.getByText('Perfil criado')).toBeInTheDocument();
  const db = readDb();
  const created = Object.values(db.patients).find((p) => p.birth_date === '1990-05-20')!;
  expect(created).toMatchObject({ diabetes_type: 'type_1', current_therapy: 'insulin_pump', target_min_mg_dl: 70, target_max_mg_dl: 180, critical_low_mg_dl: 55 });
  expect(db.consents[ACCOUNTS.nova.id]?.map((c) => c.consent_type)).toEqual(['terms_of_service', 'health_data_processing']);
  expect(db.licenses[created.id]?.source).toBe('company');
});

test('says what is missing, and puts the focus on the first field that is wrong', async () => {
  const { container } = await openAs('nova', '/portal/comecar/paciente');
  await user.clear(screen.getByLabelText('Baixo, abaixo de'));
  await user.type(screen.getByLabelText('Baixo, abaixo de'), '40');
  await user.click(screen.getByRole('button', { name: 'Criar perfil' }));

  expect(screen.getByLabelText('Data de nascimento')).toHaveFocus();
  expect(screen.getByLabelText('Data de nascimento')).toHaveAccessibleDescription(/Escreva a sua data de nascimento/);
  expect(screen.getByText('Escolha o tipo de diabetes.')).toBeInTheDocument();
  expect(screen.getByLabelText('Baixo, abaixo de')).toHaveAccessibleDescription('Escreva um número inteiro de 60 a 225.');
  expect(screen.getAllByText('É preciso para criar o perfil.')).toHaveLength(2);
  expect(await axeViolations(container)).toEqual([]);
});

test('a wrong company code does not lose the profile', async () => {
  const view = await openAs('nova', '/portal/comecar/paciente');
  await user.type(screen.getByLabelText('Data de nascimento'), '1990-05-20');
  await user.click(screen.getByRole('radio', { name: 'Tipo 2' }));
  await user.type(screen.getByLabelText('Código da empresa (opcional)'), 'ERRADO');
  await user.click(screen.getByRole('checkbox', { name: /Aceito os termos/ }));
  await user.click(screen.getByRole('checkbox', { name: /Autorizo o tratamento/ }));
  await user.click(screen.getByRole('button', { name: 'Criar perfil' }));
  await waitFor(() => expect(at(view)).toBe('/portal/paciente'));
  expect(screen.getByText(/O perfil foi criado, mas o código não ficou ativo\. Este código não existe\./)).toBeInTheDocument();
});

test('a professional profile waits for the Voltik team', async () => {
  await openAs('nova', '/portal/comecar/profissional');
  expect(screen.getByRole('link', { name: 'Escrever à equipa Voltik' })).toHaveAttribute('href', expect.stringMatching(/^mailto:.*subject=Ativar/));
  await user.click(screen.getByRole('button', { name: 'Verificar se já está ativo' }));
  expect(await screen.findByText(/O perfil ainda não está ativo/)).toBeInTheDocument();
});

test('signs out from the first steps', async () => {
  const view = await openAs('nova', '/portal/comecar');
  await user.click(screen.getByRole('button', { name: 'Sair' }));
  await waitFor(() => expect(at(view)).toBe('/'));
  expect(localStorage.getItem('voltik-session')).toBeNull();
});
