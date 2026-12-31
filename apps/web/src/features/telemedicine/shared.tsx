import { useState, type CSSProperties, type ReactNode } from 'react';

import { CheckIcon, ChevronLeftIcon, ClockIcon, CloseIcon, InfoIcon, VideoIcon, WarningIcon } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import type { ConsultationStatus } from './api';
import { focusOn } from './focus';
import { dayText, tileText } from './lisbon';

const pt = {
  loading: 'A carregar…',
  failed: 'Não foi possível atualizar.',
  retry: 'Tentar outra vez',
  back: 'Voltar',
  unread: 'por ler',
  cancel: 'Desmarcar',
  sure: 'Desmarcar esta consulta?',
  yes: 'Sim, desmarcar',
  keep: 'Manter',
  status: { scheduled: 'Marcada', in_progress: 'A decorrer', completed: 'Concluída', cancelled: 'Desmarcada', no_show: 'Não compareceu' },
};
const en: typeof pt = {
  loading: 'Loading…',
  failed: 'It could not be updated.',
  retry: 'Try again',
  back: 'Back',
  unread: 'unread',
  cancel: 'Cancel',
  sure: 'Cancel this consultation?',
  yes: 'Yes, cancel it',
  keep: 'Keep it',
  status: { scheduled: 'Booked', in_progress: 'In progress', completed: 'Completed', cancelled: 'Cancelled', no_show: 'Did not come' },
};
const copy = { pt, en };

/** The title of a page, which is also the one of the browser's tab, with what changes the view on the right. */
export function PageHead({ title, onBack, focus, children }: { title: string; onBack?: () => void; focus?: boolean; children?: ReactNode }) {
  const t = useCopy(copy);
  return (
    <header className="tele__head">
      <title>{`${title} | Voltik`}</title>
      {onBack && (
        <button type="button" className="tele__round" aria-label={t.back} onClick={onBack}>
          <ChevronLeftIcon />
        </button>
      )}
      <h1 tabIndex={-1} ref={focus ? focusOn : undefined}>
        {title}
      </h1>
      {children}
    </header>
  );
}

/** What a list shows before it has data, and when the last load failed. */
export function LoadState({ load, tall }: { load: { data?: unknown; failed: boolean; reload: () => void }; tall?: boolean }) {
  const t = useCopy(copy);
  if (load.failed)
    return (
      <div role="alert" className="tele__banner tele__banner--risk">
        <WarningIcon />
        <p>{t.failed}</p>
        <button type="button" className="button button--compact button--soft" onClick={load.reload}>
          {t.retry}
        </button>
      </div>
    );
  return load.data === undefined ? (
    <div role="status" className={tall ? 'tele__skeleton tele__skeleton--tall' : 'tele__skeleton'}>
      <span className="sr-only">{t.loading}</span>
    </div>
  ) : null;
}

/** A calm "nothing here yet" (docs/design/components.md §6), with what can be done about it. */
export function Empty({ icon, title, action, children }: { icon: ReactNode; title: string; action?: ReactNode; children?: ReactNode }) {
  return (
    <div className="tele__empty">
      <span className="tele__empty-icon">{icon}</span>
      <p className="tele__empty-title">{title}</p>
      {children && <p>{children}</p>}
      {action}
    </div>
  );
}

/** The initials of the first and last names. */
function Initials({ name }: { name: string }) {
  const words = name.trim().split(/\s+/);
  return [words[0], words.length > 1 ? words.at(-1) : ''].map((w) => w?.charAt(0) ?? '').join('').toUpperCase();
}

/** Decorative: the name is always next to it. */
export function Avatar({ name, size }: { name: string; size?: 'sm' }) {
  return (
    <span className={size ? 'tele__avatar tele__avatar--sm' : 'tele__avatar'} aria-hidden>
      <Initials name={name} />
    </span>
  );
}

/** What a button of a day shows ('seg 28'), with the whole date for screen readers. */
export function DayFace({ day, month }: { day: string; month?: boolean }) {
  const locale = useLocale();
  const tile = tileText(day, locale);
  return (
    <>
      <span className="sr-only">{dayText(day, locale)}</span>
      <span aria-hidden>{tile.weekday}</span>
      <strong aria-hidden>{tile.number}</strong>
      {month && <span aria-hidden>{tile.month}</span>}
    </>
  );
}

export function UnreadBadge({ count }: { count: number }) {
  const t = useCopy(copy);
  return count > 0 ? (
    <span className="tele__badge">
      {count} <span className="sr-only">{t.unread}</span>
    </span>
  ) : null;
}

const STATUS_ICON = { scheduled: ClockIcon, in_progress: VideoIcon, completed: CheckIcon, cancelled: CloseIcon, no_show: InfoIcon };

/** Only the icon to the eye, and the word to screen readers. */
export function StatusMark({ status }: { status: ConsultationStatus }) {
  const t = useCopy(copy);
  const Icon = STATUS_ICON[status];
  return (
    <>
      <Icon width={16} height={16} />
      <span className="sr-only">{t.status[status]}</span>
    </>
  );
}

export function StatusChip({ status }: { status: ConsultationStatus }) {
  const t = useCopy(copy);
  const Icon = STATUS_ICON[status];
  return (
    <span className={`tele__chip tele__chip--${status}`}>
      <Icon width={16} height={16} />
      {t.status[status]}
    </span>
  );
}

type Option<T> = { id: T; text: string; unread?: number };

/** The segmented control of the design system: one of the buttons is on, and the mark slides to it. */
export function Choice<T extends string>({ label, options, value, onChange }: { label: string; options: Option<T>[]; value: T; onChange: (v: T) => void }) {
  return (
    <div className="tele__seg" role="group" aria-label={label} style={{ '--n': options.length, '--at': options.findIndex((o) => o.id === value) } as CSSProperties}>
      {options.map((o) => (
        <button key={o.id} type="button" aria-pressed={o.id === value} onClick={() => onChange(o.id)}>
          {o.text}
          <UnreadBadge count={o.unread ?? 0} />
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
      <button type="button" className="tele__quiet" disabled={disabled} onClick={() => setAsking(true)}>
        {t.cancel}
      </button>
    );
  return (
    <div className="tele__ask" role="group" aria-label={t.sure}>
      <span>{t.sure}</span>
      <button
        type="button"
        className="button button--compact tele__danger"
        onClick={() => {
          setAsking(false);
          onCancel();
        }}
      >
        {t.yes}
      </button>
      <button type="button" className="button button--compact button--soft" onClick={() => setAsking(false)}>
        {t.keep}
      </button>
    </div>
  );
}
