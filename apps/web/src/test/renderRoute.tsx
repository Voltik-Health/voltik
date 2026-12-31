import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider, type RouteObject } from 'react-router';

import { SessionProvider } from '../features/session/SessionProvider';
import { routes } from '../router';

/**
 * The route tree with every lazy page already loaded, so a test renders the
 * page at once, as if its chunk were cached. router.test.tsx checks the lazy
 * routes themselves.
 */
async function loadLazy(list: RouteObject[]): Promise<RouteObject[]> {
  return Promise.all(
    list.map(async (route) => {
      const loaded = typeof route.lazy === 'function' ? await route.lazy() : {};
      const children = route.children ? await loadLazy(route.children) : undefined;
      return { ...route, ...loaded, lazy: undefined, children } as RouteObject;
    }),
  );
}

const loadedRoutes = await loadLazy(routes);

/** Renders the real route tree at `path`, in memory. */
export function renderRoute(path = '/') {
  const router = createMemoryRouter(loadedRoutes, { initialEntries: [path] });
  return {
    router,
    ...render(
      <SessionProvider>
        <RouterProvider router={router} />
      </SessionProvider>,
    ),
  };
}
