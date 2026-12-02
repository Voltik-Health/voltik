import { afterEach, describe, expect, it, vi } from 'vitest';

import { applyLocale, currentLocale, LOCALE_STORAGE_KEY, subscribeLocale } from './locale';

afterEach(() => {
  vi.restoreAllMocks();
});

describe('locale', () => {
  it('is Portuguese unless <html lang> says English', () => {
    document.documentElement.lang = '';
    expect(currentLocale()).toBe('pt');
    document.documentElement.lang = 'pt-PT';
    expect(currentLocale()).toBe('pt');
    document.documentElement.lang = 'en';
    expect(currentLocale()).toBe('en');
    document.documentElement.lang = 'EN-GB';
    expect(currentLocale()).toBe('en');
  });

  it('applies a language to <html lang>, remembers it and tells subscribers', () => {
    const onChange = vi.fn();
    const unsubscribe = subscribeLocale(onChange);

    applyLocale('en');
    expect(document.documentElement.lang).toBe('en');
    expect(window.localStorage.getItem(LOCALE_STORAGE_KEY)).toBe('en');
    expect(onChange).toHaveBeenCalledTimes(1);

    applyLocale('pt');
    expect(document.documentElement.lang).toBe('pt-PT');
    expect(window.localStorage.getItem(LOCALE_STORAGE_KEY)).toBe('pt');
    expect(onChange).toHaveBeenCalledTimes(2);

    unsubscribe();
    applyLocale('en');
    expect(onChange).toHaveBeenCalledTimes(2);
  });

  it('still switches when the browser blocks storage', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    expect(() => applyLocale('en')).not.toThrow();
    expect(currentLocale()).toBe('en');
  });
});
