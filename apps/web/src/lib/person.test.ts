// The cases of the Android app (PersonalEditTest.kt).
import { describe, expect, test } from 'vitest';

import { decimalText, parseHeight, parsePhone, parseWeight, phoneText } from './person';

describe('phone', () => {
  test.each(['912 345 678', '912345678', '+351 912 345 678', '00351912345678', '351 912-345-678', '(912) 345.678'])('%s is the same number', (typed) => {
    expect(parsePhone(typed)).toEqual({ number: '+351912345678' });
  });

  test('other numbers of Portugal and of other countries', () => {
    expect(parsePhone('213 456 789')).toEqual({ number: '+351213456789' });
    expect(parsePhone('+34 612 345 678')).toEqual({ number: '+34612345678' });
    expect(parsePhone('0055 11 98765-4321')).toEqual({ number: '+5511987654321' });
  });

  test.each([
    ['912 345 67', 'short'],
    ['+351 91234567', 'short'],
    ['912 345 6789', 'long'],
    ['612 345 678', 'unknown'], // of Spain, without its code
    ['91234a678', 'unknown'],
    ['+0123456789', 'unknown'],
  ])('%s is wrong: %s', (typed, problem) => {
    expect(parsePhone(typed)).toEqual({ problem });
  });

  test('is shown as it is written in Portugal', () => {
    expect(phoneText('+351912345678')).toBe('912 345 678');
    expect(phoneText('+34612345678')).toBe('+34612345678');
  });
});

test('weight', () => {
  expect(parseWeight('72,5')).toBe(72.5);
  expect(parseWeight('72.5')).toBe(72.5);
  for (const wrong of ['', '1', '501', '7,2,5', ',', '72,555', 'abc']) expect(parseWeight(wrong), wrong).toBeNull();
  expect(decimalText(72.45, 'pt')).toBe('72,45');
  expect(decimalText(72.45, 'en')).toBe('72.45');
  expect(decimalText(null, 'pt')).toBe('');
});

test('height, in centimetres or in metres', () => {
  expect(parseHeight('172')).toBe(172);
  expect(parseHeight('1,72')).toBe(172);
  for (const wrong of ['', '29', '261', '172,5']) expect(parseHeight(wrong), wrong).toBeNull();
});
