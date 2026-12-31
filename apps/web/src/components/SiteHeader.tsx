import { useCallback, useId, useRef, useState, type ReactNode } from 'react';
import { Link, useLocation } from 'react-router';

import { LanguageMenu, LanguageSwitch } from '../features/i18n/LanguageSwitcher';
import { useCopy, type Localized } from '../features/i18n/useLocale';
import { ThemeToggle } from '../features/theme/ThemeToggle';
import {
  BriefcaseIcon,
  ChevronDownIcon,
  CloseIcon,
  HeartPulseIcon,
  MenuIcon,
  StethoscopeIcon,
  UsersIcon,
  VoltikMark,
} from './icons';
import { HeaderAuthLink } from './StartLink';
import { useDismiss } from './useDismiss';

type Item = { href: string; label: string };
type Audience = Item & { text: string };

// Same links on every page: "/#..." scrolls on the landing page and
// brings the visitor back to it from any other page.
const pt = {
  announceLabel: 'Aviso',
  announceStrong: 'A Voltik é um projeto em desenvolvimento:',
  announceRest: 'ainda não deve ser usada para decisões clínicas.',
  home: 'Voltik, página inicial',
  mainNav: 'Principal',
  before: [
    { href: '/#como-funciona', label: 'Como funciona' },
    { href: '/#iris', label: 'Iris' },
  ] as Item[],
  after: [{ href: '/#perguntas', label: 'Perguntas frequentes' }] as Item[],
  who: 'Para quem',
  /** The four audiences, side by side. The home page is the one for people with diabetes. */
  audiences: [
    { href: '/', label: 'Pessoas com diabetes', text: 'Previsão experimental, alertas e a Iris' },
    { href: '/familias', label: 'Famílias e cuidadores', text: 'Acompanhar quem gosta, à distância' },
    { href: '/medicos', label: 'Médicos', text: 'Portal, relatórios e teleconsultas' },
    { href: '/empresas', label: 'Empresas', text: 'Plano empresarial para equipas' },
  ] as Audience[],
  openMenu: 'Abrir menu',
  closeMenu: 'Fechar menu',
  mobileNav: 'Menu',
  theme: 'Tema',
  language: 'Idioma',
};

const en: typeof pt = {
  announceLabel: 'Notice',
  announceStrong: 'Voltik is a project in development:',
  announceRest: 'it must not be used for clinical decisions yet.',
  home: 'Voltik, home page',
  mainNav: 'Main',
  before: [
    { href: '/#como-funciona', label: 'How it works' },
    { href: '/#iris', label: 'Iris' },
  ],
  after: [{ href: '/#perguntas', label: 'FAQ' }],
  who: 'Who it’s for',
  audiences: [
    { href: '/', label: 'People with diabetes', text: 'Experimental forecast, alerts and Iris' },
    { href: '/familias', label: 'Families and caregivers', text: 'Look after loved ones from afar' },
    { href: '/medicos', label: 'Doctors', text: 'Portal, reports and video consultations' },
    { href: '/empresas', label: 'Businesses', text: 'A business plan for teams' },
  ],
  openMenu: 'Open menu',
  closeMenu: 'Close menu',
  mobileNav: 'Menu',
  theme: 'Theme',
  language: 'Language',
};

const copy: Localized<typeof pt> = { pt, en };

/** Same order as `audiences`. */
const audienceIcons: ReactNode[] = [<HeartPulseIcon />, <UsersIcon />, <StethoscopeIcon />, <BriefcaseIcon />];

/** All internal links (including section anchors) go through the router to avoid full-page reloads. */
function NavItem({ href, label, onClick, children }: Item & { onClick?: () => void; children?: ReactNode }) {
  const content = children ?? label;
  return (
    <Link to={href} onClick={onClick}>
      {content}
    </Link>
  );
}

/** Desktop "Para quem" disclosure: a button that shows the four audience links. */
function AudienceMenu({ label, audiences }: { label: string; audiences: Audience[] }) {
  const [open, setOpen] = useState(false);
  const close = useCallback(() => setOpen(false), []);
  const panelId = useId();
  const ref = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  useDismiss(open, close, ref, buttonRef);

  return (
    <div
      className="audience-menu"
      ref={ref}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) close();
      }}
    >
      <button
        ref={buttonRef}
        type="button"
        className="audience-menu__button"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen((v) => !v)}
      >
        {label}
        <ChevronDownIcon width={16} height={16} />
      </button>
      <div id={panelId} className="audience-menu__panel" hidden={!open}>
        <ul>
          {audiences.map((a, i) => (
            <li key={a.href}>
              <Link to={a.href} className="audience-menu__item" onClick={close}>
                <span className="audience-menu__icon" aria-hidden>
                  {audienceIcons[i]}
                </span>
                <span>
                  <b>{a.label}</b>
                  <small>{a.text}</small>
                </span>
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

export function SiteHeader() {
  const t = useCopy(copy);
  const [open, setOpen] = useState(false);
  const close = useCallback(() => setOpen(false), []);
  const menuId = useId();
  const { pathname } = useLocation();
  const headerRef = useRef<HTMLElement>(null);
  const burgerRef = useRef<HTMLButtonElement>(null);
  // Links in the menu close it themselves; Escape and outside taps close it too.
  useDismiss(open, close, headerRef, burgerRef);

  return (
    <>
      <aside className="announce" aria-label={t.announceLabel}>
        <span className="announce__dot" aria-hidden />
        <p>
          <strong>{t.announceStrong}</strong> {t.announceRest}
        </p>
      </aside>

      <header className="site-header" ref={headerRef}>
        <div className="site-header__bar">
          <Link to="/" className="brand" aria-label={t.home} onClick={close}>
            <VoltikMark size={34} />
            <span className="brand__name" aria-hidden>
              Voltik
            </span>
          </Link>

          <nav className="site-nav" aria-label={t.mainNav}>
            {t.before.map((s) => (
              <NavItem key={s.href} {...s} />
            ))}
            <AudienceMenu label={t.who} audiences={t.audiences} />
            {t.after.map((s) => (
              <NavItem key={s.href} {...s} />
            ))}
          </nav>

          <div className="site-header__actions">
            <span className="site-header__prefs">
              <LanguageMenu />
              <ThemeToggle />
            </span>
            <HeaderAuthLink pathname={pathname} className="site-header__cta" />
            <button
              ref={burgerRef}
              type="button"
              className="icon-button site-header__burger"
              aria-expanded={open}
              aria-controls={menuId}
              aria-label={open ? t.closeMenu : t.openMenu}
              onClick={() => setOpen((v) => !v)}
            >
              {open ? <CloseIcon /> : <MenuIcon />}
            </button>
          </div>
        </div>

        <div id={menuId} className="mobile-menu" hidden={!open}>
          <nav aria-label={t.mobileNav}>
            {t.before.map((s) => (
              <NavItem key={s.href} {...s} onClick={close} />
            ))}
            <p className="mobile-menu__group" id={`${menuId}-who`}>
              {t.who}
            </p>
            <ul className="mobile-menu__audiences" aria-labelledby={`${menuId}-who`}>
              {t.audiences.map((a, i) => (
                <li key={a.href}>
                  <NavItem href={a.href} label={a.label} onClick={close}>
                    <span className="audience-menu__icon" aria-hidden>
                      {audienceIcons[i]}
                    </span>
                    {a.label}
                  </NavItem>
                </li>
              ))}
            </ul>
            {t.after.map((s) => (
              <NavItem key={s.href} {...s} onClick={close} />
            ))}
          </nav>
          <div className="mobile-menu__row">
            <span>{t.language}</span>
            <LanguageSwitch />
          </div>
          <div className="mobile-menu__row">
            <span>{t.theme}</span>
            <ThemeToggle />
          </div>
          <HeaderAuthLink pathname={pathname} size="large" className="mobile-menu__cta" onClick={close} />
        </div>
      </header>
    </>
  );
}
