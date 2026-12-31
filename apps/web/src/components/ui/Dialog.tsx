import { useId, useLayoutEffect, useRef, type ReactNode } from 'react';

import { useCopy } from '../../features/i18n/useLocale';
import { CloseIcon } from '../icons';
import { Button } from './Button';

const copy = {
  pt: { close: 'Fechar', cancel: 'Cancelar' },
  en: { close: 'Close', cancel: 'Cancel' },
};

type Props = { title: string; onClose: () => void; children: ReactNode };

/**
 * A window over the page, with the `<dialog>` of the browser: the focus stays
 * inside, Escape closes it, and the focus goes back to where it was. Draw it only
 * while it is open: `{open && <Dialog …>}`.
 */
export function Dialog({ title, onClose, children }: Props) {
  const t = useCopy(copy);
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  // Layout effect: its cleanup runs while the window is still in the page, and
  // only then can the browser give the focus back.
  useLayoutEffect(() => {
    const dialog = ref.current;
    dialog?.showModal(); // the focus goes to the close button
    dialog?.querySelector<HTMLElement>('input, select, textarea')?.focus(); // a form is ready to be typed in
    return () => dialog?.close();
  }, []);

  return (
    <dialog
      ref={ref}
      className="dialog"
      aria-labelledby={titleId}
      closedby="any" // also with a click outside it, where the browser knows how
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
    >
      <div className="dialog__in">
        <header>
          <h2 id={titleId}>{title}</h2>
          <button type="button" className="round" aria-label={t.close} onClick={onClose}>
            <CloseIcon />
          </button>
        </header>
        {children}
      </div>
    </dialog>
  );
}

type ConfirmProps = Props & {
  /** What the button does, in words: 'Sim, apagar'. */
  yes: string;
  onYes: () => void;
  busy?: boolean;
};

/** Asks before something that cannot be undone. */
export function ConfirmDialog({ title, yes, onYes, busy, onClose, children }: ConfirmProps) {
  const t = useCopy(copy);
  return (
    <Dialog title={title} onClose={onClose}>
      {children}
      <footer className="actions">
        <Button look="danger" busy={busy} onClick={onYes}>
          {yes}
        </Button>
        <Button look="quiet" onClick={onClose}>
          {t.cancel}
        </Button>
      </footer>
    </Dialog>
  );
}
