import { useEffect, useId, useState } from 'react';
import { Link, useLocation } from 'react-router';

import { ThemeToggle } from '../features/theme/ThemeToggle';
import { CloseIcon, MenuIcon, VoltikMark } from './icons';
import { HeaderAuthLink } from './StartLink';

// Same links on every page: "/#..." scrolls on the landing page and
// brings the visitor back to it from /entrar.
const SECTIONS = [
  { href: '/#como-funciona', label: 'Como funciona' },
  { href: '/#iris', label: 'Iris' },
  { href: '/#para-quem', label: 'Para quem' },
  { href: '/#perguntas', label: 'Perguntas frequentes' },
  { href: '/medicos', label: 'Para médicos' },
  { href: '/empresas', label: 'Para empresas' },
];

/** Section anchors are plain links; whole pages go through the router. */
function NavItem({ href, label, onClick }: { href: string; label: string; onClick?: () => void }) {
  return href.includes('#') ? (
    <a href={href} onClick={onClick}>
      {label}
    </a>
  ) : (
    <Link to={href} onClick={onClick}>
      {label}
    </Link>
  );
}

export function SiteHeader() {
  const [open, setOpen] = useState(false);
  const menuId = useId();
  const { pathname } = useLocation();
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
          <Link to="/" className="brand" aria-label="Voltik, página inicial" onClick={() => setOpen(false)}>
            <VoltikMark size={34} />
            <span className="brand__name" aria-hidden>
              Voltik
            </span>
          </Link>

          <nav className="site-nav" aria-label="Principal">
            {SECTIONS.map((s) => (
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
            {SECTIONS.map((s) => (
              <NavItem key={s.href} {...s} onClick={() => setOpen(false)} />
            ))}
          </nav>
          <div className="mobile-menu__row">
            <span>Tema</span>
            <ThemeToggle />
          </div>
          <HeaderAuthLink pathname={pathname} size="large" className="mobile-menu__cta" onClick={() => setOpen(false)} />
        </div>
      </header>
    </>
  );
}
