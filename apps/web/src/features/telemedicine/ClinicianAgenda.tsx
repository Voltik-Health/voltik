import { useCallback, useId, useState } from 'react';

import { useCopy, useLocale } from '../i18n/useLocale';
import { cancelConsultation, listConsultations, updateConsultation, type Consultation, type ConsultationChange, type TelemedicineRequest } from './api';
import { addDays, dayOf, dayText, mondayOf, startOf, timeText } from './lisbon';
import { CancelButton, Choice, LoadState } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Consultas',
  view: 'Vista',
  views: { day: 'Dia', week: 'Semana' },
  date: 'Data',
  before: 'Anterior',
  today: 'Hoje',
  after: 'Seguinte',
  none: 'Sem consultas.',
  status: { scheduled: 'Marcada', in_progress: 'A decorrer', completed: 'Concluída', cancelled: 'Desmarcada', no_show: 'O doente não compareceu' },
  join: 'Entrar na consulta',
  joinFrom: 'Pode entrar a partir das',
  complete: 'Marcar como concluída',
  noShow: 'O doente não compareceu',
  notes: 'Notas clínicas',
  notesSeen: 'O doente vê estas notas.',
  save: 'Guardar notas',
  saved: 'Notas guardadas.',
  failed: 'Não foi possível guardar. Tente outra vez.',
};

const en: typeof pt = {
  title: 'Consultations',
  view: 'View',
  views: { day: 'Day', week: 'Week' },
  date: 'Date',
  before: 'Previous',
  today: 'Today',
  after: 'Next',
  none: 'No consultations.',
  status: { scheduled: 'Booked', in_progress: 'In progress', completed: 'Completed', cancelled: 'Cancelled', no_show: 'The patient did not come' },
  join: 'Join the consultation',
  joinFrom: 'You can join from',
  complete: 'Mark as completed',
  noShow: 'The patient did not come',
  notes: 'Clinical notes',
  notesSeen: 'The patient sees these notes.',
  save: 'Save notes',
  saved: 'Notes saved.',
  failed: 'It could not be saved. Try again.',
};

const copy = { pt, en };

/** The clinician's "Consultas" page: a day or a week, the video room, the notes and how each one ended. */
export function ClinicianAgenda({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const [view, setView] = useState<'day' | 'week'>('day');
  const [day, setDay] = useState(() => dayOf(new Date()));
  const first = view === 'day' ? day : mondayOf(day);
  const length = view === 'day' ? 1 : 7;
  const agenda = useLoad(
    useCallback(
      async () => ({ now: Date.now(), items: await listConsultations(request, 'professional', startOf(first), startOf(addDays(first, length))) }),
      [request, first, length],
    ),
    30_000,
  );
  const days = Array.from({ length }, (_, i) => addDays(first, i));

  return (
    <section className="tele" aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`}>{t.title}</h2>
      <Choice label={t.view} options={[['day', t.views.day], ['week', t.views.week]]} value={view} onChange={setView} />
      <div className="tele__row">
        <button type="button" onClick={() => setDay(addDays(day, -length))}>
          {t.before}
        </button>
        <button type="button" onClick={() => setDay(dayOf(new Date()))}>
          {t.today}
        </button>
        <button type="button" onClick={() => setDay(addDays(day, length))}>
          {t.after}
        </button>
        <label htmlFor={`${id}-date`}>{t.date}</label>
        <input id={`${id}-date`} type="date" value={day} onChange={(e) => e.target.value && setDay(e.target.value)} />
      </div>
      <LoadState load={agenda} />
      {agenda.data &&
        days.map((d) => {
          const items = agenda.data!.items.filter((c) => dayOf(c.scheduled_at) === d);
          return (
            <section key={d} aria-labelledby={`${id}-${d}`}>
              <h3 id={`${id}-${d}`}>{dayText(d, locale)}</h3>
              {items.length === 0 && <p>{t.none}</p>}
              <ul className="tele__list">
                {items.map((c) => (
                  <ConsultationCard key={c.id} request={request} consultation={c} now={agenda.data!.now} onChanged={agenda.reload} />
                ))}
              </ul>
            </section>
          );
        })}
    </section>
  );
}

type CardProps = { request: TelemedicineRequest; consultation: Consultation; now: number; onChanged: () => void };

function ConsultationCard({ request, consultation: c, now, onChanged }: CardProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  const field = useId();
  // Until something is typed, the field follows the notes on the server.
  const [draft, setDraft] = useState<string>();
  const notes = draft ?? c.clinical_notes ?? '';
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<'saved' | 'failed'>();
  const open = c.status === 'scheduled' || c.status === 'in_progress';

  async function run(action: Promise<unknown>, done?: 'saved') {
    setBusy(true);
    await action.then(() => setResult(done), () => setResult('failed'));
    setBusy(false);
    onChanged();
  }
  const change = (body: ConsultationChange, done?: 'saved') => void run(updateConsultation(request, c.id, body), done);

  return (
    <li className="tele__card">
      <h4>
        <time dateTime={c.scheduled_at}>{timeText(c.scheduled_at, locale)}</time> {c.patient_full_name}
      </h4>
      <p>{t.status[c.status]}</p>
      {open && (
        <div className="tele__row">
          {c.join_url && (
            <a
              className="tele__primary"
              href={c.join_url}
              target="_blank"
              rel="noopener noreferrer"
              // The consultation starts when the clinician enters.
              onClick={() => c.status === 'scheduled' && change({ status: 'in_progress' })}
            >
              {t.join}
            </a>
          )}
          {now >= Date.parse(c.join_opens_at) ? (
            <button type="button" disabled={busy} onClick={() => change({ status: 'completed' })}>
              {t.complete}
            </button>
          ) : (
            <p>
              {t.joinFrom} {timeText(c.join_opens_at, locale)}.
            </p>
          )}
          {now >= Date.parse(c.scheduled_at) && (
            <button type="button" disabled={busy} onClick={() => change({ status: 'no_show' })}>
              {t.noShow}
            </button>
          )}
          {c.status === 'scheduled' && now < Date.parse(c.scheduled_at) && <CancelButton disabled={busy} onCancel={() => void run(cancelConsultation(request, c.id))} />}
        </div>
      )}
      {c.status !== 'cancelled' && (
        <form
          className="tele__form"
          onSubmit={(e) => {
            e.preventDefault();
            change({ clinical_notes: notes.trim() || null }, 'saved');
          }}
        >
          <label htmlFor={field}>{t.notes}</label>
          <textarea id={field} rows={3} maxLength={5000} value={notes} aria-describedby={`${field}-seen`} onChange={(e) => setDraft(e.target.value)} />
          <p id={`${field}-seen`}>{t.notesSeen}</p>
          <button type="submit" className="tele__start" disabled={busy || notes.trim() === (c.clinical_notes ?? '')}>
            {t.save}
          </button>
        </form>
      )}
      {result && <p role={result === 'saved' ? 'status' : 'alert'}>{t[result]}</p>}
    </li>
  );
}
