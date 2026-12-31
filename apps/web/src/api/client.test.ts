import { expect, test, vi } from 'vitest';

import { api, ApiError, NetworkError, query } from './client';

const answer = (status: number, body?: unknown) => vi.fn(() => Promise.resolve(new Response(body === undefined ? null : JSON.stringify(body), { status })));

test('sends the body as JSON and reads the answer', async () => {
  const request = answer(201, { id: 'a' });
  await expect(api(request, '/v1/me/meals', { method: 'POST', body: { meal_type: 'lunch' } })).resolves.toEqual({ id: 'a' });
  expect(request).toHaveBeenCalledWith('/v1/me/meals', expect.objectContaining({ method: 'POST', body: '{"meal_type":"lunch"}' }));
});

test('an answer without content is null', async () => {
  await expect(api(answer(204), '/v1/me/predictions/latest')).resolves.toBeNull();
});

test('an answer that is not a success becomes an error with the code of the API', async () => {
  const details = [{ field: 'phone', issue: 'must be in E.164 format' }];
  const failed = api(answer(400, { code: 'validation_failed', message: 'x', details }), '/v1/me');
  await expect(failed).rejects.toBeInstanceOf(ApiError);
  await expect(failed).rejects.toMatchObject({ status: 400, code: 'validation_failed', details });
});

test('an error page of the proxy, that is not JSON, is still an ApiError', async () => {
  const request = () => Promise.resolve(new Response('<html>502</html>', { status: 502 }));
  await expect(api(request, '/v1/me')).rejects.toMatchObject({ status: 502, code: 'internal_error' });
});

test('no answer at all is a NetworkError, unless the page gave up waiting', async () => {
  const offline = () => Promise.reject(new TypeError('Failed to fetch'));
  await expect(api(offline, '/v1/me')).rejects.toBeInstanceOf(NetworkError);
  await expect(api(offline, '/v1/me', { signal: AbortSignal.abort() })).rejects.toBeInstanceOf(TypeError);
});

test('query() leaves out what has no value', () => {
  expect(query({ from: '2026-12-01', q: '', limit: 20, cursor: undefined })).toBe('?from=2026-12-01&limit=20');
  expect(query({})).toBe('');
});
