import { useCallback, useId, useState } from 'react';

import { CalendarIcon, CheckIcon, ClockIcon, MessageIcon, PlusIcon, UsersIcon, VideoIcon, WarningIcon } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import { cancelConsultation, listConsultations, listConversations, type Consultation, type Conversation, type TelemedicineRequest } from './api';
import { Booking } from './Booking';
import { dateTimeText, dayOf, dayText, fromNowText, hoursText, tileText, timeText } from './lisbon';
import { Messages } from './Messages';
import { Avatar, CancelButton, Choice, Empty, LoadState, PageHead, StatusChip, UnreadBadge } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Médico',
  sub: 'Consultas por vídeo e mensagens com quem o acompanha.',
  tabs: { visits: 'Consultas', messages: 'Mensagens' },
  book: 'Marcar consulta',
  booked: 'Consulta marcada:',
  next: 'Próximas consultas',
  noNext: 'Não tem consultas marcadas',
  noNextHint: 'Marque uma consulta por vídeo com quem o acompanha. Não precisa de sair de casa.',
  past: 'Consultas anteriores',
  video: 'Por vídeo',
  join: 'Entrar na consulta',
  open: 'A sala está aberta. Já pode entrar.',
  joinFrom: 'Pode entrar a partir das',
  notes: 'Notas do médico',
  notCancelled: 'Não foi possível desmarcar. Tente outra vez.',
  team: 'Quem o acompanha',
  noDoctors: 'Ainda não tem médicos associados',
  noDoctorsHint: 'Só pode marcar consultas com quem o acompanha na Voltik.',
  write: 'Mensagens com',
  how: 'Como funciona',
  steps: ['As consultas são por vídeo, no browser. Não precisa de instalar nada.', 'A sala abre 10 minutos antes da hora marcada.', 'As horas são as de Portugal continental.'],
};

const en: typeof pt = {
  title: 'Doctor',
  sub: 'Video consultations and messages with those who follow you.',
  tabs: { visits: 'Consultations', messages: 'Messages' },
  book: 'Book a consultation',
  booked: 'Consultation booked:',
  next: 'Next consultations',
  noNext: 'You have no consultations booked',
  noNextHint: 'Book a video consultation with those who follow you. You do not need to leave home.',
  past: 'Past consultations',
  video: 'By video',
  join: 'Join the consultation',
  open: 'The room is open. You can join now.',
  joinFrom: 'You can join from',
  notes: 'Notes from the doctor',
  notCancelled: 'It could not be cancelled. Try again.',
  team: 'Who follows you',
  noDoctors: 'You have no doctors yet',
  noDoctorsHint: 'You can only book with those who follow you on Voltik.',
  write: 'Messages with',
  how: 'How it works',
  steps: ['Consultations are by video, in the browser. There is nothing to install.', 'The room opens 10 minutes before the time you booked.', 'Times are those of mainland Portugal.'],
};

const copy = { pt, en };

/** The patient's "Médico" page: consultations, booking, and messages with the reports they attach. */
export function PatientDoctor({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const [tab, setTab] = useState<'visits' | 'messages'>('visits');
  const [thread, setThread] = useState<string>();
  const [booking, setBooking] = useState(false);
  const [cameBack, setCameBack] = useState(false);
  const [booked, setBooked] = useState<string>();
  // One conversation per doctor who follows the patient: it is also the list of doctors.
  const doctors = useLoad(useCallback(async () => (await listConversations(request, 'patient')).filter((c) => c.active), [request]), 60_000);

  function leaveBooking(at?: string) {
    setBooking(false);
    setCameBack(true);
    setBooked(at);
  }

  function show(next: typeof tab, conversation?: string) {
    setTab(next);
    setThread(conversation);
    setBooked(undefined);
    doctors.reload(); // what was unread may have been read
  }

  if (booking && doctors.data?.length) return <Booking request={request} doctors={doctors.data} onBack={() => leaveBooking()} onBooked={leaveBooking} />;
  return (
    <div className="tele">
      <PageHead title={t.title} sub={t.sub} focus={cameBack}>
        {!!doctors.data?.length && (
          <button type="button" className="button button--compact button--start" onClick={() => setBooking(true)}>
            <PlusIcon />
            {t.book}
          </button>
        )}
      </PageHead>
      {booked && (
        <p role="status" className="tele__banner tele__banner--ok">
          <CheckIcon />
          <span>
            <strong>{t.booked}</strong> {dateTimeText(booked, locale)}
          </span>
        </p>
      )}
      <Choice
        label={t.title}
        options={[
          { id: 'visits', text: t.tabs.visits },
          { id: 'messages', text: t.tabs.messages, unread: tab === 'visits' ? doctors.data?.reduce((n, c) => n + c.unread_count, 0) : 0 },
        ]}
        value={tab}
        onChange={(next) => show(next)}
      />
      {tab === 'messages' ? (
        <Messages request={request} side="patient" initial={thread} />
      ) : (
        <div className="tele__cols">
          <Visits request={request} />
          <aside className="tele__stack">
            <Team doctors={doctors} onWrite={(c) => show('messages', c.id)} />
            <section className="tele__card tele__how">
              <h2>{t.how}</h2>
              <ul>
                {[VideoIcon, ClockIcon, CalendarIcon].map((Icon, i) => (
                  <li key={i}>
                    <Icon />
                    {t.steps[i]}
                  </li>
                ))}
              </ul>
            </section>
          </aside>
        </div>
      )}
    </div>
  );
}

type TeamProps = { doctors: { data?: Conversation[]; failed: boolean; reload: () => void }; onWrite: (c: Conversation) => void };

function Team({ doctors, onWrite }: TeamProps) {
  const t = useCopy(copy);
  const id = useId();
  return (
    <section className="tele__card" aria-labelledby={id}>
      <h2 id={id}>{t.team}</h2>
      <LoadState load={doctors} />
      {doctors.data?.length === 0 && (
        <Empty icon={<UsersIcon />} title={t.noDoctors}>
          {t.noDoctorsHint}
        </Empty>
      )}
      <ul className="tele__people">
        {doctors.data?.map((c) => (
          <li key={c.id}>
            <Avatar name={c.professional_full_name} />
            <div>
              <strong>{c.professional_full_name}</strong>
              <span>{c.professional_specialty_label}</span>
            </div>
            <button type="button" className="icon-button tele__write" onClick={() => onWrite(c)}>
              <span className="sr-only">
                {t.write} {c.professional_full_name}
              </span>
              <MessageIcon />
              <UnreadBadge count={c.unread_count} />
            </button>
          </li>
        ))}
      </ul>
    </section>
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
      return { today: dayOf(new Date(now)), next: all.filter(ahead), past: all.filter((c) => !ahead(c)).reverse() };
    }, [request]),
    30_000,
  );

  function cancel(c: Consultation) {
    cancelConsultation(request, c.id)
      .then(() => setFailed(false), () => setFailed(true))
      .finally(visits.reload);
  }

  return (
    <div className="tele__stack">
      <section aria-labelledby={`${id}-next`}>
        <h2 id={`${id}-next`}>{t.next}</h2>
        <LoadState load={visits} />
        {failed && (
          <p role="alert" className="tele__banner tele__banner--risk">
            <WarningIcon />
            {t.notCancelled}
          </p>
        )}
        {visits.data?.next.length === 0 && (
          <div className="tele__card">
            <Empty icon={<CalendarIcon />} title={t.noNext}>
              {t.noNextHint}
            </Empty>
          </div>
        )}
        <ul className="tele__list">
          {visits.data?.next.map((c) => (
            <NextVisit key={c.id} visit={c} today={visits.data!.today} onCancel={() => cancel(c)} />
          ))}
        </ul>
      </section>
      {!!visits.data?.past.length && (
        <section aria-labelledby={`${id}-past`}>
          <h2 id={`${id}-past`}>{t.past}</h2>
          <ul className="tele__rows">
            {visits.data.past.map((c) => (
              <li key={c.id}>
                <div className="tele__row">
                  <Avatar name={c.professional_full_name} size="sm" />
                  <div className="tele__row-text">
                    <h3>{c.professional_full_name}</h3>
                    <time dateTime={c.scheduled_at}>{dateTimeText(c.scheduled_at, locale)}</time>
                  </div>
                  {(c.status === 'completed' || c.status === 'no_show') && <StatusChip status={c.status} />}
                </div>
                {c.clinical_notes && (
                  <div className="tele__notes">
                    <strong>{t.notes}</strong>
                    <p>{c.clinical_notes}</p>
                  </div>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

/** A consultation to come. The first of the list is drawn larger, and the open room stands out. */
function NextVisit({ visit: c, today, onCancel }: { visit: Consultation; today: string; onCancel: () => void }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const day = dayOf(c.scheduled_at);
  const tile = tileText(day, locale);
  return (
    <li className={c.join_url ? 'tele__card tele__visit tele__visit--open' : 'tele__card tele__visit'}>
      <div className="tele__visit-main">
        <div className="tele__tile" aria-hidden>
          <span>{tile.month}</span>
          <strong>{tile.number}</strong>
          <span>{tile.weekday}</span>
        </div>
        <div className="tele__visit-text">
          <p className="tele__when">{fromNowText(day, today, locale)}</p>
          <h3>{c.professional_full_name}</h3>
          <p>{c.professional_specialty_label}</p>
          <p className="tele__facts">
            <time dateTime={c.scheduled_at}>
              <span className="sr-only">{dayText(day, locale)}, </span>
              <ClockIcon />
              {hoursText(c.scheduled_at, c.duration_minutes, locale)}
            </time>
            <span>
              <VideoIcon />
              {t.video}
            </span>
          </p>
        </div>
      </div>
      <div className="tele__visit-foot">
        {c.join_url ? (
          <>
            <p className="tele__live">{t.open}</p>
            <a className="button button--large tele__join" href={c.join_url} target="_blank" rel="noopener noreferrer">
              <VideoIcon />
              {t.join}
            </a>
          </>
        ) : (
          <>
            <p>
              {t.joinFrom} {timeText(c.join_opens_at, locale)}.
            </p>
            <CancelButton disabled={c.status !== 'scheduled'} onCancel={onCancel} />
          </>
        )}
      </div>
    </li>
  );
}
