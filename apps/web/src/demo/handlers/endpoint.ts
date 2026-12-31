import { http, HttpResponse, type HttpHandler } from 'msw/http';

import type { paths } from '../../api/schema';
import type { ErrorDetail, Me } from '../../api/types';
import { accountOf, patientIdOf, personOf, readDb, saveDb, type Db } from '../db';
import type { Person } from '../people';

/** What an endpoint gets: who is asking, what they sent and the data of the demo. */
export type Context<Body> = {
  db: Db;
  me: Me;
  params: Record<string, string>;
  search: URLSearchParams;
  body: Body;
  now: number;
};

/** An answer that is not a success, as the API writes it. */
class Refusal extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: ErrorDetail[];
  constructor(status: number, code: string, details: ErrorDetail[]) {
    super(code);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

/** Stops the endpoint with an error: `throw refuse(404, 'not_found')`. */
export const refuse = (status: number, code: string, details: ErrorDetail[] = []) => new Refusal(status, code, details);

/** 400 with the field that is wrong. */
export const invalid = (field: string, issue: string) => refuse(400, 'validation_failed', [{ field, issue }]);

export const created = (body: object) => HttpResponse.json(body, { status: 201 });
export const nothing = () => new HttpResponse(null, { status: 204 });

const TOKEN = 'demo.';
export const tokenOf = (userId: string) => TOKEN + userId;

const wait = (ms: number) => new Promise((done) => setTimeout(done, ms));

type Method = 'get' | 'post' | 'put' | 'patch' | 'delete';
/** Messages and consultations. These paths enter the contract with the server part of DVT-89; then this list goes away. */
type ComingPath =
  | '/v1/me/conversations' | '/v1/conversations/{conversation_id}/messages' | '/v1/conversations/{conversation_id}/read' | '/v1/me/teleconsultations'
  | '/v1/me/teleconsultations/slots' | '/v1/teleconsultations/{teleconsultation_id}' | '/v1/teleconsultations/{teleconsultation_id}/cancel';
type Answer<Body> = (context: Context<Body>) => object | Promise<object>;

/**
 * One endpoint of the demo API. It waits or fails as the panel says, checks the
 * token, and saves what the answer changed in `db`. The answer is either the
 * body of a 200 or a whole response (`created`, `nothing`). The path has to be
 * one of the contract: anything else does not compile.
 */
export function endpoint<Body = never>(method: Method, path: keyof paths | ComingPath, answer: Answer<Body>, { open = false } = {}): HttpHandler {
  return http[method](path.replace(/\{(\w+)\}/g, ':$1'), async ({ request, params }) => {
    const db = readDb();
    if (db.network === 'offline') return HttpResponse.error();
    await wait(db.network === 'slow' ? 2500 : import.meta.env.MODE === 'test' ? 0 : 120);
    if (db.network === 'error') return HttpResponse.json({ code: 'internal_error', message: 'Error picked in the demo panel.', details: [] }, { status: 500 });

    const userId = request.headers.get('Authorization')?.replace(`Bearer ${TOKEN}`, '') ?? '';
    const me = accountOf(db, userId);
    if (!me && !open) return HttpResponse.json({ code: 'unauthenticated', message: 'Sign in first.', details: [] }, { status: 401 });

    try {
      const body = (method === 'get' || method === 'delete' ? undefined : await request.json().catch(() => undefined)) as Body;
      const context = { db, me: me!, params: params as Record<string, string>, search: new URL(request.url).searchParams, body, now: Date.now() };
      const result = await answer(context);
      if (method !== 'get') saveDb(db);
      return result instanceof Response ? (result as HttpResponse<object>) : HttpResponse.json(result);
    } catch (error) {
      if (!(error instanceof Refusal)) throw error;
      const { status, code, details } = error;
      return HttpResponse.json({ code, message: code, details }, { status });
    }
  });
}

/** The person with the patient profile of whoever is asking. */
export function mine(db: Db, me: Me): Person {
  const id = patientIdOf(db, me.id);
  const person = id && personOf(db, id);
  if (!person) throw refuse(404, 'patient_profile_not_found');
  return person;
}

/** The range of a request, in milliseconds. */
export function rangeOf(search: URLSearchParams, now: number, days = 1): [from: number, to: number] {
  const to = search.get('to') ? Date.parse(search.get('to')!) : now;
  const from = search.get('from') ? Date.parse(search.get('from')!) : to - days * 86_400_000;
  if (!(from < to)) throw invalid('from', 'must be before to');
  if (to - from > 91 * 86_400_000) throw invalid('from', 'the range can be at most 90 days');
  return [from, to];
}
