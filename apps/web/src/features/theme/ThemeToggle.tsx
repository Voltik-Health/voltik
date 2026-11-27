import { useSyncExternalStore } from 'react';

import { MoonIcon, SunIcon } from '../../components/icons';
import { applyTheme, currentTheme, subscribeTheme } from './theme';

export function ThemeToggle() {
  const theme = useSyncExternalStore(subscribeTheme, currentTheme, () => 'light' as const);
  const next = theme === 'dark' ? 'light' : 'dark';

  return (
    <button
      type="button"
      className="icon-button"
      aria-label={next === 'dark' ? 'Mudar para o tema escuro' : 'Mudar para o tema claro'}
      onClick={() => applyTheme(next)}
    >
      {theme === 'dark' ? <SunIcon /> : <MoonIcon />}
    </button>
  );
}
