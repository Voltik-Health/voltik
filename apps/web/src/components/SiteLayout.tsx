import { useEffect, useRef } from 'react';
import { Outlet, ScrollRestoration, useLocation } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';

const copy: Localized<{ skip: string }> = {
  pt: { skip: 'Saltar para o conteúdo principal' },
  en: { skip: 'Skip to main content' },
};

export function SiteLayout() {
  const t = useCopy(copy);
  const { pathname, hash } = useLocation();

  useEffect(() => {
    if (!hash) return;
    const target = document.getElementById(hash.slice(1));
    target?.scrollIntoView?.();
  }, [hash]);

  // A client-side navigation does not load a new document, so screen readers
  // are not told the page changed. After each navigation (not the first load),
  // move focus to the new page's <h1>, or to <main> if it has none. A link to
  // a section (#...) is handled above instead.
  const firstPath = useRef(pathname);
  useEffect(() => {
    if (firstPath.current === pathname) return;
    firstPath.current = '';
    if (hash) return;
    const heading = document.querySelector<HTMLElement>('#conteudo h1');
    if (heading && !heading.hasAttribute('tabindex')) heading.setAttribute('tabindex', '-1');
    (heading ?? document.getElementById('conteudo'))?.focus({ preventScroll: true });
    // Only the path matters: a new hash on the same page is not a new page.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pathname]);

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
      <ScrollRestoration />
    </>
  );
}
