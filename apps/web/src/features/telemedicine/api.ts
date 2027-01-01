// Messages and teleconsultations (DVT-89). The types come from api/openapi.yaml. This
// module has no session of its own: the portal (DVT-83) gives it `request`, its fetch
// with the session token.
import type { components } from '../../api/schema';

type Schemas = components['schemas'];

export type TelemedicineRequest = (path: string, init?: RequestInit) => Promise<Response>;
export type Message = Schemas['Message'];
export type AttachedReport = Schemas['AttachedReport'];
export type Role = Schemas['ParticipantRole'];
export type Conversation = Schemas['Conversation'];
export type Consultation = Schemas['Teleconsultation'];
export type ConsultationStatus = Consultation['status'];
export type ConsultationChange = Schemas['TeleconsultationUpdate'];

/** An answer of the API that is not a success; `code` is the one of the contract. */
export class TelemedicineError extends Error {
  readonly code: string;
  constructor(code: string) {
    super(code);
    this.code = code;
  }
}

async function send<T>(request: TelemedicineRequest, method: string, path: string, body?: unknown): Promise<T> {
  const response = await request(path, {
    method,
    ...(body === undefined ? {} : { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
  });
  if (!response.ok) {
    const error = (await response.json().catch(() => null)) as { code?: string } | null;
    throw new TelemedicineError(error?.code ?? 'internal_error');
  }
  return (response.status === 204 ? undefined : await response.json()) as T;
}

/** The other person of a conversation or a consultation. */
export function otherName(x: Conversation | Consultation): string {
  return x.my_role === 'patient' ? x.professional_full_name : x.patient_full_name;
}

/** Someone can be a patient and a clinician: each view shows only its side. */
export async function listConversations(request: TelemedicineRequest, role: Role): Promise<Conversation[]> {
  return (await send<{ items: Conversation[] }>(request, 'GET', '/v1/me/conversations')).items.filter((c) => c.my_role === role);
}

/** The messages after `after` (all when undefined), and until when the other side has read. */
export async function listMessages(request: TelemedicineRequest, conversation: string, after?: string) {
  const items: Message[] = [];
  for (;;) {
    const query = after ? `?after=${after}` : '';
    const page = await send<{ items: Message[]; has_more: boolean; read_up_to: string | null }>(request, 'GET', `/v1/conversations/${conversation}/messages${query}`);
    items.push(...page.items);
    after = items.at(-1)?.id;
    if (!page.has_more || !after) return { items, readUpTo: page.read_up_to };
  }
}

export function sendMessage(request: TelemedicineRequest, conversation: string, body: string, reportId?: string): Promise<Message> {
  return send(request, 'POST', `/v1/conversations/${conversation}/messages`, { body, ...(reportId ? { attached_report_id: reportId } : {}) });
}

export function markRead(request: TelemedicineRequest, conversation: string): Promise<void> {
  return send(request, 'POST', `/v1/conversations/${conversation}/read`);
}

/** The patient's own reports, the most recent first. */
export async function listReports(request: TelemedicineRequest): Promise<AttachedReport[]> {
  return (await send<{ items: AttachedReport[] }>(request, 'GET', '/v1/me/reports')).items;
}

/** Opens the PDF in a new tab. The tab opens during the click, or the browser would block it. */
export async function openReport(request: TelemedicineRequest, id: string): Promise<void> {
  const tab = window.open('', '_blank');
  try {
    const { url } = await send<{ url: string }>(request, 'GET', `/v1/reports/${id}/pdf`);
    if (tab) {
      tab.opener = null;
      tab.location.href = url;
    } else window.location.assign(url);
  } catch (e) {
    tab?.close();
    throw e;
  }
}

/** The caller's consultations that start in [from, to), or all of them. */
export async function listConsultations(request: TelemedicineRequest, role: Role, from?: Date, to?: Date): Promise<Consultation[]> {
  const query = from && to ? `?${new URLSearchParams({ from: from.toISOString(), to: to.toISOString() })}` : '';
  return (await send<{ items: Consultation[] }>(request, 'GET', `/v1/me/teleconsultations${query}`)).items.filter((c) => c.my_role === role);
}

export async function listSlots(request: TelemedicineRequest, professional: string, date: string): Promise<string[]> {
  return (await send<{ items: string[] }>(request, 'GET', `/v1/me/teleconsultations/slots?professional_id=${professional}&date=${date}`)).items;
}

export function book(request: TelemedicineRequest, professional: string, at: string): Promise<Consultation> {
  return send(request, 'POST', '/v1/me/teleconsultations', { professional_id: professional, scheduled_at: at });
}

export function cancelConsultation(request: TelemedicineRequest, id: string): Promise<void> {
  return send(request, 'POST', `/v1/teleconsultations/${id}/cancel`);
}

export function updateConsultation(request: TelemedicineRequest, id: string, change: ConsultationChange): Promise<Consultation> {
  return send(request, 'PATCH', `/v1/teleconsultations/${id}`, change);
}
