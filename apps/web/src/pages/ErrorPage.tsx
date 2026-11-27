import './SimplePage.css';

/** Shown when a route throws. Rendered outside SiteLayout, so it brings its own <main>. */
export function ErrorPage() {
  return (
    <main id="conteudo">
      <title>Erro | Voltik</title>
      <section className="simple-page" aria-labelledby="error-title">
        <h1 id="error-title">A página não carregou</h1>
        <p>Recarregue a página. Se o erro continuar, escreva para voltik.startup@gmail.com.</p>
        <a href="/" className="button button--primary">
          Ir para a página inicial
        </a>
      </section>
    </main>
  );
}
