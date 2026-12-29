import { useRef } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query';

import { api } from '../../api/client';
import { MINUTE } from '../../lib/dates';
import { useMe, useSession } from '../session/sessionContext';

/** How often a page that is being looked at asks again: the value of one person, and lists of people. */
export const LIVE = MINUTE;
export const LISTS = 5 * MINUTE;

type Options = {
  /** Asks again by itself, in milliseconds, while the page is in front. */
  every?: number;
  /** Keeps the last answer on the screen while a new one comes (another day, another filter). */
  keep?: boolean;
};

/**
 * Reads from the API: `const meals = useGet<MealList>('/v1/me/meals')`. The answer
 * is kept by person and path, so two pages that ask for the same share it. With
 * `null` it asks for nothing.
 */
export function useGet<T>(path: string | null, { every, keep = false }: Options = {}) {
  const { request } = useSession();
  const me = useMe();
  return useQuery({
    queryKey: [me.id, path],
    queryFn: ({ signal }) => api<T>(request, path!, { signal }),
    enabled: path !== null,
    refetchInterval: every,
    placeholderData: keep ? keepPreviousData : undefined,
  });
}

/** The answers of `T`, each one still in its request. */
type Requests<T extends unknown[]> = { [K in keyof T]: UseQueryResult<T[K]> };

/** Several requests as one, for `<Loaded>`: there when all of them are, failed as soon as one failed. */
export function together<T extends unknown[]>(...queries: Requests<T>) {
  const failed = queries.find((q) => q.isError && q.data === undefined);
  return {
    data: queries.every((q) => q.data !== undefined) ? (queries.map((q) => q.data) as T) : undefined,
    isError: failed !== undefined,
    error: failed?.error,
    isFetching: queries.some((q) => q.isFetching),
    refetch: () => queries.forEach((q) => void q.refetch()),
  };
}

type Change = {
  method: 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  path: string;
  body?: object;
  /** Something new that must not be saved twice: it goes with a key, the same one if the same thing is sent again. */
  once?: boolean;
};

/**
 * Writes to the API: `const send = useSend<Meal>(['/v1/me/meals']);` and then
 * `send.mutate({ method: 'POST', path: '/v1/me/meals', body })`. After it works, asks
 * again for everything that starts with one of the paths in `changes`.
 */
export function useSend<T = null>(changes: string[]) {
  const { request } = useSession();
  const client = useQueryClient();
  const last = useRef({ body: '', key: '' });
  return useMutation({
    mutationFn: ({ path, method, body, once }: Change) => {
      if (!once) return api<T>(request, path, { method, body });
      const text = JSON.stringify(body);
      if (last.current.body !== text) last.current = { body: text, key: crypto.randomUUID() };
      return api<T>(request, path, { method, body: { ...body, idempotency_key: last.current.key } });
    },
    onSuccess: () => {
      last.current = { body: '', key: '' };
      void client.invalidateQueries({ predicate: ({ queryKey }) => changes.some((start) => String(queryKey[1]).startsWith(start)) });
    },
  });
}
