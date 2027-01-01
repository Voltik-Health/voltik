import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { expect, test } from 'vitest';

import { change, newDevice, readDb } from '../../demo/db';
import { manuel } from '../../demo/people';
import { SIMULATOR } from '../../lib/glucose';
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

test('a Dexcom account is late and not lost, and has no app to connect', async () => {
  change((db) => {
    db.devices = [newDevice(manuel.id, 'cgm_sensor', 'Dexcom', { connected_account: 'dexcom' })];
    db.sensors = {};
  });
  const { container } = await openAs('manuel', PAGE);
  const sensor = screen.getByRole('region', { name: 'Sensor de glicemia' });
  expect(sensor).toHaveTextContent('Conta ligada');
  expect(sensor).toHaveTextContent('cerca de 3 horas depois');
  expect(sensor).not.toHaveTextContent('Aproxime o telemóvel');
  expect(within(sensor).queryByRole('button', { name: 'Ligar a app do telemóvel' })).not.toBeInTheDocument();
  expect(await axeViolations(container)).toEqual([]);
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

test('connects a real sensor, and gives what the app on the phone needs', async () => {
  const { container } = await openAs('manuel', PAGE);
  await user.click(screen.getByRole('button', { name: 'Trocar de sensor' }));
  const dialog = () => within(screen.getByRole('dialog'));
  expect(dialog().getByText(/não são dispositivos médicos certificados/)).toBeInTheDocument();

  // Without a name nothing is sent.
  await user.click(dialog().getByRole('button', { name: 'Ligar sensor' }));
  expect(dialog().getByLabelText('Marca e modelo do sensor')).toHaveFocus();
  expect(dialog().getByText('Escreva a marca e o modelo.')).toBeInTheDocument();

  await user.type(dialog().getByLabelText('Marca e modelo do sensor'), 'FreeStyle Libre 3');
  await user.click(dialog().getByRole('button', { name: 'Ligar sensor' }));
  expect(await screen.findByRole('dialog', { name: 'Ligar a app do telemóvel' })).toBeInTheDocument();
  expect(readDb().devices.filter((d) => d.device_type === 'cgm_sensor').map((d) => [d.brand_model, d.connection_status])).toEqual([
    ['Voltik CGM simulator', 'replaced'],
    ['FreeStyle Libre 3', 'warming_up'],
  ]);

  await user.click(dialog().getByRole('button', { name: 'Criar endereço e segredo' }));
  expect(await dialog().findByText(/\/v1\/nightscout$/)).toBeInTheDocument();
  await user.click(dialog().getByRole('button', { name: 'Copiar segredo' }));
  expect(await navigator.clipboard.readText()).toBe('demo-only-this-is-not-a-real-secret');
  expect(await axeViolations(container)).toEqual([]);

  // Closed too soon? The same steps are on the page until the first reading arrives.
  await user.click(dialog().getByRole('button', { name: 'Fechar' }));
  const sensor = screen.getByRole('region', { name: 'Sensor de glicemia' });
  expect(sensor).toHaveTextContent('A aquecer');
  expect(sensor).not.toHaveTextContent('Última leitura'); // that one was of the old sensor
  await user.click(screen.getByRole('button', { name: 'Ligar a app do telemóvel' }));
  expect(dialog().getByRole('button', { name: 'Criar endereço e segredo' })).toBeInTheDocument();
});

test('a sensor that was changed for another does not come back when that one is taken out', async () => {
  change((db) => {
    db.devices.find((d) => d.brand_model === SIMULATOR)!.connection_status = 'replaced';
    db.devices.push(newDevice(manuel.id, 'cgm_sensor', 'Dexcom ONE+'));
  });
  await openAs('manuel', PAGE);
  const sensor = within(screen.getByRole('region', { name: 'Sensor de glicemia' }));
  expect(sensor.getByText('Dexcom ONE+')).toBeInTheDocument();
  await user.click(sensor.getByRole('button', { name: 'Desligar' }));
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Sim, desligar' }));
  await user.click(await screen.findByRole('button', { name: 'Ligar um sensor simulado' }));
  expect(await screen.findByText('Sensor simulado ligado')).toBeInTheDocument();
});
