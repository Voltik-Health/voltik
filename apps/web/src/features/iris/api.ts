// Iris (DVT-84), as in api/openapi.yaml. This module has no session of its own:
// the portal (DVT-83) gives it `request`, its fetch with the session token.
import type { Locale } from '../i18n/locale';

export type IrisRequest = (path: string, init?: RequestInit) => Promise<Response>;
export type IrisRating = 'helpful' | 'not_helpful' | 'incorrect';
export type IrisMessage = { id: string; question: string; answer: string; rating: IrisRating | null; created_at: string };

const CONSENT = 'external_ai_processing';

/** An answer of the API that is not a success; `code` is the one of the contract. */
export class IrisError extends Error {
  readonly code: string;
  constructor(code: string) {
    super(code);
    this.code = code;
  }
}

async function send<T>(request: IrisRequest, method: string, path: string, body?: unknown): Promise<T | undefined> {
  const response = await request(path, {
    method,
    ...(body === undefined ? {} : { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
  });
  if (!response.ok) {
    const error = (await response.json().catch(() => null)) as { code?: string } | null;
    throw new IrisError(error?.code ?? 'internal_error');
  }
  return response.status === 204 ? undefined : ((await response.json()) as T);
}

export async function hasConsent(request: IrisRequest): Promise<boolean> {
  const list = await send<{ items: { consent_type: string; revoked_at: string | null }[] }>(request, 'GET', '/v1/me/consents');
  return list!.items.some((c) => c.consent_type === CONSENT && c.revoked_at === null);
}

export async function setConsent(request: IrisRequest, on: boolean): Promise<void> {
  if (on) await send(request, 'POST', '/v1/me/consents', { consent_type: CONSENT, document_version: '1.0' });
  else await send(request, 'DELETE', `/v1/me/consents/${CONSENT}`);
}

export async function ask(request: IrisRequest, question: string, language: Locale): Promise<IrisMessage> {
  return (await send<IrisMessage>(request, 'POST', '/v1/me/iris/messages', { question, language }))!;
}

export async function rate(request: IrisRequest, id: string, rating: IrisRating): Promise<void> {
  await send(request, 'PUT', `/v1/me/iris/messages/${id}/rating`, { rating });
}

/** The report with its plain summary, written by Iris when it has none. */
export async function explainReport(request: IrisRequest, id: string): Promise<{ iris_summary: string | null }> {
  return (await send<{ iris_summary: string | null }>(request, 'POST', `/v1/me/reports/${id}/iris-summary`))!;
}
