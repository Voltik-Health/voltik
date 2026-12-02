import { render, screen } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { renderRoute } from '../test/renderRoute';
import { ErrorPage } from './ErrorPage';

describe('404 page', () => {
  it('sends people home with the main button style', () => {
    renderRoute('/nao-existe');
    expect(screen.getByRole('heading', { level: 1, name: 'Esta página não existe' })).toBeInTheDocument();
    const home = screen.getByRole('link', { name: 'Ir para a página inicial' });
    expect(home).toHaveAttribute('href', '/');
    // A class that exists in global.css (button--primary never did).
    expect(home).toHaveClass('button', 'button--start', 'button--large');
    expect(document.title).toBe('Página não encontrada | Voltik');
  });
});

describe('error page', () => {
  it('is shown when a route throws, with its own <main> and a full reload home', () => {
    // React logs the thrown error; keep the test output clean.
    vi.spyOn(console, 'error').mockImplementation(() => {});
    function Broken(): never {
      throw new Error('boom');
    }
    const router = createMemoryRouter([{ path: '/', element: <Broken />, errorElement: <ErrorPage /> }]);
    render(<RouterProvider router={router} />);

    expect(screen.getByRole('heading', { level: 1, name: 'A página não carregou' })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveAttribute('id', 'conteudo');
    const home = screen.getByRole('link', { name: 'Ir para a página inicial' });
    expect(home).toHaveAttribute('href', '/');
    expect(home).toHaveClass('button', 'button--start', 'button--large');
    expect(screen.getByText(/voltik\.startup@gmail\.com/)).toBeInTheDocument();
    vi.restoreAllMocks();
  });
});
