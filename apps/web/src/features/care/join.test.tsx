import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { change } from '../../demo/db';
import { DEMO_CODES, manuel, teresa } from '../../demo/people';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

const user = userEvent.setup();
const code = () => screen.getByLabelText('Escreva o código que a pessoa lhe enviou');
const join = () => user.click(screen.getByRole('button', { name: 'Acompanhar' }));

test('with a code, someone new follows the person who sent it', async () => {
  const view = await openAs('nova', '/portal/convite');
  expect(await axeViolations(view.container)).toEqual([]);
  await user.type(code(), 'k7mq 2xrp'); // as people write it
  await join();
  await waitFor(() => expect(view.router.state.location.pathname).toBe(`/portal/cuidador/pessoas/${teresa.id}`));
  expect(screen.getByText('Já está a acompanhar Teresa Lopes')).toBeInTheDocument();
});

test('a code that cannot be right is not sent, and a wrong one is explained', async () => {
  await openAs('nova', '/portal/convite');
  await user.type(code(), 'K7MQ');
  await join();
  expect(code()).toHaveAccessibleDescription(/^O código tem 8 letras e números\./);
  await user.type(code(), '9999');
  await join();
  expect(await screen.findByText(/^Este código não funciona/)).toBeInTheDocument();
});

test('nobody follows themselves', async () => {
  change((db) => db.invites.forEach((invite) => (invite.patient_id = manuel.id)));
  await openAs('manuel', '/portal/convite');
  await user.type(code(), DEMO_CODES.invite);
  await join();
  expect(await screen.findByText(/^Este código é seu/)).toBeInTheDocument();
});
