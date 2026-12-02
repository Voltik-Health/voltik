import { CONTACT_EMAIL } from '../components/SiteFooter';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import './SimplePage.css';

const copy: Localized<{ title: string; heading: string; text: string; home: string }> = {
  pt: {
    title: 'Erro | Voltik',
    heading: 'A página não carregou',
    text: `Recarregue a página. Se o erro continuar, escreva para ${CONTACT_EMAIL}.`,
    home: 'Ir para a página inicial',
  },
  en: {
    title: 'Error | Voltik',
    heading: 'The page did not load',
    text: `Reload the page. If the error persists, write to ${CONTACT_EMAIL}.`,
    home: 'Go to the home page',
  },
};

/** Shown when a route throws. Rendered outside SiteLayout, so it brings its own <main>. */
export function ErrorPage() {
  const t = useCopy(copy);
  return (
    <main id="conteudo">
      <title>{t.title}</title>
      <section className="simple-page" aria-labelledby="error-title">
        <h1 id="error-title">{t.heading}</h1>
        <p>{t.text}</p>
        {/* A full reload, not a router link: the router is what just failed. */}
        <a href="/" className="button button--start button--large">
          {t.home}
        </a>
      </section>
    </main>
  );
}
