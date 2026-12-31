import { useEffect, type ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';

import { EmptyState, Loading } from '../../components/ui/states';
import { Button } from '../../components/ui/Button';
import { WifiOffIcon } from '../../components/icons';
import { useCopy } from '../i18n/useLocale';
import { useSession } from '../session/sessionContext';
import { queryClient } from './queryClient';

const copy = {
  pt: { title: 'Sem ligação à Voltik', text: 'Não foi possível abrir o portal agora. Verifique a internet e tente novamente.', retry: 'Tentar novamente' },
  en: { title: 'No connection to Voltik', text: 'The portal could not be opened now. Check your internet and try again.', retry: 'Try again' },
};

/** Only lets through whoever is signed in. The others sign in first, and then come back to the page they wanted. */
export function RequireSession({ children }: { children: ReactNode }) {
  const t = useCopy(copy);
  const { state, retry } = useSession();
  const { pathname, search } = useLocation();
  const left = state.status === 'signedOut' || state.status === 'expired';

  // What the API answered belongs to who was signed in: it leaves the memory with them.
  useEffect(() => {
    if (left) queryClient.clear();
  }, [left]);

  if (state.status === 'signedIn') return children;
  if (left) return <Navigate to="/entrar" replace state={{ from: pathname + search }} />;
  return (
    <main id="conteudo" className="portal__alone">
      {state.status === 'checking' ? (
        <Loading tall />
      ) : (
        <EmptyState icon={<WifiOffIcon />} title={t.title} action={<Button onClick={retry}>{t.retry}</Button>}>
          {t.text}
        </EmptyState>
      )}
    </main>
  );
}
