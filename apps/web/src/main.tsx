import { lazy, StrictMode, Suspense } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router/dom';

import '@fontsource/manrope/latin-600.css';
import '@fontsource/manrope/latin-700.css';
import '@fontsource/manrope/latin-800.css';
import '@fontsource/atkinson-hyperlegible/latin-400.css';
import '@fontsource/atkinson-hyperlegible/latin-700.css';
import './styles/tokens.css';
import './styles/global.css';

import { SessionProvider } from './features/session/SessionProvider';
import { router } from './router';

// `npm run demo` answers the API inside the browser (src/demo/README.md). In any
// other build this is always false, and none of the demo is in the files.
const demo = import.meta.env.VITE_DEMO === 'true';
const DemoPanel = demo && lazy(() => import('./demo/DemoPanel').then((m) => ({ default: m.DemoPanel })));
if (demo) await import('./demo/start').then((m) => m.startDemo());

const root = document.getElementById('root');
if (!root) throw new Error('index.html is missing the #root element');

createRoot(root).render(
  <StrictMode>
    <SessionProvider>
      <RouterProvider router={router} />
      {DemoPanel && (
        <Suspense>
          <DemoPanel />
        </Suspense>
      )}
    </SessionProvider>
  </StrictMode>,
);
