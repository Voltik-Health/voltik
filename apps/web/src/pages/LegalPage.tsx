import { Link } from 'react-router';

import { useCopy } from '../features/i18n/useLocale';
import { legalCopy, type LegalDocId } from '../features/legal/docs';
import './LegalPage.css';

const order: LegalDocId[] = ['termos', 'privacidade', 'seguranca', 'cookies'];

export function LegalPage({ doc }: { doc: LegalDocId }) {
  const t = useCopy(legalCopy);
  const d = t.docs[doc];
  return (
    <>
      <title>{`${d.title} | Voltik`}</title>
      <div className="legal">
        <nav className="legal__nav" aria-label={t.nav}>
          {order.map((id) => (
            <Link key={id} to={`/${id}`} aria-current={id === doc ? 'page' : undefined}>
              {t.docs[id].title}
            </Link>
          ))}
        </nav>
        <article className="legal__doc" aria-labelledby="legal-title">
          <h1 id="legal-title">{d.title}</h1>
          <p className="legal__intro">{d.intro}</p>
          <p className="legal__meta">{t.provisional}</p>
          <div className="legal__body">{d.body}</div>
        </article>
      </div>
    </>
  );
}
