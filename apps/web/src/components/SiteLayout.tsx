import { useEffect } from 'react';
import { Outlet, ScrollRestoration, useLocation } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';
import { scrollKey } from './scrollKey';
import { usePageFocus } from './usePageFocus';

const copy: Localized<{ skip: string }> = {
  pt: { skip: 'Saltar para o conteúdo principal' },
  en: { skip: 'Skip to main content' },
};

export function SiteLayout() {
  const t = useCopy(copy);
  const { hash } = useLocation();

  useEffect(() => {
    if (!hash) return;
    const target = document.getElementById(hash.slice(1));
    target?.scrollIntoView?.();
  }, [hash]);

  usePageFocus();

  return (
    <>
      <a className="skip-link" href="#conteudo">
        {t.skip}
      </a>
      <SiteHeader />
      <main id="conteudo" tabIndex={-1}>
        <Outlet />
      </main>
      <SiteFooter />
      <ScrollRestoration getKey={scrollKey} />
    </>
  );
}
