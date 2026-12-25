import { Fragment, useCallback, useId, useState, type CSSProperties } from 'react';

import { CalendarIcon, ChevronLeftIcon, ChevronRightIcon, ClockIcon, VideoIcon, WarningIcon } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import { cancelConsultation, listConsultations, updateConsultation, type Consultation, type ConsultationChange, type TelemedicineRequest } from './api';
import { closeness } from './closeness';
import { focusOn } from './focus';
import { addDays, dayOf, dayText, hoursText, minuteOf, mondayOf, rangeText, startOf, timeText } from './lisbon';
import { smoothly } from './motion';
import { Ring } from './Ring';
import { Avatar, CancelButton, Choice, DayFace, Empty, Initials, LoadState, PageHead, StatusChip, StatusMark } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Consultas',
  view: 'Vista',
  views: { day: 'Dia', week: 'Semana' },
  date: 'Escolher data',
  before: 'Anterior',
  today: 'Hoje',
  after: 'Seguinte',
  now: 'Agora',
  none: 'Sem consultas',
  noneHint: 'As consultas que os doentes marcarem para este dia aparecem aqui.',
  back: 'Voltar à agenda',
  join: 'Entrar na consulta',
  open: 'A sala está aberta.',
  joinFrom: 'Pode entrar a partir das',
  complete: 'Marcar como concluída',
  noShow: 'O doente não compareceu',
  notes: 'Notas clínicas',
  notesSeen: 'O doente vê estas notas.',
  unsaved: 'Notas por guardar',
  save: 'Guardar notas',
  saved: 'Notas guardadas.',
  failed: 'Não foi possível guardar. Tente outra vez.',
};

const en: typeof pt = {
  title: 'Consultations',
  view: 'View',
  views: { day: 'Day', week: 'Week' },
  date: 'Choose a date',
  before: 'Previous',
  today: 'Today',
  after: 'Next',
  now: 'Now',
  none: 'No consultations',
  noneHint: 'The consultations patients book for this day show up here.',
  back: 'Back to the agenda',
  join: 'Join the consultation',
  open: 'The room is open.',
  joinFrom: 'You can join from',
  complete: 'Mark as completed',
  noShow: 'The patient did not come',
  notes: 'Clinical notes',
  notesSeen: 'The patient sees these notes.',
  unsaved: 'Unsaved notes',
  save: 'Save notes',
  saved: 'Notes saved.',
  failed: 'It could not be saved. Try again.',
};

const copy = { pt, en };

const isOpen = (c: Consultation) => c.status === 'scheduled' || c.status === 'in_progress';

/** The clinician's "Consultas" page: a day with one consultation beside it, or a week as a timetable. */
export function ClinicianAgenda({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const [view, setView] = useState<'day' | 'week'>('day');
  const [day, setDay] = useState(() => dayOf(new Date()));
  // `focus` when it was chosen in the list: on a narrow screen it takes the place of the list.
  const [picked, setPicked] = useState<{ id: string; focus: boolean }>();
  const [left, setLeft] = useState<string>();
  // The notes being written, by consultation: they stay when another one is opened.
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const monday = mondayOf(day);
  const first = view === 'day' ? day : monday;
  const length = view === 'day' ? 1 : 7;
  // Only what is on screen: each patient that comes in the answer is a recorded read.
  const agenda = useLoad(
    useCallback(
      async () => ({ now: Date.now(), items: await listConsultations(request, 'professional', startOf(first), startOf(addDays(first, length))) }),
      [request, first, length],
    ),
    30_000,
  );
  const items = agenda.data?.items;
  const now = agenda.data?.now ?? 0;
  const chosen = items?.find((c) => c.id === picked?.id);
  // Until one is chosen, the one that is on or comes next.
  const shown = chosen ?? items?.find((c) => isOpen(c) && Date.parse(c.join_closes_at) > now) ?? items?.[0];

  function pick(c: Consultation) {
    smoothly(() => {
      setDay(dayOf(c.scheduled_at));
      setView('day');
      setPicked({ id: c.id, focus: true });
    });
  }
  /** Another day or view: nothing in it was chosen yet. */
  function go(nextDay: string, nextView = view) {
    smoothly(() => {
      setDay(nextDay);
      setView(nextView);
      setPicked(undefined);
      setLeft(undefined);
    });
  }
  // Where the day is by now: before the first one still to start.
  const isToday = day === dayOf(new Date(now));
  const upcoming = items?.find((c) => Date.parse(c.scheduled_at) > now);
  const nowLine = (
    <li className="tele__now">
      <span>
        {t.now}, {timeText(new Date(now).toISOString(), locale)}
      </span>
    </li>
  );
  const unsaved = (c: Consultation) => drafts[c.id] !== undefined && drafts[c.id]!.trim() !== (c.clinical_notes ?? '');

  return (
    <section className="tele" aria-label={t.title}>
      <PageHead title={t.title}>
        <Choice label={t.view} options={[{ id: 'day', text: t.views.day }, { id: 'week', text: t.views.week }]} value={view} onChange={(next) => go(day, next)} />
      </PageHead>
      <div className="tele__toolbar">
        <h2 id={`${id}-range`} aria-live="polite">
          {view === 'day' ? dayText(day, locale) : rangeText(monday, addDays(monday, 6), locale)}
        </h2>
        <div className="tele__pager">
          <button type="button" className="tele__round" aria-label={t.before} onClick={() => go(addDays(day, -length))}>
            <ChevronLeftIcon />
          </button>
          <button type="button" className="button button--compact button--soft" onClick={() => go(dayOf(new Date()))}>
            {t.today}
          </button>
          <button type="button" className="tele__round" aria-label={t.after} onClick={() => go(addDays(day, length))}>
            <ChevronRightIcon />
          </button>
        </div>
        <input type="date" aria-label={t.date} value={day} onChange={(e) => e.target.value && go(e.target.value)} />
      </div>
      {view === 'day' && (
        <div className="tele__days tele__days--week" role="group" aria-label={t.views.week}>
          {[0, 1, 2, 3, 4, 5, 6].map((i) => {
            const d = addDays(monday, i);
            return (
              <button key={d} type="button" aria-pressed={d === day} onClick={() => go(d)}>
                <DayFace day={d} />
              </button>
            );
          })}
        </div>
      )}
      <LoadState load={agenda} />
      {items && view === 'week' && <Week items={items} monday={monday} now={now} onPick={pick} onDay={(d) => go(d, 'day')} />}
      {items?.length === 0 && view === 'day' && (
        <Empty icon={<CalendarIcon />} title={t.none}>
          {t.noneHint}
        </Empty>
      )}
      {shown && view === 'day' && (
        <div className="tele__split" data-open={!!chosen && picked!.focus}>
          <ul className="tele__agenda">
            {items!.map((c) => (
              <Fragment key={c.id}>
                {isToday && c === upcoming && nowLine}
                <li className={isOpen(c) ? undefined : 'tele__done'}>
                  <button type="button" aria-current={c === shown || undefined} ref={!picked && c.id === left ? focusOn : undefined} onClick={() => pick(c)}>
                    <time dateTime={c.scheduled_at}>{timeText(c.scheduled_at, locale)}</time>
                    <Avatar name={c.patient_full_name} size="sm" />
                    <span className="tele__agenda-text">
                      <strong>{c.patient_full_name}</strong>
                      <StatusChip status={c.status} />
                      {unsaved(c) && <span className="tele__unsaved">{t.unsaved}</span>}
                    </span>
                  </button>
                </li>
              </Fragment>
            ))}
            {isToday && !upcoming && nowLine}
          </ul>
          <Detail
            key={shown.id}
            request={request}
            consultation={shown}
            now={now}
            focus={!!chosen && picked!.focus}
            draft={drafts[shown.id]}
            onDraft={(text) => setDrafts((all) => ({ ...all, [shown.id]: text }))}
            // Whoever is working on one keeps it, even when the next one is due.
            onTouch={() => chosen || setPicked({ id: shown.id, focus: false })}
            onChanged={agenda.reload}
            onBack={() =>
              smoothly(() => {
                setLeft(shown.id);
                setPicked(undefined);
              })
            }
          />
        </div>
      )}
    </section>
  );
}

type WeekProps = { items: Consultation[]; monday: string; now: number; onPick: (c: Consultation) => void; onDay: (day: string) => void };

/** Seven columns by the hour, or a list by day on a narrow screen: the same elements, placed by the CSS. */
function Week({ items, monday, now, onPick, onDay }: WeekProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  // A cancelled one can be at the same time as the one that took its place. The day view has them all.
  const held = items.filter((c) => c.status !== 'cancelled');
  const starts = held.map((c) => minuteOf(c.scheduled_at));
  const from = Math.floor(Math.min(9 * 60, ...starts) / 60);
  const to = Math.min(24, Math.ceil(Math.max(17 * 60, ...held.map((c, i) => starts[i]! + c.duration_minutes)) / 60));
  const today = dayOf(new Date(now));
  const nowAt = (minuteOf(new Date(now)) - from * 60) / 30;
  return (
    <div className="tele__week" style={{ '--halves': (to - from) * 2, '--now': nowAt } as CSSProperties}>
      <div className="tele__gutter" aria-hidden>
        {Array.from({ length: to - from }, (_, i) => (
          <span key={i}>{String(from + i).padStart(2, '0')}:00</span>
        ))}
      </div>
      {[0, 1, 2, 3, 4, 5, 6].map((i) => {
        const d = addDays(monday, i);
        const ofDay = held.filter((c) => dayOf(c.scheduled_at) === d);
        return (
          <section key={d} className={d === today ? 'tele__col tele__col--today' : 'tele__col'} aria-label={dayText(d, locale)}>
            <h3>
              <button type="button" onClick={() => onDay(d)}>
                <DayFace day={d} />
              </button>
            </h3>
            {ofDay.length === 0 && <p className="tele__col-none">{t.none}</p>}
            <ul className={d === today && nowAt >= 0 && nowAt <= (to - from) * 2 ? 'tele__col-now' : undefined}>
              {ofDay.map((c) => (
                <li key={c.id} style={{ '--row': Math.floor((minuteOf(c.scheduled_at) - from * 60) / 30) + 1 } as CSSProperties}>
                  <button type="button" className={`tele__event tele__event--${c.status}`} onClick={() => onPick(c)}>
                    <time dateTime={c.scheduled_at}>{timeText(c.scheduled_at, locale)}</time> <strong>{c.patient_full_name}</strong> <StatusMark status={c.status} />
                  </button>
                </li>
              ))}
            </ul>
          </section>
        );
      })}
    </div>
  );
}

type DetailProps = {
  request: TelemedicineRequest;
  consultation: Consultation;
  now: number;
  focus: boolean;
  draft: string | undefined;
  onDraft: (text: string) => void;
  onTouch: () => void;
  onChanged: () => void;
  onBack: () => void;
};

function Detail({ request, consultation: c, now, focus, draft, onDraft, onTouch, onChanged, onBack }: DetailProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  // Until something is typed, the field follows the notes on the server.
  const notes = draft ?? c.clinical_notes ?? '';
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<'saved' | 'failed'>();

  async function run(action: Promise<unknown>, done?: 'saved') {
    onTouch();
    setBusy(true);
    await action.then(() => setResult(done), () => setResult('failed'));
    setBusy(false);
    onChanged();
  }
  const change = (body: ConsultationChange, done?: 'saved') => void run(updateConsultation(request, c.id, body), done);

  return (
    <article className="tele__sheet tele__detail" aria-labelledby={`${id}-name`}>
      <header>
        <button type="button" className="tele__round tele__back" aria-label={t.back} onClick={onBack}>
          <ChevronLeftIcon />
        </button>
        <Ring size="sm" live={!!c.join_url} value={c.join_url || !isOpen(c) ? 1 : closeness(c, now)}>
          <Initials name={c.patient_full_name} />
        </Ring>
        <div>
          <h3 id={`${id}-name`} tabIndex={-1} ref={focus ? focusOn : undefined}>
            {c.patient_full_name}
          </h3>
          <p className="tele__facts">
            <time dateTime={c.scheduled_at}>
              <ClockIcon />
              {hoursText(c.scheduled_at, c.duration_minutes, locale)}
            </time>
          </p>
        </div>
        <StatusChip status={c.status} />
      </header>
      {isOpen(c) && (
        <div className={c.join_url ? 'tele__room tele__room--open' : 'tele__room'}>
          {c.join_url ? (
            <>
              <p className="tele__live">{t.open}</p>
              <a
                className="button button--large tele__join"
                href={c.join_url}
                target="_blank"
                rel="noopener noreferrer"
                // The consultation starts when the clinician enters.
                onClick={() => c.status === 'scheduled' && change({ status: 'in_progress' })}
              >
                <VideoIcon />
                {t.join}
              </a>
            </>
          ) : (
            <p>
              <VideoIcon />
              {t.joinFrom} {timeText(c.join_opens_at, locale)}.
            </p>
          )}
        </div>
      )}
      {isOpen(c) && (
        <div className="tele__actions">
          {now >= Date.parse(c.join_opens_at) && (
            <button type="button" className="button button--compact button--soft" disabled={busy} onClick={() => change({ status: 'completed' })}>
              {t.complete}
            </button>
          )}
          {now >= Date.parse(c.scheduled_at) && (
            <button type="button" className="tele__quiet" disabled={busy} onClick={() => change({ status: 'no_show' })}>
              {t.noShow}
            </button>
          )}
          {now < Date.parse(c.scheduled_at) && c.status === 'scheduled' && (
            <CancelButton disabled={busy} onCancel={() => void run(cancelConsultation(request, c.id))} />
          )}
        </div>
      )}
      {c.status !== 'cancelled' && (
        <form
          className="tele__note-form"
          onSubmit={(e) => {
            e.preventDefault();
            change({ clinical_notes: notes.trim() || null }, 'saved');
          }}
        >
          <label htmlFor={`${id}-notes`}>{t.notes}</label>
          <textarea
            id={`${id}-notes`}
            rows={7}
            maxLength={5000}
            value={notes}
            aria-describedby={`${id}-seen`}
            onChange={(e) => {
              onTouch();
              setResult(undefined);
              onDraft(e.target.value);
            }}
          />
          <div className="tele__note-foot">
            <p id={`${id}-seen`}>{t.notesSeen}</p>
            <button type="submit" className="button button--compact" disabled={busy || notes.trim() === (c.clinical_notes ?? '')}>
              {t.save}
            </button>
          </div>
        </form>
      )}
      {result && (
        <p role={result === 'saved' ? 'status' : 'alert'} className={`tele__banner tele__banner--${result === 'saved' ? 'ok' : 'risk'}`}>
          {result === 'failed' && <WarningIcon />}
          {t[result]}
        </p>
      )}
    </article>
  );
}
