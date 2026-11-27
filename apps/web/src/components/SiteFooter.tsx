import { Link } from 'react-router';

import { MailIcon, VoltikMark } from './icons';
import { StartLink } from './StartLink';

export const CONTACT_EMAIL = 'voltik.startup@gmail.com';

type FooterLink = { label: string; href: string; internal?: boolean };

const columns: { title: string; links: FooterLink[] }[] = [
  {
    title: 'Produto',
    links: [
      { label: 'Como funciona', href: '/#como-funciona' },
      { label: 'Porque avisar antes', href: '/#porque' },
      { label: 'Iris, a assistente', href: '/#iris' },
      { label: 'Perguntas frequentes', href: '/#perguntas' },
    ],
  },
  {
    title: 'Para quem',
    links: [
      { label: 'Pessoas com diabetes', href: '/', internal: true },
      { label: 'Família e cuidadores', href: '/familias', internal: true },
      { label: 'Profissionais de saúde', href: '/medicos', internal: true },
      { label: 'Empresas', href: '/empresas', internal: true },
    ],
  },
  {
    title: 'Conta',
    links: [
      { label: 'Criar conta', href: '/registar', internal: true },
      { label: 'Entrar', href: '/entrar', internal: true },
      { label: 'Privacidade e dados', href: '/privacidade', internal: true },
    ],
  },
];

const legal: FooterLink[] = [
  { label: 'Termos e condições', href: '/termos' },
  { label: 'Política de privacidade', href: '/privacidade' },
  { label: 'Segurança', href: '/seguranca' },
  { label: 'Cookies', href: '/cookies' },
];

export function SiteFooter() {
  return (
    <footer className="site-footer">
      <div className="site-footer__card">
        <div className="site-footer__top">
          <div className="site-footer__brand">
            <div className="site-footer__logo">
              <VoltikMark size={36} />
              <span>Voltik</span>
            </div>
            <p className="site-footer__tagline">Antecipa. Protege. Acompanha.</p>
            <p className="site-footer__about">
              Monitorização contínua da glicose que avisa antes de a glicemia baixar, para si e para quem cuida de si.
            </p>
          </div>
          <StartLink className="site-footer__cta" />
        </div>

        <nav className="site-footer__nav" aria-label="Rodapé">
          {columns.map((col) => (
            <div key={col.title}>
              <h2>{col.title}</h2>
              <ul>
                {col.links.map((l) => (
                  <li key={l.label}>
                    {l.internal ? <Link to={l.href}>{l.label}</Link> : <a href={l.href}>{l.label}</a>}
                  </li>
                ))}
              </ul>
            </div>
          ))}
          <div>
            <h2>Contacto</h2>
            <ul>
              <li>
                <a href={`mailto:${CONTACT_EMAIL}`} className="site-footer__mail">
                  <MailIcon width={18} height={18} />
                  <span>{CONTACT_EMAIL}</span>
                </a>
              </li>
              <li>
                <Link to="/seguranca">Reportar uma falha de segurança</Link>
              </li>
            </ul>
          </div>
        </nav>

        <p className="site-footer__disclaimer">
          <strong>A Voltik não é um dispositivo médico.</strong> As previsões ajudam a decidir mais cedo, mas não
          substituem o seu médico nem o plano que combinou com ele. Numa emergência, ligue 112.
        </p>

        <div className="site-footer__bottom">
          <p>© {new Date().getFullYear()} Voltik Health. Todos os direitos reservados.</p>
          <ul className="site-footer__legal">
            {legal.map((l) => (
              <li key={l.href}>
                <Link to={l.href}>{l.label}</Link>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </footer>
  );
}
