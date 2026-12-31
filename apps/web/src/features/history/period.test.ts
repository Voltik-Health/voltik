import { describe, expect, test } from 'vitest';

import { before, compare, datesProblem, daysOf, periodFrom } from './period';

const TODAY = '2026-12-29';
const of = (address: string) => periodFrom(new URLSearchParams(address), TODAY);

describe('the period in the address', () => {
  test('is the last seven days when it says nothing', () => {
    expect(of('')).toEqual({ id: 'semana', from: '2026-12-23', to: TODAY });
    expect(daysOf(of('periodo=mes'))).toBe(30);
  });

  test('is one day, never one that has not come', () => {
    expect(of('periodo=dia&dia=2026-12-01')).toEqual({ id: 'dia', from: '2026-12-01', to: '2026-12-01' });
    expect(of('periodo=dia&dia=2027-01-05').from).toBe(TODAY);
    expect(of('periodo=dia&dia=ontem').from).toBe(TODAY);
  });

  test('is any two days, if they make sense', () => {
    expect(of('periodo=datas&de=2026-11-01&ate=2026-11-15')).toMatchObject({ from: '2026-11-01', to: '2026-11-15' });
    expect(daysOf(of('periodo=datas&de=2026-11-15&ate=2026-11-01'))).toBe(14);
  });
});

test('says what is wrong with two days', () => {
  expect(datesProblem('', TODAY, TODAY)).toBe('missing');
  expect(datesProblem('2026-12-20', '2026-12-10', TODAY)).toBe('order');
  expect(datesProblem('2026-12-20', '2026-12-30', TODAY)).toBe('future');
  expect(datesProblem('2026-10-01', '2026-12-29', TODAY)).toBeNull(); // 90 days
  expect(datesProblem('2026-09-30', '2026-12-29', TODAY)).toBe('long');
});

test('compares with as many days right before', () => {
  expect(before({ id: 'semana', from: '2026-12-23', to: '2026-12-29' })).toEqual({ from: '2026-12-16', to: '2026-12-22' });
  expect([compare(80, 78), compare(79, 78), compare(70, 72), compare(80, null)]).toEqual(['better', 'same', 'worse', null]);
});
