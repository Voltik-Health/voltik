import { useSyncExternalStore } from 'react';

import { MoonIcon, SunIcon } from '../../components/icons';
import { useCopy, type Localized } from '../i18n/useLocale';
import { applyTheme, currentTheme, subscribeTheme } from './theme';

const copy: Localized<{ toDark: string; toLight: string }> = {
  pt: { toDark: 'Mudar para o tema escuro', toLight: 'Mudar para o tema claro' },
  en: { toDark: 'Switch to dark theme', toLight: 'Switch to light theme' },
};

export function ThemeToggle() {
  const theme = useSyncExternalStore(subscribeTheme, currentTheme, () => 'light' as const);
  const t = useCopy(copy);
  const next = theme === 'dark' ? 'light' : 'dark';

  return (
    <button
      type="button"
      className="icon-button"
      aria-label={next === 'dark' ? t.toDark : t.toLight}
      onClick={() => applyTheme(next)}
    >
      {theme === 'dark' ? <SunIcon /> : <MoonIcon />}
    </button>
  );
}
