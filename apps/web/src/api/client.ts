// The one place that talks to the API. Every page goes through `api()`, so an
// answer that is not a success is always the same kind of error.
import type { ApiErrorBody, ErrorDetail } from './types';

/** `fetch`, with the session token added (features/session gives it). */
export type Request = (path: string, init?: RequestInit) => Promise<Response>;

/** The API answered that something is wrong. Decide by `code`, never by the message. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: ErrorDetail[];

  constructor(status: number, body: Partial<ApiErrorBody> = {}) {
    super(body.message ?? `HTTP ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.code = body.code ?? 'internal_error';
    this.details = body.details ?? [];
  }
}

/** There is nothing at this address, or it is not for this person: the API never says which. */
export const isMissing = (error: unknown) => error instanceof ApiError && error.status === 404;

/** No answer arrived: there is no internet, or the server is off. */
export class NetworkError extends Error {
  constructor(cause: unknown) {
    super('No answer from the API', { cause });
    this.name = 'NetworkError';
  }
}

type Options = { method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'; body?: unknown; signal?: AbortSignal };

/**
 * Sends a request and reads the JSON of the answer. `fetch` only fails when no
 * answer arrives, so a 404 or a 500 has to be turned into an error here.
 * An answer without content (204) gives `null`.
 */
export async function api<T>(request: Request, path: string, { method = 'GET', body, signal }: Options = {}): Promise<T> {
  let response: Response;
  try {
    response = await request(path, {
      method,
      signal,
      ...(body === undefined ? {} : { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
    });
  } catch (error) {
    if (signal?.aborted) throw error; // the page went away: nobody is waiting for this answer
    throw new NetworkError(error);
  }
  if (!response.ok) throw new ApiError(response.status, await response.json().catch(() => ({})));
  return (response.status === 204 ? null : await response.json()) as T;
}

/** '?from=…&to=…', without the parameters that have no value. */
export function query(params: Record<string, string | number | undefined>): string {
  const search = new URLSearchParams();
  for (const [name, value] of Object.entries(params)) if (value !== undefined && value !== '') search.set(name, String(value));
  return search.size ? `?${search}` : '';
}
