import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { axeViolations } from '../../test/axe';
import { applyLocale } from '../i18n/locale';
import { openReport, type Consultation, type Conversation, type Message, type Role, type TelemedicineRequest } from './api';
import { ClinicianAgenda } from './ClinicianAgenda';
import { addDays, dayOf, mondayOf, rangeText, startOf } from './lisbon';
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
  ...people(my_role), id, assignment_id: 'a1', consultation_type: 'video', scheduled_at, duration_minutes: 30, status: 'scheduled', join_url: null, clinical_notes: null,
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
    const [from, to] = [url.searchParams.get('from') ?? '', url.searchParams.get('to') ?? '9'];
    return reply(200, { items: api.visits.filter((v) => from <= v.scheduled_at && v.scheduled_at < to) });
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
/** Inside a router, because of the link to invite someone. */
const renderDoctor = (request: TelemedicineRequest) => render(<PatientDoctor request={request} />, { wrapper: MemoryRouter });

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
    expect(rangeText('2026-12-28', '2027-01-03', 'pt')).toBe('28 de dezembro – 3 de janeiro');
  });
});

describe('Messages', () => {
  it('shows what is unread, opens the conversation, marks it as read and gets what is new', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.messages.push(message('m3', 'patient', 'Obrigado'));
    const { container } = render(<Messages request={request} side="patient" />);
    await screen.findByRole('log');
    expect(api.calls.filter((c) => c.startsWith('POST'))).toEqual(['POST /v1/conversations/a1/read']);
    // Beside it, the list shows the last message and nothing unread.
    const row = screen.getByRole('button', { name: /^Rita Carvalho/ });
    expect(row).toHaveTextContent('Eu: Obrigado');
    expect(row).not.toHaveTextContent('por ler');
    await user.click(row);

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
    expect(screen.queryByRole('log')).toBeNull();
    expect(row).toHaveFocus();
  });

  it('sends a message with a report of the patient, and keeps the text when it fails', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    // The only conversation of a patient is already open.
    render(<Messages request={request} side="patient" />);
    const field = await screen.findByLabelText('Escrever mensagem');
    expect(button('Enviar')).toBeDisabled();
    await user.type(field, 'Segue o relatório.');
    await user.click(await screen.findByRole('button', { name: 'Anexar um relatório' }));
    await user.click(button(/^2.15 de outubro de 2026$/));
    expect(button('Anexar um relatório')).toHaveAttribute('aria-expanded', 'false');
    await user.click(button('Retirar o relatório'));
    await user.click(button('Anexar um relatório'));
    await user.click(button(/^2.15 de outubro de 2026$/));

    api.fail = [500, 'internal_error'];
    await user.click(button('Enviar'));
    expect(await screen.findByRole('alert')).toHaveTextContent('não foi enviada');
    expect(field).toHaveValue('Segue o relatório.');

    await user.click(button('Enviar'));
    await screen.findByRole('button', { name: /^Abrir relatório.*outubro de 2026$/ });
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
    await screen.findByText('Escolha uma conversa');
    // Opening one is a recorded read: it waits for the clinician to choose it.
    expect(api.calls).toEqual(['GET /v1/me/conversations']);
    await user.click(screen.getByRole('button', { name: /Manuel Sousa.*2 por ler/ }));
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

  it('keeps what was not sent when another conversation is opened, and Enter sends', async () => {
    const user = setup();
    vi.spyOn(window, 'matchMedia').mockImplementation((query) => ({ matches: query === '(pointer: fine)' }) as MediaQueryList);
    const { api, request } = fakeApi('professional');
    api.conversations.push({ ...api.conversations[0]!, id: 'a2', patient_full_name: 'Joana Pires', unread_count: 0, last_message: null });
    render(<Messages request={request} side="professional" />);
    await user.click(await screen.findByRole('button', { name: /Manuel Sousa/ }));
    await user.type(await screen.findByLabelText('Escrever mensagem'), 'Até já');
    await user.click(button(/Joana Pires/));
    await screen.findByRole('heading', { name: 'Joana Pires' });
    expect(screen.getByLabelText('Escrever mensagem')).toHaveValue('');
    await user.click(button(/Manuel Sousa/));
    const field = screen.getByLabelText('Escrever mensagem');
    expect(field).toHaveValue('Até já');
    await user.type(field, '{Shift>}{Enter}{/Shift}!{Enter}');
    await waitFor(() => expect(field).toHaveValue(''));
    expect(api.calls).toContain('POST /v1/conversations/a1/messages {"body":"Até já\\n!"}');
  });

  it('is read only after the follow-up ends, and shows only the side it is for', async () => {
    const { api, request } = fakeApi('patient');
    api.conversations = api.conversations.flatMap((c) => [{ ...c, active: false }, { ...c, ...people('professional'), id: 'a2' }]);
    render(<Messages request={request} side="patient" />);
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
    await screen.findByText('Ainda não segue nenhum paciente');
    act(() => applyLocale('en'));
    await screen.findByText('You are not following any patient yet');
  });

  it('asks again by itself when the connection comes back', async () => {
    const { api, request } = fakeApi('professional');
    api.down = true;
    const { unmount } = render(<Messages request={request} side="professional" />);
    await screen.findByRole('alert');
    api.down = false;
    act(() => void window.dispatchEvent(new Event('online')));
    await screen.findByRole('button', { name: /^Manuel Sousa/ });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    unmount();
    api.calls = [];
    window.dispatchEvent(new Event('online'));
    expect(api.calls).toEqual([]);
  });
});

describe('PatientDoctor', () => {
  it('books a free hour, and says when someone took it first', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    const { container } = renderDoctor(request);
    await screen.findByText('Não tem consultas marcadas');
    await user.click(await screen.findByRole('button', { name: 'Marcar consulta' }));
    expect(screen.getByRole('heading', { name: 'Marcar consulta' })).toHaveFocus();
    // The first day with free times is chosen; what already passed is not offered.
    expect(button('segunda-feira, 19 de outubro')).toHaveAttribute('aria-pressed', 'true');
    expect(button('Semana anterior')).toBeDisabled();
    await user.click(button('Semana seguinte'));
    expect(button('segunda-feira, 26 de outubro')).toHaveAttribute('aria-pressed', 'true');
    await user.click(button('Semana anterior'));
    await user.click(button('terça-feira, 20 de outubro'));
    await user.click(await screen.findByRole('button', { name: '09:00' }));
    expect(api.calls).toContain('GET /v1/me/teleconsultations/slots?professional_id=h1&date=2026-10-20');
    const summary = screen.getByRole('complementary', { name: 'A sua consulta' });
    expect(summary).toHaveTextContent('terça-feira, 20 de outubro');
    expect(summary).toHaveTextContent('09:00 – 09:30');
    expect(await axeViolations(container)).toEqual([]);

    api.fail = [409, 'slot_taken'];
    api.slots = ['2026-10-20T08:30:00Z'];
    await user.click(button('Confirmar consulta'));
    expect(await screen.findByRole('alert')).toHaveTextContent('já não está livre');
    await waitFor(() => expect(screen.queryByRole('button', { name: '09:00' })).toBeNull());
    expect(button('Confirmar consulta')).toBeDisabled();

    await user.click(button('09:30'));
    await user.click(button('Confirmar consulta'));
    expect(await screen.findByRole('status')).toHaveTextContent('Consulta marcada: terça-feira, 20 de outubro às 09:30');
    expect(api.calls).toContain('POST /v1/me/teleconsultations {"professional_id":"h1","scheduled_at":"2026-10-20T08:30:00Z"}');
    await screen.findByRole('heading', { name: 'Rita Carvalho' });
    expect(screen.getByRole('region', { name: 'Próxima consulta' })).toHaveTextContent('amanhã, às 09:30');
    expect(await axeViolations(container)).toEqual([]);

    await user.click(button('Desmarcar'));
    await user.click(button('Sim, desmarcar'));
    await screen.findByText('Não tem consultas marcadas');
    expect(api.calls).toContain('POST /v1/teleconsultations/v1/cancel');
  });

  it('offers the next 4 weeks, and says when there are 3 booked already', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    renderDoctor(request);
    await user.click(await screen.findByRole('button', { name: 'Marcar consulta' }));
    for (const day of ['26 de outubro', '2 de novembro', '9 de novembro', '16 de novembro']) {
      await user.click(button('Semana seguinte'));
      expect(button(`segunda-feira, ${day}`)).toHaveAttribute('aria-pressed', 'true');
    }
    expect(button('Semana seguinte')).toBeDisabled();
    expect(button('terça-feira, 17 de novembro')).toBeDisabled();

    api.fail = [409, 'consultation_limit_reached'];
    await user.click(await screen.findByRole('button', { name: '09:00' }));
    await user.click(button('Confirmar consulta'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Já tem 3 consultas marcadas');
  });

  it('only shows the link while the room is open, and the past ones with the notes', async () => {
    const { api, request } = fakeApi('patient');
    api.visits = [
      visit('v1', 'patient', '2026-10-01T09:00:00Z', { status: 'completed', clinical_notes: 'Rever em 3 meses.' }),
      visit('v2', 'patient', '2026-10-02T09:00:00Z', { status: 'no_show' }),
      visit('v3', 'patient', '2026-10-03T09:00:00Z', { status: 'cancelled' }),
      visit('v4', 'patient', '2026-10-19T09:36:00Z'),
    ];
    renderDoctor(request);
    await screen.findByText('Pode entrar a partir das 10:26');
    expect(screen.queryByRole('link')).toBeNull();
    const past = screen.getByRole('region', { name: 'Consultas anteriores' });
    expect(within(past).getAllByRole('listitem')).toHaveLength(2);
    expect(within(past).getByText(/Rever em 3 meses/)).toBeInTheDocument();
    expect(within(past).getByText(/Não compareceu/)).toBeInTheDocument();

    api.visits[3]!.join_url = 'https://meet.ffmuc.net/voltik-abc';
    await tick(30_000);
    const link = screen.getByRole('link', { name: 'Entrar na consulta' });
    expect(link).toHaveAttribute('href', 'https://meet.ffmuc.net/voltik-abc');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    expect(screen.queryByRole('button', { name: 'Desmarcar' })).toBeNull();
  });

  it('starts on the next weekday when today has no times left, and can go back', async () => {
    const user = setup();
    vi.setSystemTime('2026-10-23T16:00:00Z'); // Friday, 17:00 in Portugal
    const { request } = fakeApi('patient');
    renderDoctor(request);
    await user.click(await screen.findByRole('button', { name: 'Marcar consulta' }));
    expect(button('segunda-feira, 26 de outubro')).toHaveAttribute('aria-pressed', 'true');
    await user.click(button('Voltar'));
    expect(screen.getByRole('heading', { name: 'Médico' })).toHaveFocus();
  });

  it('books with the doctor it was asked for', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.conversations.push({ ...api.conversations[0]!, id: 'a2', professional_id: 'h2', professional_full_name: 'Tiago Moura', unread_count: 0 });
    renderDoctor(request);
    await user.click(await screen.findByRole('button', { name: 'Marcar consulta com Tiago Moura' }));
    expect(button(/^Tiago Moura/)).toHaveAttribute('aria-pressed', 'true');
    expect(api.calls).toContain('GET /v1/me/teleconsultations/slots?professional_id=h2&date=2026-10-19');
  });

  it('moves between views in one movement where the browser can, unless less motion was asked for', async () => {
    const user = setup();
    const { request } = fakeApi('patient');
    const start = vi.fn((change: () => void) => change());
    Object.assign(document, { startViewTransition: start });
    const reduced = vi.spyOn(window, 'matchMedia').mockReturnValue({ matches: false } as MediaQueryList);
    renderDoctor(request);
    await user.click(await screen.findByRole('button', { name: 'Marcar consulta' }));
    expect(start).toHaveBeenCalledOnce();
    expect(screen.getByRole('heading', { name: 'Marcar consulta' })).toHaveFocus();
    reduced.mockReturnValue({ matches: true } as MediaQueryList);
    await user.click(button('Voltar'));
    expect(start).toHaveBeenCalledOnce();
    expect(screen.getByRole('heading', { name: 'Médico' })).toHaveFocus();
    Reflect.deleteProperty(document, 'startViewTransition');
  });

  it('opens the messages of a doctor from the list of who follows the patient', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.conversations.push({ ...api.conversations[0]!, id: 'a2', professional_id: 'h2', professional_full_name: 'Tiago Moura', unread_count: 0 });
    renderDoctor(request);
    expect(await screen.findByRole('button', { name: /^Mensagens 2 por ler/ })).toBeInTheDocument();
    await user.click(button('Mensagem para Tiago Moura'));
    await screen.findByRole('heading', { name: 'Tiago Moura' });
    expect(api.calls).toContain('GET /v1/conversations/a2/messages');
  });

  it('has the messages beside the consultations, and the way to invite a doctor when there is none', async () => {
    const user = setup();
    const { api, request } = fakeApi('patient');
    api.conversations = [];
    renderDoctor(request);
    expect(await screen.findByRole('link', { name: 'Convidar um profissional' })).toHaveAttribute('href', '/portal/paciente/perfil/equipa');
    expect(screen.queryByRole('region', { name: 'Próxima consulta' })).toBeNull();
    await user.click(button('Mensagens'));
    await screen.findByText('Ainda não tem médicos associados');
  });
});

describe('ClinicianAgenda', () => {
  it('shows the day, joins the call, writes the notes and closes the consultation', async () => {
    const user = setup();
    const { api, request } = fakeApi('professional');
    api.visits = [visit('v1', 'professional', '2026-10-19T09:20:00Z', { join_url: 'https://meet.ffmuc.net/voltik-abc' }), visit('v2', 'professional', '2026-10-19T13:00:00Z')];
    const { container } = render(<ClinicianAgenda request={request} />);
    // The one that is on is open beside the list.
    let card = await screen.findByRole('article', { name: 'Manuel Sousa' });
    expect(within(card).getByText('10:20 – 10:50')).toBeInTheDocument();
    // Where the day is by now, between what started and what is to come.
    expect(within(card.parentElement!).getAllByRole('listitem').map((li) => li.textContent?.slice(0, 5))).toEqual(['10:20', 'Agora', '14:00']);
    expect(api.calls).toEqual(['GET /v1/me/teleconsultations?from=2026-10-18T23%3A00%3A00.000Z&to=2026-10-19T23%3A00%3A00.000Z']);
    expect(await axeViolations(container)).toEqual([]);

    await user.click(button(/^14:00 Manuel Sousa/));
    card = screen.getByRole('article', { name: 'Manuel Sousa' });
    expect(within(card).getByRole('heading')).toHaveFocus();
    expect(within(card).queryByRole('button', { name: 'Marcar como concluída' })).toBeNull();
    expect(within(card).getByRole('button', { name: 'Desmarcar' })).toBeEnabled();
    await user.click(button('Voltar à agenda'));
    expect(button(/^14:00 Manuel Sousa/)).toHaveFocus();
    card = screen.getByRole('article', { name: 'Manuel Sousa' });

    await user.click(within(card).getByRole('link', { name: 'Entrar na consulta' }));
    await within(card).findByText('A decorrer');
    expect(api.calls).toContain('PATCH /v1/teleconsultations/v1 {"status":"in_progress"}');

    let notes = within(card).getByLabelText('Notas clínicas');
    // Written in another tab: it shows up here, and is not overwritten.
    api.visits[0]!.clinical_notes = 'De outro separador.';
    await tick(30_000);
    expect(notes).toHaveValue('De outro separador.');
    expect(within(card).getByRole('button', { name: 'Guardar notas' })).toBeDisabled();
    await user.clear(notes);
    expect(notes).toHaveAccessibleDescription('O paciente vê estas notas.');
    await user.type(notes, 'Rever em 3 meses.');
    await tick(30_000); // the agenda loads again and what is being written stays
    expect(notes).toHaveValue('Rever em 3 meses.');
    // And stays too when another consultation is opened in between.
    await user.click(button(/^14:00 Manuel Sousa/));
    await user.click(button(/^10:20 Manuel Sousa.*Notas por guardar/));
    card = screen.getByRole('article', { name: 'Manuel Sousa' });
    notes = within(card).getByLabelText('Notas clínicas');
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
    const { container } = render(<ClinicianAgenda request={request} />);
    await screen.findByText('Sem consultas');
    await user.click(button('Semana'));
    const wednesday = await screen.findByRole('region', { name: 'quarta-feira, 21 de outubro' });
    const event = within(wednesday).getByRole('button', { name: '09:00 Manuel Sousa Marcada' });
    // The first half hour of the timetable, which starts at 9.
    expect(event.closest('li')).toHaveStyle({ '--row': '1' });
    expect(screen.getAllByText('Sem consultas')).toHaveLength(6);
    expect(await axeViolations(container)).toEqual([]);

    await user.click(event);
    await screen.findByRole('article', { name: 'Manuel Sousa' });
    expect(button('quarta-feira, 21 de outubro')).toHaveAttribute('aria-pressed', 'true');

    await user.click(button('Semana'));
    api.visits = [];
    await user.click(button('Seguinte'));
    await screen.findByRole('region', { name: 'domingo, 1 de novembro' });
    expect(api.calls.at(-1)).toBe('GET /v1/me/teleconsultations?from=2026-10-26T00%3A00%3A00.000Z&to=2026-11-02T00%3A00%3A00.000Z');
    await user.click(button('Hoje'));
    await screen.findByRole('region', { name: /segunda-feira, 19 de outubro/ });
  });
});
