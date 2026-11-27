import { Link } from 'react-router';

import { LEGAL_UPDATED, legalDocs, type LegalDocId } from '../features/legal/docs';
import './LegalPage.css';

const order: LegalDocId[] = ['termos', 'privacidade', 'seguranca', 'cookies'];
const paths: Record<LegalDocId, string> = {
  termos: '/termos',
  privacidade: '/privacidade',
  seguranca: '/seguranca',
  cookies: '/cookies',
};

export function LegalPage({ doc }: { doc: LegalDocId }) {
  const d = legalDocs[doc];
  return (
    <>
      <title>{`${d.title} | Voltik`}</title>
      <div className="legal">
        <nav className="legal__nav" aria-label="Informação legal">
          {order.map((id) => (
            <Link key={id} to={paths[id]} aria-current={id === doc ? 'page' : undefined}>
              {legalDocs[id].title}
            </Link>
          ))}
        </nav>
        <article className="legal__doc" aria-labelledby="legal-title">
          <h1 id="legal-title">{d.title}</h1>
          <p className="legal__intro">{d.intro}</p>
          <p className="legal__meta">
            Versão provisória, atualizada a {LEGAL_UPDATED}. A versão final é publicada antes do lançamento.
          </p>
          <div className="legal__body">{d.body}</div>
        </article>
      </div>
    </>
  );
}
