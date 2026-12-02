import { Link } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import './SimplePage.css';

const copy: Localized<{ title: string; heading: string; text: string; home: string }> = {
  pt: {
    title: 'Página não encontrada | Voltik',
    heading: 'Esta página não existe',
    text: 'O endereço pode estar errado ou a página mudou de sítio.',
    home: 'Ir para a página inicial',
  },
  en: {
    title: 'Page not found | Voltik',
    heading: 'This page does not exist',
    text: 'The address may be wrong, or the page has moved.',
    home: 'Go to the home page',
  },
};

export function NotFoundPage() {
  const t = useCopy(copy);
  return (
    <>
      <title>{t.title}</title>
      <section className="simple-page" aria-labelledby="notfound-title">
        <h1 id="notfound-title">{t.heading}</h1>
        <p>{t.text}</p>
        <Link to="/" className="button button--start button--large">
          {t.home}
        </Link>
      </section>
    </>
  );
}
