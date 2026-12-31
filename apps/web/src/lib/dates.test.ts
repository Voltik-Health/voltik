import { describe, expect, test } from 'vitest';

import { addDays, agoText, clockOf, dayName, dayOf, daysBetween, daysToInstants, durationText, HOUR, instantOf, MINUTE, mondayOf, periodText, shortDayText, startOf } from './dates';
import { num, parseNumber } from './numbers';

describe('days are those of Portugal', () => {
  test('in summer, half past eleven at night in UTC is already the next day', () => {
    expect(dayOf('2026-07-10T23:30:00Z')).toBe('2026-07-11');
    expect(dayOf('2026-12-10T23:30:00Z')).toBe('2026-12-10');
  });

  test('a day starts at midnight in Portugal, in winter and in summer', () => {
    expect(startOf('2026-12-29').toISOString()).toBe('2026-12-29T00:00:00.000Z');
    expect(startOf('2026-07-10').toISOString()).toBe('2026-07-09T23:00:00.000Z');
  });

  test('the day the clocks go back has 25 hours', () => {
    const { from, to } = daysToInstants('2026-10-25', '2026-10-25');
    expect((Date.parse(to) - Date.parse(from)) / HOUR).toBe(25);
  });

  test('an hour of a day goes to UTC and back', () => {
    expect(instantOf('2026-07-10', '08:05').toISOString()).toBe('2026-07-10T07:05:00.000Z');
    expect(clockOf(instantOf('2026-12-29', '22:10'))).toBe('22:10');
  });

  test('counting days crosses months and years', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(daysBetween('2026-10-20', '2026-11-03')).toBe(14);
  });

  test('a week starts on Monday, also the one of a Sunday', () => {
    expect(mondayOf('2026-12-28')).toBe('2026-12-28');
    expect(mondayOf('2027-01-03')).toBe('2026-12-28');
  });
});

describe('what people read', () => {
  const now = Date.parse('2026-12-29T12:00:00Z');

  test('names of days', () => {
    expect(dayName('2026-12-29', 'pt', '2026-12-29')).toBe('Hoje');
    expect(dayName('2026-12-28', 'en', '2026-12-29')).toBe('Yesterday');
    expect(dayName('2026-12-20', 'pt', '2026-12-29')).toBe('20 dez');
    expect(shortDayText('2026-09-05', 'en')).toBe('5 Sept');
  });

  test('how long ago', () => {
    expect(agoText(now - 20_000, now, 'pt')).toBe('agora');
    expect(agoText(now - 4 * MINUTE, now, 'pt')).toBe('há 4 min');
    expect(agoText(now - 26 * HOUR, now, 'en')).toBe('1 day ago');
  });

  test('periods and durations', () => {
    expect(periodText('2026-12-15', '2026-12-28', 'pt')).toMatch(/15.*28 de dezembro de 2026/);
    expect(durationText(150)).toBe('2 h 30 min');
    expect(durationText(45)).toBe('45 min');
  });

  test('numbers are written and read with a comma or a point', () => {
    expect(num(1.5, 'pt')).toBe('1,5');
    expect(num(1.5, 'en')).toBe('1.5');
    expect(parseNumber(' 72,5 ')).toBe(72.5);
    expect(parseNumber('')).toBeNull();
    expect(parseNumber('abc')).toBeNull();
  });
});
