import { useCallback, useId, useState } from 'react';

import { CalendarIcon, ChevronLeftIcon, ChevronRightIcon, ClockIcon, VideoIcon, WarningIcon } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import { book, listSlots, TelemedicineError, type Conversation, type TelemedicineRequest } from './api';
import { addDays, dayOf, dayText, hoursText, minuteOf, mondayOf, shortRangeText, timeText } from './lisbon';
import { Avatar, DayFace, Empty, LoadState, PageHead } from './shared';
import { useLoad } from './useLoad';

const MINUTES = 30; // every slot of the API
const DAYS_AHEAD = 28; // the API has no free times after them

const pt = {
  title: 'Marcar consulta',
  doctor: 'Com quem',
  day: 'Dia',
  before: 'Semana anterior',
  after: 'Semana seguinte',
  hours: 'Hora',
  morning: 'Manhã',
  afternoon: 'Tarde',
  noHours: 'Não há horas livres neste dia',
  noHoursHint: 'Escolha outro dia.',
  summary: 'A sua consulta',
  choose: 'Escolha uma hora',
  video: 'Por vídeo, 30 minutos',
  zone: 'À hora de Portugal continental.',
  confirm: 'Confirmar consulta',
  taken: 'Essa hora já não está livre. Escolha outra.',
  limit: 'Já tem 3 consultas marcadas. Desmarque uma para marcar outra.',
  failed: 'Não foi possível marcar. Tente outra vez.',
};

const en: typeof pt = {
  title: 'Book a consultation',
  doctor: 'Who with',
  day: 'Day',
  before: 'Previous week',
  after: 'Next week',
  hours: 'Time',
  morning: 'Morning',
  afternoon: 'Afternoon',
  noHours: 'There are no free times on this day',
  noHoursHint: 'Choose another day.',
  summary: 'Your consultation',
  choose: 'Choose a time',
  video: 'By video, 30 minutes',
  zone: 'At the time of mainland Portugal.',
  confirm: 'Confirm consultation',
  taken: 'That time is no longer free. Choose another one.',
  limit: 'You already have 3 consultations booked. Cancel one to book another.',
  failed: 'It could not be booked. Try again.',
};

const copy = { pt, en };

/** What the person reads for each error of the API; for the others, `failed`. */
const ERRORS: Record<string, 'taken' | 'limit'> = { slot_taken: 'taken', consultation_limit_reached: 'limit' };

/** The first day that can still have free times: consultations are on weekdays, and the last one starts at 16:30. */
function firstDay(now: Date): string {
  const today = dayOf(now);
  const day = minuteOf(now) < 16 * 60 + 30 ? today : addDays(today, 1);
  const monday = mondayOf(day);
  return day > addDays(monday, 4) ? addDays(monday, 7) : day;
}

type Props = { request: TelemedicineRequest; doctors: Conversation[]; /** The professional chosen before getting here. */ initial?: string; onBack: () => void; onBooked: (at: string) => void };

/** Three choices on the left. On the right, always in sight, the consultation that comes out of them. */
export function Booking({ request, doctors, initial, onBack, onBooked }: Props) {
  const t = useCopy(copy);
  const id = useId();
  const locale = useLocale();
  const [chosen, setChosen] = useState(initial);
  const [first] = useState(() => firstDay(new Date()));
  const [last] = useState(() => addDays(dayOf(new Date()), DAYS_AHEAD));
  const [day, setDay] = useState(first);
  const [slot, setSlot] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<'taken' | 'limit' | 'failed'>();
  const doctor = doctors.find((d) => d.professional_id === chosen) ?? doctors[0]!;
  const professional = doctor.professional_id;
  const slots = useLoad(useCallback(() => listSlots(request, professional, day), [request, professional, day]), 60_000);
  const monday = mondayOf(day);
  const isMorning = (s: string) => minuteOf(s) < 12 * 60;

  function pickDay(next: string) {
    setDay(next < first ? first : next > last ? last : next);
    setSlot(undefined);
    setError(undefined);
  }

  async function confirm() {
    if (!slot) return;
    setBusy(true);
    try {
      onBooked((await book(request, professional, slot)).scheduled_at);
    } catch (e) {
      setError((e instanceof TelemedicineError && ERRORS[e.code]) || 'failed');
      setBusy(false);
      setSlot(undefined);
      slots.reload();
    }
  }

  return (
    <div className="tele">
      <PageHead title={t.title} onBack={onBack} focus />
      <div className="tele__booking">
        <div className="tele__stack">
          <section aria-labelledby={`${id}-doctor`}>
            <h2 id={`${id}-doctor`}>{t.doctor}</h2>
            <div className="tele__doctors" role="group" aria-labelledby={`${id}-doctor`}>
              {doctors.map((d) => (
                <button
                  key={d.id}
                  type="button"
                  aria-pressed={d === doctor}
                  onClick={() => {
                    setChosen(d.professional_id);
                    setSlot(undefined);
                    setError(undefined);
                  }}
                >
                  <Avatar name={d.professional_full_name} />
                  <span>
                    <strong>{d.professional_full_name}</strong>
                    <span>{d.professional_specialty_label}</span>
                  </span>
                </button>
              ))}
            </div>
          </section>
          <section aria-labelledby={`${id}-day`}>
            <div className="tele__section-head">
              <h2 id={`${id}-day`}>{t.day}</h2>
              <span aria-live="polite">{shortRangeText(monday, addDays(monday, 4), locale)}</span>
              <button type="button" className="tele__round" aria-label={t.before} disabled={monday <= mondayOf(first)} onClick={() => pickDay(addDays(monday, -7))}>
                <ChevronLeftIcon />
              </button>
              <button type="button" className="tele__round" aria-label={t.after} disabled={addDays(monday, 7) > last} onClick={() => pickDay(addDays(monday, 7))}>
                <ChevronRightIcon />
              </button>
            </div>
            <div className="tele__days" role="group" aria-labelledby={`${id}-day`}>
              {[0, 1, 2, 3, 4].map((i) => {
                const d = addDays(monday, i);
                return (
                  <button key={d} type="button" aria-pressed={d === day} disabled={d < first || d > last} onClick={() => pickDay(d)}>
                    <DayFace day={d} month />
                  </button>
                );
              })}
            </div>
          </section>
          <section aria-labelledby={`${id}-hours`}>
            <h2 id={`${id}-hours`}>{t.hours}</h2>
            <LoadState load={slots} />
            {slots.data?.length === 0 && (
              <Empty icon={<ClockIcon />} title={t.noHours}>
                {t.noHoursHint}
              </Empty>
            )}
            {([['morning', isMorning], ['afternoon', (s: string) => !isMorning(s)]] as const).map(([part, belongs]) => {
              const hours = slots.data?.filter(belongs) ?? [];
              return (
                !!hours.length && (
                  <div key={part} className="tele__part" role="group" aria-labelledby={`${id}-${part}`}>
                    <h3 id={`${id}-${part}`}>{t[part]}</h3>
                    <div className="tele__slots">
                      {hours.map((s) => (
                        <button
                          key={s}
                          type="button"
                          aria-pressed={s === slot}
                          onClick={() => {
                            setSlot(s);
                            setError(undefined);
                          }}
                        >
                          {timeText(s, locale)}
                        </button>
                      ))}
                    </div>
                  </div>
                )
              );
            })}
          </section>
        </div>
        <aside className="tele__sheet tele__summary" aria-labelledby={`${id}-summary`}>
          <h2 id={`${id}-summary`}>{t.summary}</h2>
          <div className="tele__person">
            <Avatar name={doctor.professional_full_name} />
            <div>
              <strong>{doctor.professional_full_name}</strong>
              <span>{doctor.professional_specialty_label}</span>
            </div>
          </div>
          <ul>
            <li>
              <CalendarIcon />
              <span>{dayText(day, locale)}</span>
            </li>
            <li>
              <ClockIcon />
              {slot ? <strong>{hoursText(slot, MINUTES, locale)}</strong> : t.choose}
            </li>
            <li>
              <VideoIcon />
              {t.video}
            </li>
          </ul>
          {error && (
            <p role="alert" className="tele__banner tele__banner--risk">
              <WarningIcon />
              {t[error]}
            </p>
          )}
          <button type="button" className="button button--large" disabled={!slot || busy} aria-busy={busy} onClick={() => void confirm()}>
            {t.confirm}
          </button>
          <p className="tele__fine">{t.zone}</p>
        </aside>
      </div>
    </div>
  );
}
