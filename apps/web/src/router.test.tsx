import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { describe, expect, it } from 'vitest';

import { SessionProvider } from './features/session/SessionProvider';
import { routes } from './router';

// The real route tree, with its lazy pages (renderRoute preloads them).

function open(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <SessionProvider>
      <RouterProvider router={router} />
    </SessionProvider>,
  );
  return router;
}

describe('lazy pages', () => {
  it.each([
    ['/medicos', 'Acompanhe os seus doentes com diabetes entre consultas'],
    ['/registar', 'Criar conta na Voltik'],
    ['/privacidade', 'Política de privacidade'],
  ])('%s loads its own chunk and renders', async (path, title) => {
    open(path);
    expect(await screen.findByRole('heading', { level: 1, name: title })).toBeInTheDocument();
  });
});

describe('navigation', () => {
  it('moves focus to the new page’s h1, so screen readers hear the page changed', async () => {
    const user = userEvent.setup();
    const router = open('/');
    // The first load leaves focus alone.
    expect(document.activeElement).toBe(document.body);

    const footer = screen.getByRole('contentinfo');
    await user.click(within(footer).getByRole('link', { name: 'Política de privacidade' }));
    const h1 = await screen.findByRole('heading', { level: 1, name: 'Política de privacidade' });
    expect(router.state.location.pathname).toBe('/privacidade');
    expect(h1).toHaveFocus();
    expect(h1).toHaveAttribute('tabindex', '-1');
  });
});
