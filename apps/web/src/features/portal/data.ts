import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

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

type Change = { method: 'POST' | 'PUT' | 'PATCH' | 'DELETE'; path: string; body?: unknown };

/**
 * Writes to the API: `const send = useSend<Meal>(['/v1/me/meals']);` and then
 * `send.mutate({ method: 'POST', path: '/v1/me/meals', body })`. After it works, asks
 * again for everything that starts with one of the paths in `changes`.
 */
export function useSend<T = null>(changes: string[]) {
  const { request } = useSession();
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ path, ...options }: Change) => api<T>(request, path, options),
    onSuccess: () => {
      void client.invalidateQueries({ predicate: ({ queryKey }) => changes.some((start) => String(queryKey[1]).startsWith(start)) });
    },
  });
}

/** A new key for each thing that is created, so that sending it twice does not save it twice. */
export const newKey = () => crypto.randomUUID();
