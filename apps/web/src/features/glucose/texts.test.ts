import { expect, test } from 'vitest';

import { alertName, glucoseTexts } from './texts';

test('the alert about a Dexcom account does not blame the sensor', () => {
  const account = { alert_type: 'sensor_disconnected', message: 'A Dexcom deixou de dar as leituras à Voltik.' } as const;
  expect(alertName(glucoseTexts.pt, account)).toBe('Conta Dexcom desligada');
  expect(alertName(glucoseTexts.en, account)).toBe('Dexcom account disconnected');
  expect(alertName(glucoseTexts.pt, { ...account, message: 'O sensor não envia leituras.' })).toBe('Sensor sem ligação');
});
