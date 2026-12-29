import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { expect, test } from 'vitest';

import { change, readDb } from '../../demo/db';
import { axeViolations } from '../../test/axe';
import { openAs, startDemoApi } from '../../test/portal';

const server = startDemoApi();
const user = userEvent.setup();
const PAGE = '/portal/paciente/perfil/dispositivos';

test('shows how the sensor is, when to change it and what else sends data', async () => {
  const { container } = await openAs('manuel', PAGE);
  const sensor = screen.getByRole('region', { name: 'Sensor de glicemia' });
  expect(sensor).toHaveTextContent('Sensor simulado');
  expect(sensor).toHaveTextContent('Ligado');
  expect(sensor).toHaveTextContent(/Última leitura (agora|há [1-5] min)/);
  expect(sensor).toHaveTextContent('Faltam 9 dias para o trocar');

  const others = within(screen.getByRole('region', { name: 'Outros dispositivos' }));
  const watch = others.getByRole('listitem');
  expect(watch).toHaveTextContent('Samsung Galaxy Watch7');
  expect(watch).toHaveTextContent('Relógio, bateria 64 %');
  expect(watch).toHaveTextContent(/Último envio há [23] min/);
  expect(await axeViolations(container)).toEqual([]);
});

test('disconnects a watch only after a yes, and says that the history stays', async () => {
  await openAs('manuel', PAGE);
  await user.click(await screen.findByRole('button', { name: 'Desligar Samsung Galaxy Watch7' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Desligar Samsung Galaxy Watch7?' }));
  expect(dialog.getByText(/O que já foi enviado continua no seu histórico/)).toBeInTheDocument();
  await user.click(dialog.getByRole('button', { name: 'Sim, desligar' }));

  expect(await screen.findByText('Samsung Galaxy Watch7: desligado')).toBeInTheDocument();
  expect(readDb().devices.some((d) => d.device_type === 'smartwatch')).toBe(false);
});

test('connects a simulated sensor, which starts sending values', async () => {
  change((db) => {
    db.devices = [];
    db.sensors = {};
  });
  await openAs('manuel', PAGE);
  expect(screen.getByText('Ainda não há um sensor ligado')).toBeInTheDocument();
  await user.click(await screen.findByRole('button', { name: 'Ligar um sensor simulado' }));

  expect(await screen.findByText('Sensor simulado ligado')).toBeInTheDocument();
  expect(await screen.findByText(/Última leitura/)).toBeInTheDocument();
  expect(screen.getByText('Ligado')).toBeInTheDocument();
});

test('has no simulated sensor in production', async () => {
  change((db) => {
    db.devices = [];
  });
  server.use(http.get('*/v1/health', () => HttpResponse.json({ status: 'ok', environment: 'production', version: '1' })));
  await openAs('manuel', PAGE);
  expect(screen.getByText('Ainda não há um sensor ligado')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Ligar um sensor simulado' })).not.toBeInTheDocument();
});
