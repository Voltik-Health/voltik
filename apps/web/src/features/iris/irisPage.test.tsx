import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, test } from 'vitest';

import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

startDemoApi();

test('Iris answers inside the portal', async () => {
  const { container } = await openAs('manuel', '/portal/paciente/iris');
  expect(screen.getByRole('heading', { level: 1, name: 'Iris' })).toBeInTheDocument();
  await userEvent.click(await screen.findByRole('button', { name: 'Como correu a semana?' }));
  expect(await screen.findByText('Esta resposta ajudou?')).toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
});
