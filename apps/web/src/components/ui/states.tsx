import type { ReactNode } from 'react';

import { NetworkError } from '../../api/client';
import { useCopy } from '../../features/i18n/useLocale';
import { WarningIcon, WifiOffIcon } from '../icons';
import { Button } from './Button';

const copy = {
  pt: {
    loading: 'A carregar…',
    retry: 'Tentar novamente',
    offline: { title: 'Sem ligação à Voltik', text: 'Verifique a internet e tente novamente.' },
    failed: { title: 'Não foi possível carregar agora', text: 'Tente novamente daqui a pouco.' },
  },
  en: {
    loading: 'Loading…',
    retry: 'Try again',
    offline: { title: 'No connection to Voltik', text: 'Check your internet and try again.' },
    failed: { title: 'Could not load right now', text: 'Try again in a moment.' },
  },
};

export function Loading({ tall = false }: { tall?: boolean }) {
  const t = useCopy(copy);
  return (
    <div className={`skeleton ${tall ? 'skeleton--tall' : ''}`.trim()} role="status">
      <span className="sr-only">{t.loading}</span>
    </div>
  );
}

type EmptyProps = { icon: ReactNode; title: string; children?: ReactNode; action?: ReactNode };

/** There is nothing here yet: says so, says why, and offers the next step. */
export function EmptyState({ icon, title, children, action }: EmptyProps) {
  return (
    <div className="empty">
      <span className="empty__icon">{icon}</span>
      <p className="empty__title">{title}</p>
      {children && <p>{children}</p>}
      {action}
    </div>
  );
}

export function ErrorState({ error, onRetry, busy }: { error: unknown; onRetry: () => void; busy?: boolean }) {
  const t = useCopy(copy);
  const offline = error instanceof NetworkError;
  const { title, text } = offline ? t.offline : t.failed;
  return (
    <div role="alert">
      <EmptyState
        icon={offline ? <WifiOffIcon /> : <WarningIcon />}
        title={title}
        action={
          <Button look="soft" busy={busy} onClick={onRetry}>
            {t.retry}
          </Button>
        }
      >
        {text}
      </EmptyState>
    </div>
  );
}

type Props<T> = {
  /** What `useGet` gives, or several of them with `together` (features/portal/data.ts). */
  query: { data: T | undefined; isError: boolean; error: unknown; isFetching: boolean; refetch: () => unknown };
  tall?: boolean;
  isEmpty?: (data: T) => boolean;
  /** What to show when the answer has nothing in it. */
  empty?: ReactNode;
  children: (data: T) => ReactNode;
};

/**
 * The four states of anything that comes from the API: on its way, failed, empty,
 * and there. An answer that was already on the screen stays there when asking for
 * it again fails.
 */
export function Loaded<T>({ query, tall, isEmpty, empty, children }: Props<T>) {
  if (query.data !== undefined) return isEmpty?.(query.data) ? empty : children(query.data);
  if (query.isError) return <ErrorState error={query.error} onRetry={() => void query.refetch()} busy={query.isFetching} />;
  return <Loading tall={tall} />;
}
