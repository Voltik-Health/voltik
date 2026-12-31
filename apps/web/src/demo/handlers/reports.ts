// Clinical reports, and Iris with answers written beforehand.
import type { ClinicalReport, IrisMessage, ReportCreate } from '../../api/types';
import { addDays, DAY, dayOf, instantOf, timeText } from '../../lib/dates';
import { limitsOf, type Db } from '../db';
import type { Person } from '../people';
import { idOf } from '../random';
import { latestOf, readingsOf } from '../simulator';
import { instantsOf, reportOf, statsOf, summaryOf } from '../stats';
import { nextVisitOf } from '../visits';
import { statsFor } from './glucose';
import { created, endpoint, invalid, mine, nothing, refuse } from './endpoint';

const maySummarise = (db: Db, p: Person) => !!db.consents[p.userId]?.some((c) => c.consent_type === 'external_ai_processing' && !c.revoked_at);

function make(db: Db, p: Person, body: ReportCreate, by: ClinicalReport['generated_by_role'], created_at: string, now: number): ClinicalReport {
  const stats = statsFor(db, p, ...instantsOf(body.start_date, body.end_date), now);
  const report = reportOf(p.id, body, by, stats, created_at, null);
  return { ...report, iris_summary: db.summaries[report.id] ?? (maySummarise(db, p) ? summaryOf(report) : null) };
}

/** The reports of a person: the ones Voltik makes every Monday, and the ones someone asked for. */
export function reportsOf(db: Db, p: Person, now: number): ClinicalReport[] {
  const today = dayOf(now);
  const monday = addDays(today, -((new Date(`${today}T12:00:00Z`).getUTCDay() + 6) % 7));
  const weekly = p.isNew
    ? []
    : [0, 1, 2, 3]
        .map((week) => addDays(monday, -7 * week))
        .map((day) => ({ at: instantOf(day, '08:00'), start: addDays(day, -7), end: addDays(day, -1) }))
        .filter(({ at }) => at.getTime() <= now)
        .map(({ at, start, end }) => make(db, p, { period_type: 'week', start_date: start, end_date: end }, 'system_scheduled', at.toISOString(), now));
  const asked = db.reports.filter((r) => r.patient_id === p.id).map((r) => ({ ...r, iris_summary: r.iris_summary ?? db.summaries[r.id] ?? null }));
  return [...asked, ...weekly].filter((r) => !db.deletedReports.includes(r.id)).sort((a, b) => b.created_at.localeCompare(a.created_at));
}

export function createReport(db: Db, p: Person, body: ReportCreate, by: ClinicalReport['generated_by_role'], now: number): ClinicalReport {
  if (body.start_date > body.end_date) throw invalid('start_date', 'must not be after end_date');
  if (body.end_date > dayOf(now)) throw invalid('end_date', 'must not be after today');
  if (Date.parse(body.end_date) - Date.parse(body.start_date) >= 90 * DAY) throw invalid('start_date', 'the period can be at most 90 days');
  if (!readingsOf(db, p, ...instantsOf(body.start_date, body.end_date), now).length) throw refuse(409, 'no_readings');
  const report = make(db, p, body, by, new Date(now).toISOString(), now);
  db.reports.push({ ...report, patient_id: p.id });
  return report;
}

const reportIn = (db: Db, p: Person, id: string, now: number) => {
  const report = reportsOf(db, p, now).find((r) => r.id === id);
  if (!report) throw refuse(404, 'not_found');
  return report;
};

/** Iris in the demo only knows a few questions. She never talks about doses, as the real one. */
function answerTo(db: Db, p: Person, question: string, en: boolean, now: number): string {
  const say = (pt: string, english: string) => (en ? english : pt);
  if (/insulina|unidades|dose|units|insulin/i.test(question))
    return say('Não posso sugerir doses de insulina. Siga o plano que combinou com o seu médico.', 'I cannot suggest insulin doses. Follow the plan you agreed with your doctor.');
  // '31 de dezembro, às 10:00'
  const when = (at: number) => {
    const day = new Intl.DateTimeFormat(en ? 'en-GB' : 'pt-PT', { timeZone: 'Europe/Lisbon', day: 'numeric', month: 'long' }).format(at);
    return say(`${day}, às ${timeText(at)}`, `${day}, at ${timeText(at)}`);
  };
  if (/consulta|appointment/i.test(question)) {
    const next = nextVisitOf(db, p, now);
    if (!next) return say('Não tem nenhuma consulta marcada.', 'You have no consultation booked.');
    return say(`A sua próxima consulta é no dia ${when(Date.parse(next))}, por vídeo.`, `Your next consultation is on ${when(Date.parse(next))}, by video.`);
  }
  const week = statsOf(readingsOf(db, p, now - 7 * DAY, now, now), now - 7 * DAY, now, limitsOf(db, p.id), 0, now);
  if (/baix|low/i.test(question)) {
    const low = readingsOf(db, p, now - 7 * DAY, now, now).filter((r) => r.value < limitsOf(db, p.id).target_min_mg_dl).at(-1);
    if (!low) return say('Não teve valores baixos nos últimos 7 dias.', 'You had no low values in the last 7 days.');
    return say(`O último valor baixo foi ${low.value} mg/dL, no dia ${when(low.at)}.`, `Your last low value was ${low.value} mg/dL, on ${when(low.at)}.`);
  }
  if (week.time_in_range_percent === null) return say('Ainda não tenho leituras suas para resumir.', 'I have no readings of yours to sum up yet.');
  const [tir, mean] = [Math.round(week.time_in_range_percent), week.mean_glucose_mg_dl];
  return say(
    `Nos últimos 7 dias esteve ${tir}% do tempo dentro do intervalo, com uma média de ${mean} mg/dL. Teve ${week.hypo_episodes} momentos com valores baixos e ${week.hyper_episodes} com valores altos.`,
    `In the last 7 days you were in range ${tir}% of the time, with a mean of ${mean} mg/dL. You had ${week.hypo_episodes} low and ${week.hyper_episodes} high episodes.`,
  );
}

export const reportHandlers = [
  endpoint('get', '/v1/me/reports', ({ db, me, now }) => ({ items: reportsOf(db, mine(db, me), now), next_cursor: null })),
  endpoint<ReportCreate>('post', '/v1/me/reports', ({ db, me, body, now }) => created(createReport(db, mine(db, me), body, 'patient', now))),
  endpoint('get', '/v1/me/reports/{report_id}', ({ db, me, params, now }) => reportIn(db, mine(db, me), params.report_id!, now)),
  endpoint('delete', '/v1/me/reports/{report_id}', ({ db, me, params, now }) => {
    const report = reportIn(db, mine(db, me), params.report_id!, now);
    if (report.generated_by_role === 'professional') throw refuse(403, 'forbidden');
    db.deletedReports.push(report.id);
    return nothing();
  }),
  endpoint('post', '/v1/me/reports/{report_id}/iris-summary', ({ db, me, params, now }) => {
    const p = mine(db, me);
    if (!maySummarise(db, p)) throw refuse(403, 'consent_required');
    const report = reportIn(db, p, params.report_id!, now);
    db.summaries[report.id] = report.iris_summary ?? summaryOf(report);
    return { ...report, iris_summary: db.summaries[report.id] };
  }),

  endpoint('get', '/v1/me/iris/insight', ({ db, me, search, now }) => {
    const p = mine(db, me);
    if (!maySummarise(db, p)) throw refuse(403, 'consent_required');
    if (!latestOf(db, p, now)) return nothing();
    const en = search.get('language') === 'en';
    const text = p.worksHard
      ? en ? 'On days with physical work, your values tend to drop between 4 and 6 pm.' : 'Nos dias com trabalho físico, os valores costumam descer entre as 16h e as 18h.'
      : en ? 'Your values rise the most after lunch.' : 'Os seus valores sobem mais depois do almoço.';
    return { date: dayOf(now), text };
  }),
  endpoint<{ question: string; language?: string }>('post', '/v1/me/iris/messages', ({ db, me, body, now }) => {
    const p = mine(db, me);
    if (!maySummarise(db, p)) throw refuse(403, 'consent_required');
    const message: IrisMessage = {
      id: idOf(`iris ${me.id} ${now}`), question: body.question, answer: answerTo(db, p, body.question, body.language === 'en', now), rating: null, created_at: new Date(now).toISOString(),
    };
    db.messages[me.id] = [...(db.messages[me.id] ?? []), message];
    return message;
  }),
  endpoint<{ rating: IrisMessage['rating'] }>('put', '/v1/me/iris/messages/{message_id}/rating', ({ db, me, params, body }) => {
    const message = db.messages[me.id]?.find((m) => m.id === params.message_id);
    if (!message) throw refuse(404, 'not_found');
    return Object.assign(message, body);
  }),
];
