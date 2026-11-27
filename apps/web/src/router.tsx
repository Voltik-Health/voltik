import { createBrowserRouter, type RouteObject } from 'react-router';

import { SiteLayout } from './components/SiteLayout';
import { ErrorPage } from './pages/ErrorPage';
import { LandingPage } from './pages/LandingPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { AuthPage } from './pages/AuthPage';
import { BusinessPage } from './pages/BusinessPage';
import { DoctorsPage } from './pages/DoctorsPage';
import { FamiliesPage } from './pages/FamiliesPage';
import { LegalPage } from './pages/LegalPage';

// Exported on its own so tests can mount the same tree in a memory router.
export const routes: RouteObject[] = [
  {
    element: <SiteLayout />,
    errorElement: <ErrorPage />,
    children: [
      { index: true, element: <LandingPage /> },
      // Sign-up ("Começar agora") and sign-in. DVT-83 wires the real OIDC flow.
      { path: 'registar', element: <AuthPage mode="signup" /> },
      { path: 'entrar', element: <AuthPage mode="signin" /> },
      { path: 'familias', element: <FamiliesPage /> },
      { path: 'medicos', element: <DoctorsPage /> },
      { path: 'empresas', element: <BusinessPage /> },
      { path: 'termos', element: <LegalPage doc="termos" /> },
      { path: 'privacidade', element: <LegalPage doc="privacidade" /> },
      { path: 'seguranca', element: <LegalPage doc="seguranca" /> },
      { path: 'cookies', element: <LegalPage doc="cookies" /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export const router = createBrowserRouter(routes);
