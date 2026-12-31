import { QueryClient } from '@tanstack/react-query';

import { ApiError } from '../../api/client';
import { MINUTE } from '../../lib/dates';

/**
 * What the API answered, kept while the portal is open: going back to a page
 * shows it at once, and asks again in the background if it is older than 30
 * seconds. Pages that follow someone live also ask again by themselves
 * (`refetchInterval`), only while they are in front.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: MINUTE / 2,
      // An answer of the API will not change by asking again; a lost connection may.
      retry: (failures, error) => !(error instanceof ApiError) && failures < 1,
      retryDelay: 1000,
    },
  },
});
