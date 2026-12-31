import { useCallback, useId, useState, type ReactNode } from 'react';
import { Link } from 'react-router';

import { CalendarIcon, CheckIcon, ClockIcon, MessageIcon, PlusIcon, UsersIcon, VideoIcon, WarningIcon } from '../../components/icons';
import { useCopy, useLocale } from '../i18n/useLocale';
import { cancelConsultation, listConsultations, listConversations, type Consultation, type Conversation, type TelemedicineRequest } from './api';
import { Booking } from './Booking';
import { dateTimeText, dayOf, dayText, fromNowText, hoursText, tileText, timeText } from './lisbon';
import { Messages } from './Messages';
import { smoothly } from './motion';
import { Avatar, CancelButton, Choice, Empty, LoadState, PageHead, StatusChip, UnreadBadge } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Médico',
  tabs: { visits: 'Consultas', messages: 'Mensagens' },
  book: 'Marcar consulta',
  another: 'Marcar outra consulta',
  booked: 'Consulta marcada:',
  next: 'Próxima consulta',
  later: 'Consultas seguintes',
  at: 'às',
  ready: 'A sala está aberta',
  noNext: 'Não tem consultas marcadas',
  noNextHint: 'Fale por vídeo com quem o acompanha, sem sair de casa. Não precisa de instalar nada.',
  past: 'Consultas anteriores',
  join: 'Entrar na consulta',
  joinFrom: 'Pode entrar a partir das',
  notes: 'Notas do médico',
  notCancelled: 'Não foi possível desmarcar. Tente outra vez.',
  team: 'Quem o acompanha',
  noDoctors: 'Ainda não tem médicos associados',
  noDoctorsHint: 'Convide quem o acompanha para marcar consultas e trocar mensagens. Só quem convidar vê os seus dados.',
  invite: 'Convidar um profissional',
  write: 'Mensagem',
  writeTo: 'para',
  bookShort: 'Marcar',
  bookWith: 'consulta com',
};

const en: typeof pt = {
  title: 'Doctor',
  tabs: { visits: 'Consultations', messages: 'Messages' },
  book: 'Book a consultation',
  another: 'Book another one',
  booked: 'Consultation booked:',
  next: 'Next consultation',
  later: 'After that',
  at: 'at',
  ready: 'The room is open',
  noNext: 'You have no consultations booked',
  noNextHint: 'Talk by video with those who follow you, without leaving home. There is nothing to install.',
  past: 'Past consultations',
  join: 'Join the consultation',
  joinFrom: 'You can join from',
  notes: 'Notes from the doctor',
  notCancelled: 'It could not be cancelled. Try again.',
  team: 'Who follows you',
  noDoctors: 'You have no doctors yet',
  noDoctorsHint: 'Invite those who follow you to book consultations and exchange messages. Only the people you invite see your data.',
  invite: 'Invite a professional',
  write: 'Message',
  writeTo: 'to',
  bookShort: 'Book',
  bookWith: 'a consultation with',
};

const copy = { pt, en };

/** The patient's "Médico" page: the next consultation, booking, and messages with the reports they attach. */
export function PatientDoctor({ request }: { request: TelemedicineRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const [tab, setTab] = useState<'visits' | 'messages'>('visits');
  const [thread, setThread] = useState<string>();
  // Who to book with, by professional: '' while nobody was chosen yet.
  const [booking, setBooking] = useState<string>();
  const [cameBack, setCameBack] = useState(false);
  const [booked, setBooked] = useState<string>();
  // One conversation per doctor who follows the patient: it is also the list of doctors.
  const doctors = useLoad(useCallback(async () => (await listConversations(request, 'patient')).filter((c) => c.active), [request]), 60_000);

  const startBooking = (professional = '') => smoothly(() => setBooking(professional));
  const leaveBooking = (at?: string) =>
    smoothly(() => {
      setBooking(undefined);
      setCameBack(true);
      setBooked(at);
    });
  const show = (next: typeof tab, conversation?: string) =>
    smoothly(() => {
      setTab(next);
      setThread(conversation);
      setBooked(undefined);
      doctors.reload(); // what was unread may have been read
    });

  if (booking !== undefined && doctors.data?.length)
    return <Booking request={request} doctors={doctors.data} initial={booking} onBack={() => leaveBooking()} onBooked={leaveBooking} />;
  return (
    <div className="tele">
      <PageHead title={t.title} focus={cameBack}>
        <Choice
          label={t.title}
          options={[
            { id: 'visits', text: t.tabs.visits },
            { id: 'messages', text: t.tabs.messages, unread: tab === 'visits' ? doctors.data?.reduce((n, c) => n + c.unread_count, 0) : 0 },
          ]}
          value={tab}
          onChange={(next) => show(next)}
        />
      </PageHead>
      {booked && (
        <p role="status" className="tele__banner tele__banner--ok">
          <CheckIcon />
          <span>
            <strong>{t.booked}</strong> {dateTimeText(booked, locale)}
          </span>
        </p>
      )}
      {tab === 'messages' ? (
        <Messages request={request} side="patient" initial={thread} />
      ) : (
        <Visits request={request} onBook={doctors.data?.length ? startBooking : undefined}>
          <Team doctors={doctors} onWrite={(c) => show('messages', c.id)} onBook={startBooking} />
        </Visits>
      )}
    </div>
  );
}

type TeamProps = {
  doctors: { data?: Conversation[]; failed: boolean; reload: () => void };
  onWrite: (c: Conversation) => void;
  onBook: (professional: string) => void;
};

function Team({ doctors, onWrite, onBook }: TeamProps) {
  const t = useCopy(copy);
  const id = useId();
  return (
    <section className="tele__block tele__team" aria-labelledby={id}>
      <h2 id={id}>{t.team}</h2>
      <LoadState load={doctors} />
      {doctors.data?.length === 0 && (
        <Empty
          icon={<UsersIcon />}
          title={t.noDoctors}
          action={
            <Link className="button" to="/portal/paciente/perfil/equipa">
              {t.invite}
            </Link>
          }
        >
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
            <div className="tele__pair">
              <button type="button" className="button button--compact button--soft" onClick={() => onWrite(c)}>
                <MessageIcon />
                <span>
                  {t.write}{' '}
                  <span className="sr-only">
                    {t.writeTo} {c.professional_full_name}
                  </span>
                </span>
                <UnreadBadge count={c.unread_count} />
              </button>
              <button type="button" className="button button--compact button--soft" onClick={() => onBook(c.professional_id)}>
                <CalendarIcon />
                <span>
                  {t.bookShort}{' '}
                  <span className="sr-only">
                    {t.bookWith} {c.professional_full_name}
                  </span>
                </span>
              </button>
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}

function Visits({ request, onBook, children }: { request: TelemedicineRequest; onBook?: () => void; children: ReactNode }) {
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
  const [first, ...later] = visits.data?.next ?? [];
  const today = visits.data?.today ?? '';

  function cancel(c: Consultation) {
    cancelConsultation(request, c.id)
      .then(() => setFailed(false), () => setFailed(true))
      .finally(visits.reload);
  }

  return (
    <>
      {failed && (
        <p role="alert" className="tele__banner tele__banner--risk">
          <WarningIcon />
          {t.notCancelled}
        </p>
      )}
      <LoadState load={visits} tall />
      <div className="tele__visits">
        {/* Without a doctor there is nothing to book: the page is the way to invite one. */}
        {visits.data && (first || onBook) && (
          <section className="tele__sheet tele__next" aria-labelledby={`${id}-next`}>
            <h2 id={`${id}-next`}>{t.next}</h2>
            {first ? <NextVisit key={first.id} visit={first} today={today} onCancel={() => cancel(first)} onBook={onBook} /> : <NoVisit onBook={onBook} />}
          </section>
        )}
        {!!later.length && (
          <section className="tele__block" aria-labelledby={`${id}-later`}>
            <h2 id={`${id}-later`}>{t.later}</h2>
            <ul className="tele__rows">
              {later.map((c) => (
                <LaterVisit key={c.id} visit={c} today={today} onCancel={() => cancel(c)} />
              ))}
            </ul>
          </section>
        )}
        {children}
        {!!visits.data?.past.length && (
          <section className="tele__block" aria-labelledby={`${id}-past`}>
            <h2 id={`${id}-past`}>{t.past}</h2>
            <ul className="tele__rows">
              {visits.data.past.map((c) => (
                <li key={c.id}>
                  <Tile day={dayOf(c.scheduled_at)} />
                  <div className="tele__row-text">
                    <h3>{c.professional_full_name}</h3>
                    <time dateTime={c.scheduled_at}>{dateTimeText(c.scheduled_at, locale)}</time>
                  </div>
                  {(c.status === 'completed' || c.status === 'no_show') && <StatusChip status={c.status} />}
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
    </>
  );
}

function NoVisit({ onBook }: { onBook?: () => void }) {
  const t = useCopy(copy);
  return (
    <>
      <p className="tele__when">{t.noNext}</p>
      <p>{t.noNextHint}</p>
      {onBook && (
        <div className="tele__next-actions">
          <button type="button" className="button button--large" onClick={() => onBook()}>
            <PlusIcon />
            {t.book}
          </button>
        </div>
      )}
    </>
  );
}

/** The consultation that comes next: when, with whom, and the way in as soon as the room opens. */
function NextVisit({ visit: c, today, onCancel, onBook }: { visit: Consultation; today: string; onCancel: () => void; onBook?: () => void }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const day = dayOf(c.scheduled_at);
  return (
    <>
      <p className="tele__when">{c.join_url ? t.ready : `${fromNowText(day, today, locale)}, ${t.at} ${timeText(c.scheduled_at, locale)}`}</p>
      <div className="tele__person">
        <Avatar name={c.professional_full_name} />
        <div>
          <h3>{c.professional_full_name}</h3>
          <span>{c.professional_specialty_label}</span>
        </div>
      </div>
      <ul className="tele__facts">
        <li>
          <CalendarIcon />
          <span>{dayText(day, locale)}</span>
        </li>
        <li>
          <ClockIcon />
          <time dateTime={c.scheduled_at}>{hoursText(c.scheduled_at, c.duration_minutes, locale)}</time>
        </li>
        {!c.join_url && (
          <li>
            <VideoIcon />
            {t.joinFrom} {timeText(c.join_opens_at, locale)}
          </li>
        )}
      </ul>
      <div className="tele__next-actions">
        {c.join_url ? (
          <a className="button button--large tele__join" href={c.join_url} target="_blank" rel="noopener noreferrer">
            <VideoIcon />
            {t.join}
          </a>
        ) : (
          <>
            {onBook && (
              <button type="button" className="button button--large" onClick={() => onBook()}>
                <PlusIcon />
                {t.another}
              </button>
            )}
            <CancelButton disabled={c.status !== 'scheduled'} onCancel={onCancel} />
          </>
        )}
      </div>
    </>
  );
}

function LaterVisit({ visit: c, today, onCancel }: { visit: Consultation; today: string; onCancel: () => void }) {
  const locale = useLocale();
  const day = dayOf(c.scheduled_at);
  return (
    <li>
      <Tile day={day} />
      <div className="tele__row-text">
        <h3>{c.professional_full_name}</h3>
        <time dateTime={c.scheduled_at}>
          <span className="sr-only">{dayText(day, locale)}, </span>
          {fromNowText(day, today, locale)}, {hoursText(c.scheduled_at, c.duration_minutes, locale)}
        </time>
      </div>
      <CancelButton disabled={c.status !== 'scheduled'} onCancel={onCancel} />
    </li>
  );
}

function Tile({ day }: { day: string }) {
  const tile = tileText(day, useLocale());
  return (
    <div className="tele__tile" aria-hidden>
      <strong>{tile.number}</strong>
      <span>{tile.month}</span>
    </div>
  );
}
