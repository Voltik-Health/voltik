import { useEffect, useId, useState, type FormEvent } from 'react';

import { useCopy, useLocale } from '../i18n/useLocale';
import { ask, hasConsent, IrisError, rate, setConsent, type IrisMessage, type IrisRating, type IrisRequest } from './api';
import './iris.css';

const pt = {
  title: 'Iris',
  subtitle: 'Assistente da Voltik',
  loading: 'A abrir a Iris…',
  consent: {
    title: 'Antes de falar com a Iris',
    what: 'Para responder, a Iris lê os seus valores de glicemia, os hidratos das refeições, a insulina, a atividade e a data da próxima consulta.',
    who: 'As respostas são escritas pelo Google Gemini, uma inteligência artificial fora da Voltik. Recebe só números e a sua pergunta, sem o seu nome, email, data de nascimento ou notas.',
    kept: 'As perguntas, tal como as escreve, e as respostas ficam guardadas na sua conta da Voltik, mesmo que retire a autorização. Ainda não é possível apagá-las aqui.',
    names: 'Não escreva nomes ou contactos de outras pessoas nas perguntas.',
    also: 'A mesma autorização serve para analisar as fotos das refeições e resumir os relatórios. Pode retirá-la quando quiser, no fim desta página.',
    accept: 'Autorizo e quero começar',
    withdraw: 'Retirar autorização',
  },
  hello: 'Olá. Posso resumir os seus registos e responder a perguntas sobre eles. O que quer saber?',
  suggestions: ['Como correu a semana?', 'Quando foi o último valor baixo?', 'Quando é a consulta?'],
  question: 'Escrever à Iris',
  send: 'Enviar',
  typing: 'A Iris está a escrever…',
  you: 'Eu',
  rate: 'Esta resposta ajudou?',
  rated: 'Obrigado pela sua opinião.',
  ratings: { helpful: 'Sim', not_helpful: 'Não', incorrect: 'Está errada' },
  urgent: 'Meça já com uma picada. Se estiver baixo, siga o seu plano.',
  worse: 'Se piorar, se sentir que vai desmaiar ou se estiver sozinho e com medo:',
  call: 'Ligar 112',
  retry: 'Tentar outra vez',
  tooMany: 'Já fez muitas perguntas nesta hora. Tente mais tarde.',
  failed: 'Não foi possível agora. Tente daqui a pouco.',
};

const en: typeof pt = {
  title: 'Iris',
  subtitle: 'Voltik assistant',
  loading: 'Opening Iris…',
  consent: {
    title: 'Before you talk to Iris',
    what: 'To answer, Iris reads your glucose values, the carbs in your meals, your insulin, your activity and the date of your next appointment.',
    who: 'The answers are written by Google Gemini, an artificial intelligence outside Voltik. It only gets numbers and your question, without your name, email, birth date or notes.',
    kept: 'Your questions, just as you write them, and the answers are kept in your Voltik account, even if you take back your consent. It is not possible to delete them here yet.',
    names: 'Do not write names or contacts of other people in your questions.',
    also: 'The same consent is used to analyse meal photos and sum up reports. You can take it back at any time, at the end of this page.',
    accept: 'I agree, let’s start',
    withdraw: 'Take back consent',
  },
  hello: 'Hello. I can sum up your records and answer questions about them. What would you like to know?',
  suggestions: ['How was my week?', 'When was my last low value?', 'When is my appointment?'],
  question: 'Write to Iris',
  send: 'Send',
  typing: 'Iris is typing…',
  you: 'Me',
  rate: 'Did this answer help?',
  rated: 'Thank you for telling us.',
  ratings: { helpful: 'Yes', not_helpful: 'No', incorrect: 'It is wrong' },
  urgent: 'Measure now with a finger-prick. If it is low, follow your plan.',
  worse: 'If you get worse, feel you may faint, or are alone and scared:',
  call: 'Call 112',
  retry: 'Try again',
  tooMany: 'You have asked a lot of questions this hour. Try again later.',
  failed: 'It is not possible right now. Try again in a moment.',
};

const copy = { pt, en };
// Words that mean "I am unwell now", the same as in the Android app (Doctor.kt).
// Checked here, so the 112 shows at once whatever the API or Gemini answer (SRS UC124).
const UNWELL =
  /não me sinto|nao me sinto|sinto-me mal|sinto me mal|estou mal|a tremer|tremores|tont(o|a|ura)|desmai|suores|confus[oa]|don.?t feel|do not feel|feel(ing)? (bad|unwell|sick|ill|faint|dizzy)|shaking|shaky|dizzy|fainting|sweating|unwell/i;
const RATINGS: IrisRating[] = ['helpful', 'not_helpful', 'incorrect'];

/** The chat with Iris: the consent first, suggested questions, answers that can be rated. */
export function IrisChat({ request }: { request: IrisRequest }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const field = useId();
  const [consent, setHasConsent] = useState<boolean>();
  const [messages, setMessages] = useState<(IrisMessage & { urgent?: boolean })[]>([]);
  const [pending, setPending] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [text, setText] = useState('');
  const [error, setError] = useState<'failed' | 'tooMany'>();
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let current = true;
    hasConsent(request).then(
      (ok) => current && setHasConsent(ok),
      () => current && setError('failed'),
    );
    return () => {
      current = false;
    };
  }, [request, attempt]);

  function failed(e: unknown) {
    const code = e instanceof IrisError ? e.code : '';
    if (code === 'consent_required') changedConsent(false);
    else setError(code === 'rate_limited' ? 'tooMany' : 'failed');
  }

  function changedConsent(on: boolean) {
    setHasConsent(on);
    if (!on) setMessages([]);
  }

  async function change(on: boolean) {
    setBusy(true);
    setError(undefined);
    await setConsent(request, on).then(() => changedConsent(on), failed);
    setBusy(false);
  }

  async function submit(question: string) {
    if (!question.trim() || pending) return;
    setError(undefined);
    setText('');
    if (UNWELL.test(question.normalize('NFC'))) {
      setMessages((all) => [
        ...all,
        { id: `urgent-${all.length}`, question: question.trim(), answer: '', rating: null, created_at: '', urgent: true },
      ]);
      return;
    }
    setPending(question.trim());
    await ask(request, question.trim(), locale).then(
      (m) => setMessages((all) => [...all, m]),
      (e: unknown) => {
        setText((now) => now || question); // unless something else was written meanwhile
        failed(e);
      },
    );
    setPending(undefined);
  }

  function onRate(id: string, rating: IrisRating | null, before: IrisRating | null) {
    const show = (r: IrisRating | null) => setMessages((all) => all.map((m) => (m.id === id ? { ...m, rating: r } : m)));
    show(rating);
    if (rating) rate(request, id, rating).catch(() => show(before));
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    void submit(text);
  }

  return (
    <section className="iris" aria-labelledby={`${field}-title`}>
      <header>
        <h2 id={`${field}-title`}>{t.title}</h2>
        <p>{t.subtitle}</p>
      </header>
      {consent === undefined && !error && <p role="status">{t.loading}</p>}
      {consent === false && (
        <div className="iris__card">
          <h3>{t.consent.title}</h3>
          <p>{t.consent.what}</p>
          <p>{t.consent.who}</p>
          <p>{t.consent.kept}</p>
          <p>
            <strong>{t.consent.names}</strong>
          </p>
          <p>{t.consent.also}</p>
          <button type="button" className="iris__primary" disabled={busy} onClick={() => void change(true)}>
            {t.consent.accept}
          </button>
        </div>
      )}
      {consent && (
        <>
          <div className="iris__log" role="log">
            <p className="iris__bubble">{t.hello}</p>
            {messages.map((m) => (
              <article key={m.id}>
                <p className="iris__bubble iris__bubble--me">
                  <span className="sr-only">{t.you}: </span>
                  {m.question}
                </p>
                {m.urgent ? (
                  <div className="iris__bubble iris__urgent">
                    <p>{t.urgent}</p>
                    <p>{t.worse}</p>
                    <a href="tel:112">{t.call}</a>
                  </div>
                ) : (
                  <>
                    <p className="iris__bubble">{m.answer}</p>
                    <fieldset className="iris__rate">
                      <legend>{m.rating ? t.rated : t.rate}</legend>
                      {RATINGS.map((r) => (
                        <button key={r} type="button" aria-pressed={m.rating === r} onClick={() => onRate(m.id, r, m.rating)}>
                          {t.ratings[r]}
                        </button>
                      ))}
                    </fieldset>
                  </>
                )}
              </article>
            ))}
            {pending && <p className="iris__bubble iris__bubble--me">{pending}</p>}
            {pending && <p>{t.typing}</p>}
          </div>
          <div className="iris__suggestions">
            {t.suggestions.map((q) => (
              <button key={q} type="button" disabled={!!pending} onClick={() => void submit(q)}>
                {q}
              </button>
            ))}
          </div>
          <form onSubmit={onSubmit}>
            <label htmlFor={field}>{t.question}</label>
            <div className="iris__compose">
              <input id={field} value={text} maxLength={500} autoComplete="off" onChange={(e) => setText(e.target.value)} />
              <button type="submit" className="iris__primary" disabled={!text.trim() || !!pending}>
                {t.send}
              </button>
            </div>
          </form>
        </>
      )}
      {error && (
        <div role="alert">
          <p>{t[error]}</p>
          {consent === undefined && (
            <button
              type="button"
              onClick={() => {
                setError(undefined);
                setAttempt((n) => n + 1);
              }}
            >
              {t.retry}
            </button>
          )}
        </div>
      )}
      {consent && (
        <button type="button" className="iris__withdraw" disabled={busy} onClick={() => void change(false)}>
          {t.consent.withdraw}
        </button>
      )}
    </section>
  );
}
