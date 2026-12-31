import { createBrowserRouter, type RouteObject } from 'react-router';

import { SiteLayout } from './components/SiteLayout';
import { portalRoute } from './features/portal/routes';
import { ErrorPage } from './pages/ErrorPage';
import { LandingPage } from './pages/LandingPage';
import { NotFoundPage } from './pages/NotFoundPage';

// The landing page ships in the first bundle. The other pages (sign-up and
// sign-in, the audience pages, the legal texts) load on demand, each in its own
// chunk, so the first visit downloads less. React Router waits for a page's
// chunk before it changes the URL, so focus and scroll move once it is there.
const page = <T,>(load: () => Promise<T>, pick: (m: T) => RouteObject['Component']) => async () => ({
  Component: pick(await load()),
});

// Exported on its own so tests can mount the same tree in a memory router.
export const routes: RouteObject[] = [
  {
    element: <SiteLayout />,
    errorElement: <ErrorPage />,
    // Shown while the chunk of a page opened directly (e.g. /medicos) loads.
    HydrateFallback: () => null,
    children: [
      { index: true, element: <LandingPage /> },
      // Sign-up ("Começar agora") and sign-in.
      {
        path: 'registar',
        lazy: page(
          () => import('./pages/AuthPage'),
          (m) => () => <m.AuthPage mode="signup" />,
        ),
      },
      {
        path: 'entrar',
        lazy: page(
          () => import('./pages/AuthPage'),
          (m) => () => <m.AuthPage mode="signin" />,
        ),
      },
      { path: 'familias', lazy: page(() => import('./pages/FamiliesPage'), (m) => m.FamiliesPage) },
      { path: 'medicos', lazy: page(() => import('./pages/DoctorsPage'), (m) => m.DoctorsPage) },
      { path: 'empresas', lazy: page(() => import('./pages/BusinessPage'), (m) => m.BusinessPage) },
      ...(['termos', 'privacidade', 'seguranca', 'cookies'] as const).map((doc) => ({
        path: doc,
        lazy: page(
          () => import('./pages/LegalPage'),
          (m) => () => <m.LegalPage doc={doc} />,
        ),
      })),
      { path: '*', element: <NotFoundPage /> },
    ],
  },
  portalRoute,
];

export const router = createBrowserRouter(routes);
