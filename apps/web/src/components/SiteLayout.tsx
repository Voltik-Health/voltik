import { Outlet, ScrollRestoration } from 'react-router';

import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';

export function SiteLayout() {
  return (
    <>
      <a className="skip-link" href="#conteudo">
        Saltar para o conteúdo principal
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
