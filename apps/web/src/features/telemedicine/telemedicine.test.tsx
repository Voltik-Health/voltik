import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { axeViolations } from '../../test/axe';
import { applyLocale } from '../i18n/locale';
import { openReport, type Consultation, type Conversation, type Message, type Role, type TelemedicineRequest } from './api';
import { ClinicianAgenda } from './ClinicianAgenda';
import { addDays, dayOf, mondayOf, startOf } from './lisbon';
import { Messages } from './Messages';
import { PatientDoctor } from './PatientDoctor';

const NOW = '2026-10-19T09:25:00Z'; // a Monday, 10:25 in Portugal
const REPORT = { id: 'r1', start_date: '2026-10-02', end_date: '2026-10-15' };
const people = (my_role: Role) => ({
  my_role,
  patient_id: 'p1',
  patient_full_name: 'Manuel Sousa',
  professional_id: 'h1',
  professional_full_name: 'Rita Carvalho',
  professional_specialty_label: 'Endocrinologia',
});
const message = (id: string, sender_role: Role, body: string, more: Partial<Message> = {}): Message => ({
  id, sender_role, body, attachment_type: 'none', attached_report: null, sent_at: `2026-10-19T09:0${id.slice(1)}:00Z`, read_at: null, ...more,
});
const visit = (id: string, my_role: Role, scheduled_at: string, more: Partial<Consultation> = {}): Consultation => ({
  ...people(my_role), id, scheduled_at, duration_minutes: 30, status: 'scheduled', join_url: null, clinical_notes: null,
  join_opens_at: new Date(Date.parse(scheduled_at) - 600_000).toISOString(), join_closes_at: new Date(Date.parse(scheduled_at) + 3_600_000).toISOString(), ...more,
});

/** A small API: keeps the messages, the consultations and the calls; `fail` answers the next write with that error. */
function fakeApi(role: Role) {
  const api = {
    calls: [] as string[],
    fail: undefined as [number, string] | undefined,
    down: false,
    conversations: [{ ...people(role), id: 'a1', active: true, unread_count: 2, last_message: message('m1', 'patient', 'Bom dia') }] as Conversation[],
    messages: [message('m1', 'patient', 'Bom dia'), message('m2', 'professional', 'Bom dia, Manuel')],
    readUpTo: null as string | null,
    reports: [REPORT],
    visits: [] as Consultation[],
    slots: ['2026-10-20T08:00:00Z', '2026-10-20T08:30:00Z'],
  };
  const reply = (status: number, body?: unknown) => new Response(body === undefined ? null : JSON.stringify(body), { status });
  const request: TelemedicineRequest = async (path, init) => {
    const method = init?.method ?? 'GET';
    const url = new URL(path, 'https://voltik.test');
    api.calls.push(`${method} ${path} ${init?.body ?? ''}`.trim());
    if (api.down) throw new TypeError('offline');
    if (method !== 'GET' && api.fail) {
      const [status, code] = api.fail;
      api.fail = undefined;
      return reply(status, { code });
    }
    const body = JSON.parse(String(init?.body ?? '{}')) as { body: string; scheduled_at: string; attached_report_id?: string };
    const target = api.visits.find((v) => path.includes(`/teleconsultations/${v.id}`));
    if (path === '/v1/me/conversations') return reply(200, { items: api.conversations });
    if (path.endsWith('/read')) return reply(204);
    if (path.endsWith('/pdf')) return reply(200, { url: 'https://files.voltik.test/r1.pdf' });
    if (path === '/v1/me/reports') return reply(200, { items: api.reports });
    if (url.pathname.endsWith('/messages')) {
      if (method === 'POST') {
        const m = message(`m${api.messages.length + 1}`, role, body.body, body.attached_report_id ? { attachment_type: 'clinical_report_pdf', attached_report: REPORT } : {});
        api.messages.push(m);
        return reply(201, m);
      }
      // Pages of 2, so a longer conversation needs more than one.
      const rest = api.messages.slice(api.messages.findIndex((m) => m.id === url.searchParams.get('after')) + 1);
      return reply(200, { items: rest.slice(0, 2), has_more: rest.length > 2, read_up_to: api.readUpTo });
    }
    if (url.pathname.endsWith('/slots')) return reply(200, { items: api.slots, duration_minutes: 30 });
    if (target && method === 'PATCH') return reply(200, Object.assign(target, body));
    if (target && path.endsWith('/cancel')) {
      target.status = 'cancelled';
      return reply(204);
    }
    if (method === 'POST') {
      const v = visit(`v${api.visits.length + 1}`, role, body.scheduled_at);
      api.visits.push(v);
      return reply(201, v);
    }
    return reply(200, { items: api.visits });
  };
  return { api, request };
}

const button = (name: string | RegExp) => screen.getByRole('button', { name });
const tick = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  vi.setSystemTime(NOW);
});
afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});
const setup = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime });

describe('the days in Portugal', () => {
  it('start at midnight there, in summer and in winter time', () => {
    expect(startOf('2026-10-19').toISOString()).toBe('2026-10-18T23:00:00.000Z');
    expect(startOf('2026-10-26').toISOString()).toBe('2026-10-26T00:00:00.000Z');
    // The clocks change on the 25th: the week has an hour more.
    expect((startOf('2026-10-26').getTime() - startOf('2026-10-19').getTime()) / 3_600_000).toBe(7 * 24 + 1);
    expect(dayOf('2026-10-18T23:30:00Z')).toBe('2026-10-19');
    expect(mondayOf('2026-10-25')).toBe('2026-10-19');
    expect(mondayOf('2026-10-19')).toBe('2026-10-19');
    expect(addDays('2026-10-31', 1)).toBe('2026-11-01');
  });
});

describe('Messages', () => {
  it('shows what is unread, opens the conversation, marks it as read and gets what is new', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.messages.push(message('m3', 'patient', 'Obrigado'));
    const { container } = render(<Messages request={request} side="patient" />);
    await user.click(await screen.findByRole('button', { name: /Rita Carvalho.*2 por ler/ }));

    const log = await screen.findByRole('log', { name: 'Rita Carvalho' });
    expect(within(log).getAllByRole('article')).toHaveLength(3);
    expect(screen.getByRole('heading', { name: 'Rita Carvalho' })).toHaveFocus();
    expect(api.calls).toContain('GET /v1/conversations/a1/messages?after=m2');
    expect(api.calls).toContain('POST /v1/conversations/a1/read');
    expect(screen.getByText(/ligue 112/)).toBeInTheDocument();
    expect(await axeViolations(container)).toEqual([]);

    // 10 seconds later: an answer, and Rita read what was sent.
    api.messages.push(message('m4', 'professional', 'Até quinta'));
    api.readUpTo = '2026-10-19T09:03:00.5Z';
    api.calls = [];
    await tick(10_000);
    expect(within(log).getByText('Até quinta')).toBeInTheDocument();
    expect(within(log).getAllByText(/Lida/)).toHaveLength(2);
    expect(api.calls).toEqual(['GET /v1/conversations/a1/messages?after=m3', 'POST /v1/conversations/a1/read']);

    await user.click(button('Voltar às mensagens'));
    expect(await screen.findByRole('heading', { name: 'Mensagens' })).toHaveFocus();
  });

  it('sends a message with a report of the patient, and keeps the text when it fails', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    render(<Messages request={request} side="patient" />);
    await user.click(await screen.findByRole('button', { name: /Rita Carvalho/ }));
    const field = await screen.findByLabelText('Escrever mensagem');
    expect(button('Enviar')).toBeDisabled();
    await user.type(field, 'Segue o relatório.');
    await user.selectOptions(await screen.findByLabelText('Anexar um relatório'), 'r1');

    api.fail = [500, 'internal_error'];
    await user.click(button('Enviar'));
    expect(await screen.findByRole('alert')).toHaveTextContent('não foi enviada');
    expect(field).toHaveValue('Segue o relatório.');

    await user.click(button('Enviar'));
    await screen.findByRole('button', { name: /Abrir relatório: / });
    expect(api.calls).toContain('POST /v1/conversations/a1/messages {"body":"Segue o relatório.","attached_report_id":"r1"}');
    expect(field).toHaveValue('');
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('lets the clinician open the attached report, and says when it was deleted', async () => {
    const user = setup();
    const { api, request } = fakeApi('professional');
    api.messages = [
      message('m1', 'patient', 'Segue', { attachment_type: 'clinical_report_pdf', attached_report: REPORT }),
      message('m2', 'patient', 'E outro', { attachment_type: 'clinical_report_pdf' }),
    ];
    const tab = { opener: window as unknown, location: { href: '' }, close: vi.fn() };
    const open = vi.spyOn(window, 'open').mockReturnValue(tab as unknown as Window);
    render(<Messages request={request} side="professional" />);
    await user.click(await screen.findByRole('button', { name: /Manuel Sousa/ }));
    await user.click(await screen.findByRole('button', { name: /Abrir relatório/ }));
    await waitFor(() => expect(tab.location.href).toBe('https://files.voltik.test/r1.pdf'));
    expect(open).toHaveBeenCalledOnce();
    expect(tab.opener).toBeNull();
    expect(screen.getByText('Relatório apagado')).toBeInTheDocument();
    // Only the patient attaches reports, and only the patient is told about 112.
    expect(api.calls).not.toContain('GET /v1/me/reports');
    expect(screen.queryByText(/112/)).toBeNull();

    api.down = true;
    await expect(openReport(request, 'r1')).rejects.toThrow();
    expect(tab.close).toHaveBeenCalled();
  });

  it('is read only after the follow-up ends, and shows only the side it is for', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.conversations = api.conversations.flatMap((c) => [{ ...c, active: false }, { ...c, ...people('professional'), id: 'a2' }]);
    render(<Messages request={request} side="patient" />);
    await user.click(await screen.findByRole('button', { name: /Rita Carvalho/ }));
    await screen.findByText(/Este acompanhamento terminou/);
    expect(screen.queryByLabelText('Escrever mensagem')).toBeNull();
  });

  it('can try again when the API does not answer, and speaks English', async () => {
    const user = setup();
    const { api, request } = fakeApi('professional');
    api.down = true;
    api.conversations = [];
    render(<Messages request={request} side="professional" />);
    await screen.findByRole('alert');
    api.down = false;
    await user.click(button('Tentar outra vez'));
    await screen.findByText('Ainda não segue nenhum doente.');
    act(() => applyLocale('en'));
    await screen.findByText('You are not following any patient yet.');
  });
});

describe('PatientDoctor', () => {
  it('books a free hour, and says when someone took it first', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    const { container } = render(<PatientDoctor request={request} />);
    await screen.findByText('Não tem consultas marcadas.');
    const day = await screen.findByLabelText('Dia');
    expect(day).toHaveAttribute('min', '2026-10-19');
    fireEvent.change(day, { target: { value: '2026-10-20' } });
    await user.click(await screen.findByRole('button', { name: '09:00' }));
    expect(api.calls).toContain('GET /v1/me/teleconsultations/slots?professional_id=h1&date=2026-10-20');

    api.fail = [409, 'slot_taken'];
    api.slots = ['2026-10-20T08:30:00Z'];
    await user.click(button(/^Marcar: /));
    expect(await screen.findByRole('alert')).toHaveTextContent('já não está livre');
    await waitFor(() => expect(screen.queryByRole('button', { name: '09:00' })).toBeNull());
    expect(button('Marcar')).toBeDisabled();

    await user.click(button('09:30'));
    await user.click(button(/^Marcar: /));
    await screen.findByText('Consulta marcada.');
    expect(api.calls).toContain('POST /v1/me/teleconsultations {"professional_id":"h1","scheduled_at":"2026-10-20T08:30:00Z"}');
    await screen.findByRole('heading', { name: 'Rita Carvalho' });
    expect(await axeViolations(container)).toEqual([]);

    await user.click(button('Desmarcar'));
    await user.click(button('Sim, desmarcar'));
    await screen.findByText('Não tem consultas marcadas.');
    expect(api.calls).toContain('POST /v1/teleconsultations/v1/cancel');
  });

  it('only shows the link while the room is open, and the past ones with the notes', async () => {
    const { api, request } = fakeApi('patient');
    api.visits = [
      visit('v1', 'patient', '2026-10-01T09:00:00Z', { status: 'completed', clinical_notes: 'Rever em 3 meses.' }),
      visit('v2', 'patient', '2026-10-02T09:00:00Z', { status: 'no_show' }),
      visit('v3', 'patient', '2026-10-03T09:00:00Z', { status: 'cancelled' }),
      visit('v4', 'patient', '2026-10-19T09:36:00Z'),
    ];
    render(<PatientDoctor request={request} />);
    await screen.findByText('Pode entrar a partir das 10:26.');
    expect(screen.queryByRole('link')).toBeNull();
    const past = screen.getByRole('region', { name: 'Consultas anteriores' });
    expect(within(past).getAllByRole('listitem')).toHaveLength(2);
    expect(within(past).getByText(/Rever em 3 meses/)).toBeInTheDocument();
    expect(within(past).getByText(/Não compareceu/)).toBeInTheDocument();

    api.visits[3]!.join_url = 'https://meet.jit.si/voltik-abc';
    await tick(30_000);
    const link = screen.getByRole('link', { name: 'Entrar na consulta' });
    expect(link).toHaveAttribute('href', 'https://meet.jit.si/voltik-abc');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    expect(screen.queryByRole('button', { name: 'Desmarcar' })).toBeNull();
  });

  it('has the messages beside the consultations, and tells who has no doctor', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.conversations = [];
    render(<PatientDoctor request={request} />);
    await screen.findByText(/Só pode marcar consultas com quem o acompanha/);
    expect(screen.queryByLabelText('Dia')).toBeNull();
    await user.click(button('Mensagens'));
    await screen.findByText('Ainda não tem médicos associados.');
  });
});

describe('ClinicianAgenda', () => {
  it('shows the day, joins the call, writes the notes and closes the consultation', async () => {
    const user = setup();
    const { api, request } = fakeApi('professional');
    api.visits = [visit('v1', 'professional', '2026-10-19T09:20:00Z', { join_url: 'https://meet.jit.si/voltik-abc' }), visit('v2', 'professional', '2026-10-19T13:00:00Z')];
    const { container } = render(<ClinicianAgenda request={request} />);
    const card = (await screen.findByRole('heading', { name: '10:20 Manuel Sousa' })).closest('li')!;
    const later = screen.getByRole('heading', { name: '14:00 Manuel Sousa' }).closest('li')!;
    expect(api.calls).toEqual(['GET /v1/me/teleconsultations?from=2026-10-18T23%3A00%3A00.000Z&to=2026-10-19T23%3A00%3A00.000Z']);
    expect(within(later).queryByRole('button', { name: 'Marcar como concluída' })).toBeNull();
    expect(within(later).getByRole('button', { name: 'Desmarcar' })).toBeEnabled();
    expect(await axeViolations(container)).toEqual([]);

    await user.click(within(card).getByRole('link', { name: 'Entrar na consulta' }));
    await within(card).findByText('A decorrer');
    expect(api.calls).toContain('PATCH /v1/teleconsultations/v1 {"status":"in_progress"}');

    const notes = within(card).getByLabelText('Notas clínicas');
    // Written in another tab: it shows up here, and is not overwritten.
    api.visits[0]!.clinical_notes = 'De outro separador.';
    await tick(30_000);
    expect(notes).toHaveValue('De outro separador.');
    expect(within(card).getByRole('button', { name: 'Guardar notas' })).toBeDisabled();
    await user.clear(notes);
    expect(notes).toHaveAccessibleDescription('O doente vê estas notas.');
    await user.type(notes, 'Rever em 3 meses.');
    await tick(30_000); // the agenda loads again and what is being written stays
    expect(notes).toHaveValue('Rever em 3 meses.');
    api.fail = [500, 'internal_error'];
    await user.click(within(card).getByRole('button', { name: 'Guardar notas' }));
    expect(await within(card).findByRole('alert')).toHaveTextContent('Não foi possível guardar');
    await user.click(within(card).getByRole('button', { name: 'Guardar notas' }));
    await within(card).findByText('Notas guardadas.');
    expect(api.calls).toContain('PATCH /v1/teleconsultations/v1 {"clinical_notes":"Rever em 3 meses."}');

    await user.click(within(card).getByRole('button', { name: 'Marcar como concluída' }));
    await within(card).findByText('Concluída');
    expect(within(card).queryByRole('link')).toBeNull();
    expect(notes).toHaveValue('Rever em 3 meses.');
  });

  it('shows the week by day, and moves between weeks', async () => {
    const user = setup();
    const { api, request } = fakeApi('professional');
    api.visits = [visit('v1', 'professional', '2026-10-21T08:00:00Z')];
    render(<ClinicianAgenda request={request} />);
    await screen.findByText('Sem consultas.');
    await user.click(button('Semana'));
    const wednesday = await screen.findByRole('region', { name: /quarta-feira, 21 de outubro/ });
    expect(within(wednesday).getByRole('heading', { name: '09:00 Manuel Sousa' })).toBeInTheDocument();
    expect(screen.getAllByText('Sem consultas.')).toHaveLength(6);

    api.visits = [];
    await user.click(button('Seguinte'));
    await screen.findByRole('heading', { name: /domingo, 1 de novembro/ });
    expect(api.calls.at(-1)).toBe('GET /v1/me/teleconsultations?from=2026-10-26T00%3A00%3A00.000Z&to=2026-11-02T00%3A00%3A00.000Z');
    await user.click(button('Hoje'));
    await screen.findByRole('region', { name: /segunda-feira, 19 de outubro/ });
  });
});
