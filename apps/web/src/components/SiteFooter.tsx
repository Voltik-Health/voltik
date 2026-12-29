import { Link } from 'react-router';

import { useCopy, type Localized } from '../features/i18n/useLocale';
import { MailIcon, VoltikMark } from './icons';
import { StartLink } from './StartLink';

export const CONTACT_EMAIL = 'voltik.startup@gmail.com';

/** A page without React (public/apresentacao): the browser has to ask the server for it. */
const PRESENTATION = '/apresentacao/';

type FooterLink = { label: string; href: string; internal?: boolean };

const pt = {
  tagline: 'Antecipa. Protege. Acompanha.',
  about: 'Monitorização contínua da glicose que avisa antes de a glicemia baixar, para si e para quem cuida de si.',
  nav: 'Rodapé',
  columns: [
    {
      title: 'Produto',
      links: [
        { label: 'Como funciona', href: '/#como-funciona' },
        { label: 'Porque avisar antes', href: '/#porque' },
        { label: 'Iris, a assistente', href: '/#iris' },
        { label: 'Perguntas frequentes', href: '/#perguntas' },
        { label: 'O portal em vídeo', href: PRESENTATION },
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
  ] as { title: string; links: FooterLink[] }[],
  contact: 'Contacto',
  reportFlaw: 'Reportar uma falha de segurança',
  disclaimerStrong: 'A Voltik não é um dispositivo médico.',
  disclaimerRest:
    'As previsões ajudam a decidir mais cedo, mas não substituem o seu médico nem o plano que combinou com ele. Numa emergência, ligue 112.',
  rights: 'Todos os direitos reservados.',
  legal: [
    { label: 'Termos e condições', href: '/termos' },
    { label: 'Política de privacidade', href: '/privacidade' },
    { label: 'Segurança', href: '/seguranca' },
    { label: 'Cookies', href: '/cookies' },
  ] as FooterLink[],
};

const en: typeof pt = {
  tagline: 'Anticipate. Protect. Support.',
  about: 'Continuous glucose monitoring that warns you before your glucose drops, for you and for the people who care for you.',
  nav: 'Footer',
  columns: [
    {
      title: 'Product',
      links: [
        { label: 'How it works', href: '/#como-funciona' },
        { label: 'Why warn early', href: '/#porque' },
        { label: 'Iris, the assistant', href: '/#iris' },
        { label: 'FAQ', href: '/#perguntas' },
        { label: 'The portal on video (in Portuguese)', href: PRESENTATION },
      ],
    },
    {
      title: 'Who it’s for',
      links: [
        { label: 'People with diabetes', href: '/', internal: true },
        { label: 'Family and caregivers', href: '/familias', internal: true },
        { label: 'Health professionals', href: '/medicos', internal: true },
        { label: 'Businesses', href: '/empresas', internal: true },
      ],
    },
    {
      title: 'Account',
      links: [
        { label: 'Create account', href: '/registar', internal: true },
        { label: 'Sign in', href: '/entrar', internal: true },
        { label: 'Privacy and data', href: '/privacidade', internal: true },
      ],
    },
  ],
  contact: 'Contact',
  reportFlaw: 'Report a security issue',
  disclaimerStrong: 'Voltik is not a medical device.',
  disclaimerRest:
    'Forecasts help you act sooner, but they do not replace your doctor or the plan you agreed with them. In an emergency, call 112.',
  rights: 'All rights reserved.',
  legal: [
    { label: 'Terms and conditions', href: '/termos' },
    { label: 'Privacy policy', href: '/privacidade' },
    { label: 'Security', href: '/seguranca' },
    { label: 'Cookies', href: '/cookies' },
  ],
};

const copy: Localized<typeof pt> = { pt, en };

export function SiteFooter() {
  const t = useCopy(copy);
  return (
    <footer className="site-footer">
      <div className="site-footer__card">
        <div className="site-footer__top">
          <div className="site-footer__brand">
            <div className="site-footer__logo">
              <VoltikMark size={36} />
              <span>Voltik</span>
            </div>
            <p className="site-footer__tagline">{t.tagline}</p>
            <p className="site-footer__about">{t.about}</p>
          </div>
          <StartLink className="site-footer__cta" />
        </div>

        <nav className="site-footer__nav" aria-label={t.nav}>
          {t.columns.map((col) => (
            <div key={col.title}>
              <h2>{col.title}</h2>
              <ul>
                {col.links.map((l) => (
                  <li key={l.href}>
                    {l.href.startsWith('/') ? (
                      <Link to={l.href} reloadDocument={l.href === PRESENTATION}>
                        {l.label}
                      </Link>
                    ) : (
                      <a href={l.href}>{l.label}</a>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          ))}
          <div>
            <h2>{t.contact}</h2>
            <ul>
              <li>
                <a href={`mailto:${CONTACT_EMAIL}`} className="site-footer__mail">
                  <MailIcon width={18} height={18} />
                  <span>{CONTACT_EMAIL}</span>
                </a>
              </li>
              <li>
                <Link to="/seguranca">{t.reportFlaw}</Link>
              </li>
            </ul>
          </div>
        </nav>

        <p className="site-footer__disclaimer">
          <strong>{t.disclaimerStrong}</strong> {t.disclaimerRest}
        </p>

        <div className="site-footer__bottom">
          <p>
            © {new Date().getFullYear()} Voltik Health. {t.rights}
          </p>
          <ul className="site-footer__legal">
            {t.legal.map((l) => (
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
