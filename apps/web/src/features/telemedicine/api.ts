// Messages and teleconsultations (DVT-89), as in api/openapi.yaml. This module
// has no session of its own: the portal (DVT-83) gives it `request`, its fetch
// with the session token.
export type TelemedicineRequest = (path: string, init?: RequestInit) => Promise<Response>;
export type Role = 'patient' | 'professional';

export type AttachedReport = { id: string; start_date: string; end_date: string };
export type Message = {
  id: string;
  sender_role: Role;
  body: string;
  attachment_type: string;
  /** Null without an attachment, and when the report was deleted. */
  attached_report: AttachedReport | null;
  sent_at: string;
  read_at: string | null;
};
type People = {
  my_role: Role;
  patient_id: string;
  patient_full_name: string;
  professional_id: string;
  professional_full_name: string;
  professional_specialty_label: string;
};
export type Conversation = People & { id: string; active: boolean; unread_count: number; last_message: Message | null };
export type ConsultationStatus = 'scheduled' | 'in_progress' | 'completed' | 'cancelled' | 'no_show';
export type Consultation = People & {
  id: string;
  scheduled_at: string;
  duration_minutes: number;
  status: ConsultationStatus;
  join_opens_at: string;
  join_closes_at: string;
  /** Only while the video room is open. */
  join_url: string | null;
  clinical_notes: string | null;
};
export type ConsultationChange = { status?: 'in_progress' | 'completed' | 'no_show'; clinical_notes?: string | null };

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
export function otherName(x: People): string {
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
