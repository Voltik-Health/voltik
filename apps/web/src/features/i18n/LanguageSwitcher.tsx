import { useCallback, useId, useRef, useState } from 'react';

import { CheckIcon, ChevronDownIcon, GlobeIcon } from '../../components/icons';
import { useDismiss } from '../../components/useDismiss';
import { applyLocale, LOCALES } from './locale';
import { useCopy, useLocale, type Localized } from './useLocale';

const copy: Localized<{ language: string }> = {
  pt: { language: 'Idioma' },
  en: { language: 'Language' },
};

/**
 * Desktop header: a small disclosure next to the theme toggle. The button
 * shows the current language ("PT"); the panel lists each language named in
 * itself ("Português", "English"), with lang set so it is read correctly.
 */
export function LanguageMenu() {
  const locale = useLocale();
  const t = useCopy(copy);
  const [open, setOpen] = useState(false);
  const close = useCallback(() => setOpen(false), []);
  const panelId = useId();
  const ref = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  useDismiss(open, close, ref, buttonRef);
  const current = LOCALES.find((l) => l.id === locale)!;

  return (
    <div
      className="lang-menu"
      ref={ref}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) close();
      }}
    >
      <button
        ref={buttonRef}
        type="button"
        className="lang-menu__button"
        aria-expanded={open}
        aria-controls={panelId}
        // The name keeps the visible "PT" (WCAG 2.5.3, label in name) and says what it is.
        aria-label={`${t.language}: ${current.short}`}
        onClick={() => setOpen((v) => !v)}
      >
        <GlobeIcon width={18} height={18} />
        {current.short}
        <ChevronDownIcon width={14} height={14} />
      </button>
      <div id={panelId} className="lang-menu__panel" hidden={!open}>
        <ul aria-label={t.language}>
          {LOCALES.map((l) => (
            <li key={l.id}>
              <button
                type="button"
                lang={l.htmlLang}
                className="lang-menu__option"
                aria-current={l.id === locale ? 'true' : undefined}
                onClick={() => {
                  applyLocale(l.id);
                  close();
                  // The option is about to be hidden: give focus back to the menu button.
                  // It is always on the screen, so the page stays where it is.
                  buttonRef.current?.focus({ preventScroll: true });
                }}
              >
                {l.name}
                {l.id === locale && <CheckIcon width={16} height={16} />}
              </button>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

/** Mobile menu: both languages side by side, one tap to switch. */
export function LanguageSwitch() {
  const locale = useLocale();
  const t = useCopy(copy);
  return (
    <div className="lang-switch" role="group" aria-label={t.language}>
      {LOCALES.map((l) => (
        <button
          key={l.id}
          type="button"
          lang={l.htmlLang}
          aria-pressed={l.id === locale}
          onClick={() => applyLocale(l.id)}
        >
          {l.name}
        </button>
      ))}
    </div>
  );
}
