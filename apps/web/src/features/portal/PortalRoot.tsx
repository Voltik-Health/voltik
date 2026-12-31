import { QueryClientProvider } from '@tanstack/react-query';
import { Outlet, ScrollRestoration } from 'react-router';

import { ToastProvider } from '../../components/ui/ToastProvider';
import { scrollKey } from '../../components/scrollKey';
import { usePageFocus } from '../../components/usePageFocus';
import { useCopy } from '../i18n/useLocale';
import { queryClient } from './queryClient';
import { RequireSession } from './RequireSession';
import '../../components/ui/ui.css';
import './portal.css';

const copy = { pt: { skip: 'Saltar para o conteúdo principal' }, en: { skip: 'Skip to main content' } };

/** Around every page of the portal: who can come in, the answers of the API and the notes at the bottom. */
export function PortalRoot() {
  const t = useCopy(copy);
  usePageFocus();
  return (
    <div className="portal">
      <a className="skip-link" href="#conteudo">
        {t.skip}
      </a>
      <RequireSession>
        <QueryClientProvider client={queryClient}>
          <ToastProvider>
            <Outlet />
          </ToastProvider>
        </QueryClientProvider>
      </RequireSession>
      <ScrollRestoration getKey={scrollKey} />
    </div>
  );
}
