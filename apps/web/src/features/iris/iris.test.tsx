import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';

import { axeViolations } from '../../test/axe';
import { applyLocale } from '../i18n/locale';
import type { IrisRequest } from './api';
import { IrisChat } from './IrisChat';
import { ReportSummary } from './ReportSummary';

/** A small API: remembers the consent and the calls; `fail` answers the next question with that error. */
function fakeApi(consent = false) {
  const api = { consent, calls: [] as string[], fail: undefined as [number, string] | undefined };
  const reply = (status: number, body?: unknown) => new Response(body === undefined ? null : JSON.stringify(body), { status });
  const request: IrisRequest = async (path, init) => {
    api.calls.push(`${init?.method} ${path} ${init?.body ?? ''}`.trim());
    if (path === '/v1/me/consents' && init?.method === 'GET')
      return reply(200, { items: [{ consent_type: 'external_ai_processing', revoked_at: api.consent ? null : '2026-01-01T00:00:00Z' }] });
    if (path.startsWith('/v1/me/consents')) {
      api.consent = init?.method === 'POST';
      return api.consent ? reply(201, {}) : reply(204);
    }
    if (!api.consent) return reply(403, { code: 'consent_required' });
    if (api.fail) return reply(api.fail[0], { code: api.fail[1] });
    if (path.endsWith('/rating')) return reply(204);
    if (path.endsWith('/iris-summary')) return reply(200, { iris_summary: 'Correu bem.' });
    const { question } = JSON.parse(String(init?.body)) as { question: string };
    return reply(201, { id: 'm1', question, answer: 'Esteve 72 % do tempo dentro do intervalo.', rating: null, created_at: '2026-10-16T09:30:00Z' });
  };
  return { api, request };
}

const button = (name: string) => screen.getByRole('button', { name });

describe('IrisChat', () => {
  it('asks for the consent before anything else, answers, is rated and lets go', async () => {
    const user = userEvent.setup();
    const { api, request } = fakeApi();
    const { container } = render(<IrisChat request={request} />);
    expect(await screen.findByText(/ficam guardadas na sua conta/)).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: 'Autorizo e quero começar' }));
    expect(api.calls).toEqual([
      'GET /v1/me/consents',
      'POST /v1/me/consents {"consent_type":"external_ai_processing","document_version":"1.0"}',
    ]);

    const ideas = within(await screen.findByRole('group', { name: 'Pode perguntar' }));
    await user.click(ideas.getByRole('button', { name: 'Como correu a semana?' }));
    await screen.findByText('Esteve 72 % do tempo dentro do intervalo.');
    expect(screen.getByText('10:30')).toBeInTheDocument(); // half past nine in UTC, in October
    expect(api.calls.at(-1)).toBe('POST /v1/me/iris/messages {"question":"Como correu a semana?","language":"pt"}');

    await user.click(within(screen.getByRole('group', { name: 'Esta resposta ajudou?' })).getByRole('button', { name: 'Não' }));
    expect(api.calls.at(-1)).toBe('PUT /v1/me/iris/messages/m1/rating {"rating":"not_helpful"}');
    expect(button('Não')).toHaveAttribute('aria-pressed', 'true');
    expect(await axeViolations(container)).toEqual([]);

    await user.click(button('Retirar autorização'));
    await screen.findByText('Antes de falar com a Iris');
    expect(api.calls.at(-1)).toBe('DELETE /v1/me/consents/external_ai_processing');
    expect(screen.queryByText(/Esteve 72/)).toBeNull();
  });

  it('keeps the question when it fails, and asks again for a consent taken back elsewhere', async () => {
    const user = userEvent.setup();
    const { api, request } = fakeApi(true);
    render(<IrisChat request={request} />);
    const field = await screen.findByLabelText('Escrever à Iris');
    api.fail = [429, 'rate_limited'];
    await user.type(field, 'E ontem?{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('muitas perguntas');
    expect(field).toHaveValue('E ontem?');

    api.consent = false;
    await user.click(button('Enviar'));
    await screen.findByText('Antes de falar com a Iris');
  });

  it('shows the 112 at once when the person is unwell, without asking Gemini', async () => {
    const user = userEvent.setup();
    const { api, request } = fakeApi(true);
    const { container } = render(<IrisChat request={request} />);
    const field = await screen.findByLabelText('Escrever à Iris');
    const before = api.calls.length;
    await user.type(field, 'Estou a desmaiar{Enter}');
    expect(screen.getByRole('link', { name: 'Ligar 112' })).toHaveAttribute('href', 'tel:112');
    expect(screen.getByText(/Meça já com uma picada/)).toBeInTheDocument();
    expect(screen.queryByText('Esta resposta ajudou?')).toBeNull();
    expect(api.calls).toHaveLength(before);
    expect(await axeViolations(container)).toEqual([]);
  });

  it('does not write over a new question when the last one fails', async () => {
    const user = userEvent.setup();
    const { request } = fakeApi(true);
    let fail = () => {};
    render(
      <IrisChat
        request={(path, init) =>
          path.endsWith('/messages') ? new Promise((_, reject) => (fail = () => reject(new TypeError('offline')))) : request(path, init)
        }
      />,
    );
    const field = await screen.findByLabelText('Escrever à Iris');
    await user.type(field, 'E ontem?{Enter}');
    await user.type(field, 'E hoje?');
    act(() => fail());
    await screen.findByRole('alert');
    expect(field).toHaveValue('E hoje?');
  });

  it('can try again when the API does not answer', async () => {
    const user = userEvent.setup();
    const { request } = fakeApi(true);
    let down = true;
    render(<IrisChat request={(path, init) => (down ? Promise.reject(new TypeError('offline')) : request(path, init))} />);
    await screen.findByRole('alert');
    down = false;
    await user.click(button('Tentar outra vez'));
    await screen.findByLabelText('Escrever à Iris');
  });
});

describe('ReportSummary', () => {
  it('switches between plain and technical language, and asks Iris when there is no summary', async () => {
    const user = userEvent.setup();
    const { api, request } = fakeApi();
    const { container, rerender } = render(
      <ReportSummary request={request} reportId="r1" irisSummary={null}>
        <p>TIR 72 %; CV 33,1 %</p>
      </ReportSummary>,
    );
    expect(screen.queryByText(/TIR 72/)).toBeNull();
    await user.click(button('Pedir resumo simples à Iris'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Autorize primeiro a Iris');
    api.consent = true;
    await user.click(button('Pedir resumo simples à Iris'));
    await screen.findByText('Correu bem.');
    await user.click(button('Linguagem técnica'));
    expect(screen.getByText(/TIR 72/)).toBeInTheDocument();
    expect(screen.queryByText('Correu bem.')).toBeNull();
    expect(await axeViolations(container)).toEqual([]);

    // Another report never shows the summary of this one.
    rerender(
      <ReportSummary request={request} reportId="r2" irisSummary={null}>
        {null}
      </ReportSummary>,
    );
    await user.click(button('Linguagem simples'));
    expect(screen.getByText('Este relatório ainda não tem um resumo simples.')).toBeInTheDocument();
  });

  it('speaks English too', async () => {
    const { request } = fakeApi();
    render(
      <ReportSummary request={request} reportId="r1" irisSummary="It went well.">
        {null}
      </ReportSummary>,
    );
    act(() => applyLocale('en'));
    await waitFor(() => expect(button('Plain language')).toHaveAttribute('aria-pressed', 'true'));
    expect(screen.getByText('It went well.')).toBeInTheDocument();
  });
});
