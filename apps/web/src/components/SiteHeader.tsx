import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { Link, useLocation } from 'react-router';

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

type Item = { href: string; label: string };

// Same links on every page: "/#..." scrolls on the landing page and
// brings the visitor back to it from any other page.
const BEFORE: Item[] = [
  { href: '/#como-funciona', label: 'Como funciona' },
  { href: '/#iris', label: 'Iris' },
];
const AFTER: Item[] = [{ href: '/#perguntas', label: 'Perguntas frequentes' }];

/** The four audiences, side by side. The home page is the one for people with diabetes. */
const AUDIENCES: (Item & { text: string; icon: ReactNode })[] = [
  { href: '/', label: 'Pessoas com diabetes', text: 'Previsão, alertas a tempo e a Iris', icon: <HeartPulseIcon /> },
  { href: '/familias', label: 'Famílias e cuidadores', text: 'Acompanhar quem gosta, à distância', icon: <UsersIcon /> },
  { href: '/medicos', label: 'Médicos', text: 'Portal, relatórios e teleconsultas', icon: <StethoscopeIcon /> },
  { href: '/empresas', label: 'Empresas', text: 'Plano empresarial para equipas', icon: <BriefcaseIcon /> },
];

/** Section anchors are plain links; whole pages go through the router. */
function NavItem({ href, label, onClick, children }: Item & { onClick?: () => void; children?: ReactNode }) {
  const content = children ?? label;
  return href.includes('#') ? (
    <a href={href} onClick={onClick}>
      {content}
    </a>
  ) : (
    <Link to={href} onClick={onClick}>
      {content}
    </Link>
  );
}

/** Desktop "Para quem" disclosure: a button that shows the four audience links. */
function AudienceMenu() {
  const [open, setOpen] = useState(false);
  const panelId = useId();
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
    const onPointer = (e: PointerEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    window.addEventListener('keydown', onKey);
    window.addEventListener('pointerdown', onPointer);
    return () => {
      window.removeEventListener('keydown', onKey);
      window.removeEventListener('pointerdown', onPointer);
    };
  }, [open]);

  return (
    <div
      className="audience-menu"
      ref={ref}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) setOpen(false);
      }}
    >
      <button
        type="button"
        className="audience-menu__button"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen((v) => !v)}
      >
        Para quem
        <ChevronDownIcon width={16} height={16} />
      </button>
      <div id={panelId} className="audience-menu__panel" hidden={!open}>
        <ul>
          {AUDIENCES.map((a) => (
            <li key={a.href}>
              <Link to={a.href} className="audience-menu__item" onClick={() => setOpen(false)}>
                <span className="audience-menu__icon" aria-hidden>
                  {a.icon}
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
  const [open, setOpen] = useState(false);
  const menuId = useId();
  const { pathname } = useLocation();
  const close = () => setOpen(false);

  // Links in the menu close it themselves; Escape closes it too.
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open]);

  return (
    <>
      <div className="announce" role="note">
        <span className="announce__dot" aria-hidden />
        <p>
          <strong>A Voltik está em desenvolvimento ativo.</strong> O lançamento oficial está para breve.
        </p>
      </div>

      <header className="site-header">
        <div className="site-header__bar">
          <Link to="/" className="brand" aria-label="Voltik, página inicial" onClick={close}>
            <VoltikMark size={34} />
            <span className="brand__name" aria-hidden>
              Voltik
            </span>
          </Link>

          <nav className="site-nav" aria-label="Principal">
            {BEFORE.map((s) => (
              <NavItem key={s.href} {...s} />
            ))}
            <AudienceMenu />
            {AFTER.map((s) => (
              <NavItem key={s.href} {...s} />
            ))}
          </nav>

          <div className="site-header__actions">
            <span className="site-header__theme">
              <ThemeToggle />
            </span>
            <HeaderAuthLink pathname={pathname} className="site-header__cta" />
            <button
              type="button"
              className="icon-button site-header__burger"
              aria-expanded={open}
              aria-controls={menuId}
              aria-label={open ? 'Fechar menu' : 'Abrir menu'}
              onClick={() => setOpen((v) => !v)}
            >
              {open ? <CloseIcon /> : <MenuIcon />}
            </button>
          </div>
        </div>

        <div id={menuId} className="mobile-menu" hidden={!open}>
          <nav aria-label="Menu">
            {BEFORE.map((s) => (
              <NavItem key={s.href} {...s} onClick={close} />
            ))}
            <p className="mobile-menu__group" id={`${menuId}-who`}>
              Para quem
            </p>
            <ul className="mobile-menu__audiences" aria-labelledby={`${menuId}-who`}>
              {AUDIENCES.map((a) => (
                <li key={a.href}>
                  <NavItem href={a.href} label={a.label} onClick={close}>
                    <span className="audience-menu__icon" aria-hidden>
                      {a.icon}
                    </span>
                    {a.label}
                  </NavItem>
                </li>
              ))}
            </ul>
            {AFTER.map((s) => (
              <NavItem key={s.href} {...s} onClick={close} />
            ))}
          </nav>
          <div className="mobile-menu__row">
            <span>Tema</span>
            <ThemeToggle />
          </div>
          <HeaderAuthLink pathname={pathname} size="large" className="mobile-menu__cta" onClick={close} />
        </div>
      </header>
    </>
  );
}
