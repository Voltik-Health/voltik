import { Link } from 'react-router';

import './SimplePage.css';

export function NotFoundPage() {
  return (
    <>
      <title>Página não encontrada | Voltik</title>
      <section className="simple-page" aria-labelledby="notfound-title">
        <h1 id="notfound-title">Esta página não existe</h1>
        <p>O endereço pode estar errado ou a página mudou de sítio.</p>
        <Link to="/" className="button button--primary">
          Ir para a página inicial
        </Link>
      </section>
    </>
  );
}
