import { useCallback, useId, useState } from 'react';

import { useCopy, useLocale } from '../i18n/useLocale';
import { book, cancelConsultation, listConsultations, listConversations, listSlots, TelemedicineError, type Consultation, type TelemedicineRequest } from './api';
import { dateTimeText, dayOf, dayText, timeText } from './lisbon';
import { Messages } from './Messages';
import { CancelButton, Choice, LoadState } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Médico',
  tabs: { visits: 'Consultas', messages: 'Mensagens' },
  next: 'Próximas consultas',
  noNext: 'Não tem consultas marcadas.',
  past: 'Consultas anteriores',
  join: 'Entrar na consulta',
  joinFrom: 'Pode entrar a partir das',
  missed: 'Não compareceu',
  notes: 'Notas do médico',
  notCancelled: 'Não foi possível desmarcar. Tente outra vez.',
  book: 'Marcar consulta',
  noDoctors: 'Ainda não tem médicos associados. Só pode marcar consultas com quem o acompanha na Voltik.',
  doctor: 'Médico',
  day: 'Dia',
  hours: 'Horas livres',
  noHours: 'Não há horas livres neste dia. Escolha outro.',
  video: 'As consultas são por vídeo, à hora de Portugal continental.',
  confirm: 'Marcar',
  booked: 'Consulta marcada.',
  taken: 'Essa hora já não está livre. Escolha outra.',
  failed: 'Não foi possível marcar. Tente outra vez.',
};

const en: typeof pt = {
  title: 'Doctor',
  tabs: { visits: 'Consultations', messages: 'Messages' },
  next: 'Next consultations',
  noNext: 'You have no consultations booked.',
  past: 'Past consultations',
  join: 'Join the consultation',
  joinFrom: 'You can join from',
  missed: 'Missed',
  notes: 'Notes from the doctor',
  notCancelled: 'It could not be cancelled. Try again.',
  book: 'Book a consultation',
  noDoctors: 'You have no doctors yet. You can only book with those who follow you on Voltik.',
  doctor: 'Doctor',
  day: 'Day',
  hours: 'Free times',
  noHours: 'There are no free times on this day. Choose another one.',
  video: 'Consultations are by video, at the time of mainland Portugal.',
  confirm: 'Book',
  booked: 'Consultation booked.',
  taken: 'That time is no longer free. Choose another one.',
  failed: 'It could not be booked. Try again.',
};

const copy = { pt, en };

/** The patient's "Médico" page: consultations, and messages with the reports they attach. */
export function PatientDoctor({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const [tab, setTab] = useState<'visits' | 'messages'>('visits');
  return (
    <div className="tele">
      <Choice label={t.title} options={[['visits', t.tabs.visits], ['messages', t.tabs.messages]]} value={tab} onChange={setTab} />
      {tab === 'visits' ? <Visits request={request} /> : <Messages request={request} side="patient" />}
    </div>
  );
}

function Visits({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const [failed, setFailed] = useState(false);
  // Every 30 seconds, so the link shows up when the room opens.
  const visits = useLoad(
    useCallback(async () => {
      const now = Date.now();
      const all = (await listConsultations(request, 'patient')).filter((c) => c.status !== 'cancelled');
      const ahead = (c: Consultation) => (c.status === 'scheduled' || c.status === 'in_progress') && Date.parse(c.join_closes_at) > now;
      return { now, next: all.filter(ahead), past: all.filter((c) => !ahead(c)).reverse() };
    }, [request]),
    30_000,
  );

  function cancel(c: Consultation) {
    cancelConsultation(request, c.id)
      .then(() => setFailed(false), () => setFailed(true))
      .finally(visits.reload);
  }

  return (
    <>
      <section aria-labelledby={`${id}-next`}>
        <h2 id={`${id}-next`}>{t.next}</h2>
        <LoadState load={visits} />
        {failed && <p role="alert">{t.notCancelled}</p>}
        {visits.data?.next.length === 0 && <p>{t.noNext}</p>}
        <ul className="tele__list">
          {visits.data?.next.map((c) => (
            <li key={c.id} className="tele__card">
              <h3>{c.professional_full_name}</h3>
              <p>{c.professional_specialty_label}</p>
              <p>
                <time dateTime={c.scheduled_at}>{dateTimeText(c.scheduled_at, locale)}</time>
              </p>
              {c.join_url ? (
                <a className="tele__primary" href={c.join_url} target="_blank" rel="noopener noreferrer">
                  {t.join}
                </a>
              ) : (
                <>
                  <p>
                    {t.joinFrom} {timeText(c.join_opens_at, locale)}.
                  </p>
                  <CancelButton disabled={c.status !== 'scheduled'} onCancel={() => cancel(c)} />
                </>
              )}
            </li>
          ))}
        </ul>
      </section>
      <Booking request={request} onBooked={visits.reload} />
      {!!visits.data?.past.length && (
        <section aria-labelledby={`${id}-past`}>
          <h2 id={`${id}-past`}>{t.past}</h2>
          <ul className="tele__list">
            {visits.data.past.map((c) => (
              <li key={c.id} className="tele__card">
                <h3>{c.professional_full_name}</h3>
                <p>
                  <time dateTime={c.scheduled_at}>{dateTimeText(c.scheduled_at, locale)}</time>
                  {c.status === 'no_show' && ` · ${t.missed}`}
                </p>
                {c.clinical_notes && (
                  <p className="tele__notes">
                    <strong>{t.notes}:</strong> {c.clinical_notes}
                  </p>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}

function Booking({ request, onBooked }: { request: TelemedicineRequest; onBooked: () => void }) {
  const t = useCopy(copy);
  const id = useId();
  const locale = useLocale();
  const [chosen, setChosen] = useState<string>();
  const [today] = useState(() => dayOf(new Date()));
  const [day, setDay] = useState('');
  const [slot, setSlot] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<'booked' | 'taken' | 'failed'>();
  // One conversation per doctor who follows the patient: it is also the list of doctors.
  const doctors = useLoad(useCallback(async () => (await listConversations(request, 'patient')).filter((c) => c.active), [request]), 300_000);
  const doctor = chosen ?? doctors.data?.[0]?.professional_id;
  const slots = useLoad(useCallback(async () => (doctor && day ? listSlots(request, doctor, day) : []), [request, doctor, day]), 60_000);

  async function confirm() {
    if (!doctor || !slot) return;
    setBusy(true);
    await book(request, doctor, slot).then(
      () => setResult('booked'),
      (e: unknown) => setResult(e instanceof TelemedicineError && e.code === 'slot_taken' ? 'taken' : 'failed'),
    );
    setBusy(false);
    setSlot(undefined);
    slots.reload();
    onBooked();
  }

  return (
    <section aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`}>{t.book}</h2>
      <LoadState load={doctors} />
      {doctors.data?.length === 0 && <p>{t.noDoctors}</p>}
      {!!doctors.data?.length && (
        <div className="tele__form">
          <label htmlFor={`${id}-doctor`}>{t.doctor}</label>
          <select
            id={`${id}-doctor`}
            value={doctor}
            onChange={(e) => {
              setChosen(e.target.value);
              setSlot(undefined);
            }}
          >
            {doctors.data.map((c) => (
              <option key={c.id} value={c.professional_id}>
                {c.professional_full_name}, {c.professional_specialty_label}
              </option>
            ))}
          </select>
          <label htmlFor={`${id}-day`}>{t.day}</label>
          <input
            id={`${id}-day`}
            type="date"
            min={today}
            value={day}
            onChange={(e) => {
              setDay(e.target.value);
              setSlot(undefined);
              setResult(undefined);
            }}
          />
          {day && (
            <>
              <LoadState load={slots} />
              {slots.data?.length === 0 && <p>{t.noHours}</p>}
              {!!slots.data?.length && (
                <Choice label={`${t.hours}, ${dayText(day, locale)}`} options={slots.data.map((s) => [s, timeText(s, locale)])} value={slot} onChange={setSlot} />
              )}
            </>
          )}
          <p>{t.video}</p>
          <button type="button" className="tele__primary tele__start" disabled={!slot || busy} onClick={() => void confirm()}>
            {t.confirm}
            {slot && `: ${dateTimeText(slot, locale)}`}
          </button>
          {result && <p role={result === 'booked' ? 'status' : 'alert'}>{t[result]}</p>}
        </div>
      )}
    </section>
  );
}
