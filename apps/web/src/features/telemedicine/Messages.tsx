import { Fragment, useCallback, useEffect, useId, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';

import { CheckIcon, ChevronLeftIcon, CloseIcon, FileIcon, InfoIcon, MessageIcon, PaperclipIcon, SendIcon, WarningIcon } from '../../components/icons';
import { useDismiss } from '../../components/useDismiss';
import { useCopy, useLocale } from '../i18n/useLocale';
import {
  listConversations, listMessages, listReports, markRead, openReport, otherName, sendMessage,
  type AttachedReport, type Conversation, type Message, type Role, type TelemedicineRequest,
} from './api';
import { focusOn } from './focus';
import { addDays, dayOf, dayText, fromNowText, periodText, shortDayText, timeText } from './lisbon';
import { smoothly } from './motion';
import { Avatar, Empty, LoadState, PageHead, UnreadBadge } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Mensagens',
  none: { patient: 'Ainda não tem médicos associados', professional: 'Ainda não segue nenhum paciente' },
  noMessages: 'Ainda não há mensagens',
  start: 'Escreva a primeira.',
  choose: 'Escolha uma conversa',
  chooseHint: 'As mensagens aparecem aqui.',
  patient: 'Paciente',
  back: 'Voltar às mensagens',
  ended: 'Este acompanhamento terminou. Pode ler as mensagens, mas não enviar novas.',
  urgent: 'A resposta pode demorar um dia útil. Se for urgente, ligue 112.',
  me: 'Eu',
  read: 'Lida',
  report: 'Abrir relatório',
  reportOf: 'Relatório',
  deleted: 'Relatório apagado',
  write: 'Escrever mensagem',
  attach: 'Anexar um relatório',
  remove: 'Retirar o relatório',
  noReports: 'Ainda não tem relatórios para anexar.',
  send: 'Enviar',
  notSent: 'A mensagem não foi enviada. Tente outra vez.',
  notOpened: 'Não foi possível abrir o relatório.',
};

const en: typeof pt = {
  title: 'Messages',
  none: { patient: 'You have no doctors yet', professional: 'You are not following any patient yet' },
  noMessages: 'There are no messages yet',
  start: 'Write the first one.',
  choose: 'Choose a conversation',
  chooseHint: 'The messages show up here.',
  patient: 'Patient',
  back: 'Back to messages',
  ended: 'This follow-up has ended. You can read the messages, but not send new ones.',
  urgent: 'An answer can take a working day. If it is urgent, call 112.',
  me: 'Me',
  read: 'Read',
  report: 'Open report',
  reportOf: 'Report',
  deleted: 'Deleted report',
  write: 'Write a message',
  attach: 'Attach a report',
  remove: 'Remove the report',
  noReports: 'You have no reports to attach yet.',
  send: 'Send',
  notSent: 'The message was not sent. Try again.',
  notOpened: 'The report could not be opened.',
};

const copy = { pt, en };

type Props = {
  request: TelemedicineRequest;
  side: Role;
  /** The conversation to open first. */
  initial?: string;
};

/**
 * The conversations of one side, and the one that is open beside them (instead
 * of them on a narrow screen). A clinician's only opens when they choose it:
 * that is a recorded read of the patient's data.
 */
export function Messages({ request, side, initial }: Props) {
  const t = useCopy(copy);
  const locale = useLocale();
  const title = useId();
  // Undefined until something is chosen, null after going back to the list.
  const [chosen, setChosen] = useState<string | null | undefined>(initial);
  const [left, setLeft] = useState<string>();
  // What was written and not sent, and the last message seen, by conversation.
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [latest, setLatest] = useState<Record<string, Message>>({});
  const list = useLoad(
    useCallback(async () => ({ today: dayOf(new Date()), items: await listConversations(request, side) }), [request, side]),
    60_000,
  );
  const items = list.data?.items;
  const only = side === 'patient' && items?.length === 1 ? items[0]!.id : undefined;
  const open = items?.find((c) => c.id === (chosen === undefined ? only : chosen));
  const onLatest = useCallback((conversation: string, m: Message) => setLatest((all) => ({ ...all, [conversation]: m })), []);

  function choose(id: string | null) {
    smoothly(() => {
      setLeft(open?.id);
      setChosen(id);
      list.reload();
    });
  }

  return (
    <section className="tele" aria-labelledby={side === 'patient' ? title : undefined} aria-label={side === 'patient' ? undefined : t.title}>
      {side === 'patient' ? (
        <h2 id={title} className="sr-only">
          {t.title}
        </h2>
      ) : (
        <PageHead title={t.title} />
      )}
      <LoadState load={list} />
      {items?.length === 0 && (
        <Empty icon={<MessageIcon />} title={t.none[side]} />
      )}
      {!!items?.length && (
        <div className="tele__split tele__split--chat" data-open={!!open}>
          <ul className="tele__threads">
            {items.map((c) => {
              const seen = latest[c.id];
              const last = seen && (!c.last_message || Date.parse(seen.sent_at) >= Date.parse(c.last_message.sent_at)) ? seen : c.last_message;
              const day = last && dayOf(last.sent_at);
              return (
                <li key={c.id}>
                  <button type="button" aria-current={c.id === open?.id || undefined} ref={chosen === null && c.id === left ? focusOn : undefined} onClick={() => choose(c.id)}>
                    <Avatar name={otherName(c)} />
                    <span className="tele__thread-text">
                      <strong>{otherName(c)}</strong>
                      <span>{last ? `${last.sender_role === side ? `${t.me}: ` : ''}${last.body}` : t.noMessages}</span>
                    </span>
                    <span className="tele__thread-side">
                      {last && <time dateTime={last.sent_at}>{day === list.data!.today ? timeText(last.sent_at, locale) : shortDayText(day!, locale)}</time>}
                      {c.id !== open?.id && <UnreadBadge count={c.unread_count} />}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
          {open ? (
            <Thread
              key={open.id}
              request={request}
              conversation={open}
              focus={chosen !== undefined}
              draft={drafts[open.id] ?? ''}
              onDraft={(text) => setDrafts((all) => ({ ...all, [open.id]: text }))}
              onLatest={onLatest}
              onBack={() => choose(null)}
            />
          ) : (
            <div className="tele__sheet tele__nothing">
              <Empty icon={<MessageIcon />} title={t.choose}>
                {t.chooseHint}
              </Empty>
            </div>
          )}
        </div>
      )}
    </section>
  );
}

type ThreadProps = {
  request: TelemedicineRequest;
  conversation: Conversation;
  focus: boolean;
  draft: string;
  onDraft: (text: string) => void;
  onLatest: (conversation: string, m: Message) => void;
  onBack: () => void;
};

function Thread({ request, conversation, focus, draft, onDraft, onLatest, onBack }: ThreadProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const { id: thread, my_role: me, active } = conversation;
  const known = useRef<Message[]>([]);
  const opened = useRef<number>(undefined);
  const log = useRef<HTMLDivElement>(null);
  const [error, setError] = useState<'notSent' | 'notOpened'>();

  // Only asks for what came after the last message it has. What it shows is read.
  const load = useLoad(
    useCallback(async () => {
      const page = await listMessages(request, thread, known.current.at(-1)?.id);
      const fresh = page.items.filter((m) => known.current.every((k) => k.id !== m.id));
      known.current = [...known.current, ...fresh];
      opened.current ??= known.current.length;
      if (fresh.length) onLatest(thread, fresh.at(-1)!);
      // If this fails, it stays unread in the list and the next opening tries again.
      if (fresh.some((m) => m.sender_role !== me && !m.read_at)) markRead(request, thread).catch(() => {});
      return { today: dayOf(new Date()), messages: known.current, opened: opened.current, readUpTo: page.readUpTo };
    }, [request, thread, me, onLatest]),
    10_000,
  );
  const messages = load.data?.messages;

  useEffect(() => {
    if (log.current) log.current.scrollTop = log.current.scrollHeight;
  }, [messages?.length]);

  const isRead = (m: Message) => !!load.data?.readUpTo && Date.parse(m.sent_at) <= Date.parse(load.data.readUpTo);
  const dayName = (day: string) => (day >= addDays(load.data!.today, -1) ? fromNowText(day, load.data!.today, locale) : dayText(day, locale));

  return (
    <div className="tele__sheet tele__thread">
      <header>
        <button type="button" className="tele__round tele__back" aria-label={t.back} onClick={onBack}>
          <ChevronLeftIcon />
        </button>
        <Avatar name={otherName(conversation)} />
        <div>
          <h2 id={`${id}-title`} tabIndex={-1} ref={focus ? focusOn : undefined}>
            {otherName(conversation)}
          </h2>
          <p>{me === 'patient' ? conversation.professional_specialty_label : t.patient}</p>
        </div>
      </header>
      <LoadState load={load} />
      {messages?.length === 0 && (
        <div className="tele__log">
          <Empty icon={<MessageIcon />} title={t.noMessages}>
            {active && t.start}
          </Empty>
        </div>
      )}
      {!!messages?.length && (
        // Focusable, so the keyboard can scroll it.
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        <div className="tele__log" role="log" aria-labelledby={`${id}-title`} tabIndex={0} ref={log}>
          {messages.map((m, i) => {
            const mine = m.sender_role === me;
            const day = dayOf(m.sent_at);
            return (
              <Fragment key={m.id}>
                {(i === 0 || dayOf(messages[i - 1]!.sent_at) !== day) && <p className="tele__day">{dayName(day)}</p>}
                {/* What arrives or is sent while it is open comes in with a movement. */}
                <article className={`tele__msg${mine ? ' tele__msg--me' : ''}${i >= load.data!.opened ? ' tele__msg--new' : ''}`}>
                  <div className="tele__bubble">
                  <p>
                    <span className="sr-only">{mine ? t.me : otherName(conversation)}: </span>
                    {m.body}
                  </p>
                  {m.attached_report && (
                    <button
                      type="button"
                      className="tele__file"
                      onClick={() => openReport(request, m.attached_report!.id).then(() => setError(undefined), () => setError('notOpened'))}
                    >
                      <FileIcon />
                      <span>
                        <strong>{t.report}</strong>
                        <span className="sr-only">: </span>
                        <span>{periodText(m.attached_report, locale)}</span>
                      </span>
                    </button>
                  )}
                  {!m.attached_report && m.attachment_type !== 'none' && (
                    <p className="tele__file">
                      <FileIcon />
                      {t.deleted}
                    </p>
                  )}
                  </div>
                  <small>
                    <time dateTime={m.sent_at}>{timeText(m.sent_at, locale)}</time>
                    {mine && isRead(m) && (
                      <span>
                        <CheckIcon width={14} height={14} />
                        {t.read}
                      </span>
                    )}
                  </small>
                </article>
              </Fragment>
            );
          })}
        </div>
      )}
      {error && (
        <p role="alert" className="tele__banner tele__banner--risk">
          <WarningIcon />
          {t[error]}
        </p>
      )}
      {me === 'patient' && active && (
        <p className="tele__urgent">
          <InfoIcon width={18} height={18} />
          {t.urgent}
        </p>
      )}
      {active ? (
        <Compose
          request={request}
          canAttach={me === 'patient'}
          text={draft}
          onText={onDraft}
          onSend={async (body, report) => {
            await sendMessage(request, thread, body, report);
            load.reload();
          }}
          onError={(failed) => setError(failed ? 'notSent' : undefined)}
        />
      ) : (
        <p className="tele__ended">{t.ended}</p>
      )}
    </div>
  );
}

type ComposeProps = {
  request: TelemedicineRequest;
  canAttach: boolean;
  text: string;
  onText: (text: string) => void;
  onSend: (body: string, reportId?: string) => Promise<void>;
  onError: (failed: boolean) => void;
};

function Compose({ request, canAttach, text, onText, onSend, onError }: ComposeProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const [report, setReport] = useState<AttachedReport>();
  const [reports, setReports] = useState<AttachedReport[]>();
  const [picking, setPicking] = useState(false);
  const [busy, setBusy] = useState(false);
  const picker = useRef<HTMLDivElement>(null);
  const clip = useRef<HTMLButtonElement>(null);
  const closePicker = useCallback(() => setPicking(false), []);
  useDismiss(picking, closePicker, picker, clip);

  useEffect(() => {
    let current = true;
    // Without the list there is nothing to attach, and messages still go.
    if (canAttach) listReports(request).then((r) => current && setReports(r), () => {});
    return () => {
      current = false;
    };
  }, [request, canAttach]);

  async function submit(e?: FormEvent) {
    e?.preventDefault();
    if (!text.trim() || busy) return;
    setBusy(true);
    try {
      await onSend(text.trim(), report?.id);
      onText('');
      setReport(undefined);
      onError(false);
    } catch {
      onError(true);
    }
    setBusy(false);
  }

  /** Enter sends where there is a keyboard and a mouse; on a phone it makes a new line. */
  function onKeyDown(e: KeyboardEvent) {
    if (e.key !== 'Enter' || e.shiftKey || e.nativeEvent.isComposing || !window.matchMedia('(pointer: fine)').matches) return;
    e.preventDefault();
    void submit();
  }

  return (
    <form className="tele__compose" onSubmit={(e) => void submit(e)}>
      {report && (
        <p className="tele__attached">
          <FileIcon width={18} height={18} />
          <span>
            {t.reportOf}: {periodText(report, locale)}
          </span>
          <button type="button" aria-label={t.remove} onClick={() => setReport(undefined)}>
            <CloseIcon width={18} height={18} />
          </button>
        </p>
      )}
      <div className="tele__pill">
        {canAttach && reports && (
          <div className="tele__picker" ref={picker}>
            <button type="button" className="tele__round" aria-label={t.attach} aria-expanded={picking} aria-controls={`${id}-reports`} ref={clip} onClick={() => setPicking(!picking)}>
              <PaperclipIcon />
            </button>
            <div id={`${id}-reports`} className="tele__menu" hidden={!picking}>
              <p>{t.attach}</p>
              {reports.length === 0 && <p>{t.noReports}</p>}
              <ul>
                {reports.map((r) => (
                  <li key={r.id}>
                    <button
                      type="button"
                      onClick={() => {
                        setReport(r);
                        setPicking(false);
                        clip.current?.focus();
                      }}
                    >
                      <FileIcon />
                      {periodText(r, locale)}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          </div>
        )}
        <label htmlFor={`${id}-text`} className="sr-only">
          {t.write}
        </label>
        <textarea id={`${id}-text`} rows={1} maxLength={2000} placeholder={t.write} value={text} onChange={(e) => onText(e.target.value)} onKeyDown={onKeyDown} />
        <button type="submit" className="tele__round tele__send" aria-label={t.send} disabled={!text.trim() || busy}>
          <SendIcon />
        </button>
      </div>
    </form>
  );
}
