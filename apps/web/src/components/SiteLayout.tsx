import { Outlet, ScrollRestoration } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';

const copy: Localized<{ skip: string }> = {
  pt: { skip: 'Saltar para o conteúdo principal' },
  en: { skip: 'Skip to main content' },
};

export function SiteLayout() {
  const t = useCopy(copy);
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
