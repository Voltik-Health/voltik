import { useState } from 'react';

import { useCopy } from '../i18n/useLocale';

const pt = { loading: 'A carregar…', failed: 'Não foi possível atualizar.', retry: 'Tentar outra vez', cancel: 'Desmarcar', sure: 'Desmarcar esta consulta?', yes: 'Sim, desmarcar', keep: 'Manter' };
const en: typeof pt = { loading: 'Loading…', failed: 'It could not be updated.', retry: 'Try again', cancel: 'Cancel', sure: 'Cancel this consultation?', yes: 'Yes, cancel it', keep: 'Keep it' };
const copy = { pt, en };

/** What a list shows before it has data, and when the last load failed. */
export function LoadState({ load }: { load: { data?: unknown; failed: boolean; reload: () => void } }) {
  const t = useCopy(copy);
  if (load.failed)
    return (
      <div role="alert">
        <p>{t.failed}</p>
        <button type="button" onClick={load.reload}>
          {t.retry}
        </button>
      </div>
    );
  return load.data === undefined ? <p role="status">{t.loading}</p> : null;
}

/** A row of buttons of which one is on. */
export function Choice<T extends string>({ label, options, value, onChange }: { label: string; options: [T, string][]; value: T | undefined; onChange: (v: T) => void }) {
  return (
    <div className="tele__row" role="group" aria-label={label}>
      {options.map(([id, text]) => (
        <button key={id} type="button" aria-pressed={id === value} onClick={() => onChange(id)}>
          {text}
        </button>
      ))}
    </div>
  );
}

/** "Desmarcar", with a second question before it happens. */
export function CancelButton({ disabled, onCancel }: { disabled: boolean; onCancel: () => void }) {
  const t = useCopy(copy);
  const [asking, setAsking] = useState(false);
  if (!asking)
    return (
      <button type="button" disabled={disabled} onClick={() => setAsking(true)}>
        {t.cancel}
      </button>
    );
  return (
    <div className="tele__row" role="group" aria-label={t.sure}>
      <span>{t.sure}</span>
      <button
        type="button"
        onClick={() => {
          setAsking(false);
          onCancel();
        }}
      >
        {t.yes}
      </button>
      <button type="button" onClick={() => setAsking(false)}>
        {t.keep}
      </button>
    </div>
  );
}
