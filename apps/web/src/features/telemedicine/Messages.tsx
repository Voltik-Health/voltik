import { useCallback, useEffect, useId, useRef, useState, type FormEvent } from 'react';

import { useCopy, useLocale } from '../i18n/useLocale';
import {
  listConversations, listMessages, listReports, markRead, openReport, otherName, sendMessage,
  type AttachedReport, type Conversation, type Message, type Role, type TelemedicineRequest,
} from './api';
import { dateTimeText, periodText } from './lisbon';
import { LoadState } from './shared';
import './telemedicine.css';
import { useLoad } from './useLoad';

const pt = {
  title: 'Mensagens',
  none: { patient: 'Ainda não tem médicos associados.', professional: 'Ainda não segue nenhum doente.' },
  noMessages: 'Ainda não há mensagens.',
  unread: 'por ler',
  back: 'Voltar às mensagens',
  ended: 'Este acompanhamento terminou. Pode ler as mensagens, mas não enviar novas.',
  urgent: 'A resposta pode demorar um dia útil. Se for urgente, ligue 112.',
  me: 'Eu',
  read: 'Lida',
  report: 'Abrir relatório',
  deleted: 'Relatório apagado',
  write: 'Escrever mensagem',
  attach: 'Anexar um relatório',
  noAttachment: 'Sem relatório',
  noReports: 'Ainda não tem relatórios para anexar.',
  send: 'Enviar',
  notSent: 'A mensagem não foi enviada. Tente outra vez.',
  notOpened: 'Não foi possível abrir o relatório.',
};

const en: typeof pt = {
  title: 'Messages',
  none: { patient: 'You have no doctors yet.', professional: 'You are not following any patient yet.' },
  noMessages: 'There are no messages yet.',
  unread: 'unread',
  back: 'Back to messages',
  ended: 'This follow-up has ended. You can read the messages, but not send new ones.',
  urgent: 'An answer can take a working day. If it is urgent, call 112.',
  me: 'Me',
  read: 'Read',
  report: 'Open report',
  deleted: 'Deleted report',
  write: 'Write a message',
  attach: 'Attach a report',
  noAttachment: 'No report',
  noReports: 'You have no reports to attach yet.',
  send: 'Send',
  notSent: 'The message was not sent. Try again.',
  notOpened: 'The report could not be opened.',
};

const copy = { pt, en };

/** The button that was pressed is gone: whoever uses the keyboard goes on from the new heading. */
const focusOn = (heading: HTMLElement | null) => heading?.focus();

/** The conversations of one side, with what is unread, and the one that is open. */
export function Messages({ request, side }: { request: TelemedicineRequest; side: Role }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const title = useId();
  const [open, setOpen] = useState<Conversation>();
  const [cameBack, setCameBack] = useState(false);
  const list = useLoad(useCallback(() => listConversations(request, side), [request, side]), 60_000);

  if (open)
    return (
      <Thread
        key={open.id}
        request={request}
        conversation={open}
        onBack={() => {
          setOpen(undefined);
          setCameBack(true);
          list.reload();
        }}
      />
    );
  return (
    <section className="tele" aria-labelledby={title}>
      <h2 id={title} tabIndex={-1} ref={cameBack ? focusOn : undefined}>{t.title}</h2>
      <LoadState load={list} />
      {list.data?.length === 0 && <p>{t.none[side]}</p>}
      {!!list.data?.length && (
        <ul className="tele__list">
          {list.data.map((c) => (
            <li key={c.id}>
              <button type="button" className="tele__conversation" onClick={() => setOpen(c)}>
                <strong>{otherName(c)}</strong>
                {c.unread_count > 0 && (
                  <span className="tele__badge">
                    {c.unread_count} {t.unread}
                  </span>
                )}
                <span className="tele__last">{c.last_message?.body ?? t.noMessages}</span>
                {c.last_message && <time dateTime={c.last_message.sent_at}>{dateTimeText(c.last_message.sent_at, locale)}</time>}
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Thread({ request, conversation, onBack }: { request: TelemedicineRequest; conversation: Conversation; onBack: () => void }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const { id: thread, my_role: me, active } = conversation;
  const known = useRef<Message[]>([]);
  const log = useRef<HTMLDivElement>(null);
  const [error, setError] = useState<'notSent' | 'notOpened'>();

  // Only asks for what came after the last message it has. What it shows is read.
  const load = useLoad(
    useCallback(async () => {
      const page = await listMessages(request, thread, known.current.at(-1)?.id);
      const fresh = page.items.filter((m) => known.current.every((k) => k.id !== m.id));
      known.current = [...known.current, ...fresh];
      // If this fails, it stays unread in the list and the next opening tries again.
      if (fresh.some((m) => m.sender_role !== me && !m.read_at)) markRead(request, thread).catch(() => {});
      return { messages: known.current, readUpTo: page.readUpTo };
    }, [request, thread, me]),
    10_000,
  );
  const messages = load.data?.messages;

  useEffect(() => {
    if (log.current) log.current.scrollTop = log.current.scrollHeight;
  }, [messages?.length]);

  const isRead = (m: Message) => !!load.data?.readUpTo && Date.parse(m.sent_at) <= Date.parse(load.data.readUpTo);

  return (
    <section className="tele" aria-labelledby={`${id}-title`}>
      <button type="button" className="tele__start" onClick={onBack}>
        {t.back}
      </button>
      <h2 id={`${id}-title`} tabIndex={-1} ref={focusOn}>{otherName(conversation)}</h2>
      {me === 'patient' && <p>{t.urgent}</p>}
      <LoadState load={load} />
      {messages?.length === 0 && <p>{t.noMessages}</p>}
      {!!messages?.length && (
        // Focusable, so the keyboard can scroll it.
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        <div className="tele__log" role="log" aria-labelledby={`${id}-title`} tabIndex={0} ref={log}>
          {messages.map((m) => (
            <article key={m.id} className={m.sender_role === me ? 'tele__bubble tele__bubble--me' : 'tele__bubble'}>
              <p>
                <span className="sr-only">{m.sender_role === me ? t.me : otherName(conversation)}: </span>
                {m.body}
              </p>
              {m.attached_report && (
                <button type="button" onClick={() => openReport(request, m.attached_report!.id).then(() => setError(undefined), () => setError('notOpened'))}>
                  {t.report}: {periodText(m.attached_report, locale)}
                </button>
              )}
              {!m.attached_report && m.attachment_type !== 'none' && <p>{t.deleted}</p>}
              <small>
                <time dateTime={m.sent_at}>{dateTimeText(m.sent_at, locale)}</time>
                {m.sender_role === me && isRead(m) && ` · ${t.read}`}
              </small>
            </article>
          ))}
        </div>
      )}
      {error && <p role="alert">{t[error]}</p>}
      {active ? (
        <Compose
          request={request}
          canAttach={me === 'patient'}
          onSend={async (body, report) => {
            await sendMessage(request, thread, body, report);
            load.reload();
          }}
          onError={(failed) => setError(failed ? 'notSent' : undefined)}
        />
      ) : (
        <p>{t.ended}</p>
      )}
    </section>
  );
}

type ComposeProps = { request: TelemedicineRequest; canAttach: boolean; onSend: (body: string, reportId?: string) => Promise<void>; onError: (failed: boolean) => void };

function Compose({ request, canAttach, onSend, onError }: ComposeProps) {
  const t = useCopy(copy);
  const locale = useLocale();
  const id = useId();
  const [text, setText] = useState('');
  const [report, setReport] = useState('');
  const [reports, setReports] = useState<AttachedReport[]>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let current = true;
    // Without the list there is nothing to attach, and messages still go.
    if (canAttach) listReports(request).then((r) => current && setReports(r), () => {});
    return () => {
      current = false;
    };
  }, [request, canAttach]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!text.trim() || busy) return;
    setBusy(true);
    try {
      await onSend(text.trim(), report || undefined);
      setText('');
      setReport('');
      onError(false);
    } catch {
      onError(true);
    }
    setBusy(false);
  }

  return (
    <form className="tele__form" onSubmit={(e) => void submit(e)}>
      <label htmlFor={`${id}-text`}>{t.write}</label>
      <textarea id={`${id}-text`} rows={3} maxLength={2000} value={text} onChange={(e) => setText(e.target.value)} />
      {reports?.length === 0 && <p>{t.noReports}</p>}
      {!!reports?.length && (
        <>
          <label htmlFor={`${id}-report`}>{t.attach}</label>
          <select id={`${id}-report`} value={report} onChange={(e) => setReport(e.target.value)}>
            <option value="">{t.noAttachment}</option>
            {reports.map((r) => (
              <option key={r.id} value={r.id}>
                {periodText(r, locale)}
              </option>
            ))}
          </select>
        </>
      )}
      <button type="submit" className="tele__primary tele__start" disabled={!text.trim() || busy}>
        {t.send}
      </button>
    </form>
  );
}
