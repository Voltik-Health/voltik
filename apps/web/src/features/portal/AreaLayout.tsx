import { useEffect, type ReactNode } from 'react';
import { Link, Navigate, NavLink, Outlet, useLocation, useNavigate } from 'react-router';

import type { FollowedPatientList } from '../../api/types';
import { VoltikMark } from '../../components/icons';
import { Avatar } from '../../components/ui/Avatar';
import { PEOPLE } from '../care/paths';
import { LanguageMenu } from '../i18n/LanguageSwitcher';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useMe } from '../session/sessionContext';
import { ThemeToggle } from '../theme/ThemeToggle';
import { AREAS, areasOf, saveArea, type AreaId } from './areas';
import { LISTS, useGet } from './data';

const copy = {
  pt: { nav: 'Portal', area: 'Ver o portal como', profile: 'Perfil', home: 'Voltik, início do portal', unseen: 'por ver' },
  en: { nav: 'Portal', area: 'See the portal as', profile: 'Profile', home: 'Voltik, home of the portal', unseen: 'not seen yet' },
};

/**
 * The frame of one part of the portal. The menu is one list, the same on every
 * screen: portal.css puts it at the side when there is room and at the bottom on
 * a phone. Whoever does not have this profile goes back to /portal.
 */
export function AreaLayout({ area: id }: { area: AreaId }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const me = useMe();
  const area = AREAS[id];
  const mine = areasOf(me);
  const allowed = mine.includes(area);
  const followed = useGet<FollowedPatientList>(allowed && id === 'cuidador' ? PEOPLE : null, { every: LISTS });
  const unseen = followed.data?.items.reduce((sum, person) => sum + person.pending_alerts, 0) ?? 0;

  useEffect(() => {
    if (allowed) saveArea(id);
  }, [allowed, id]);

  if (!allowed) return <Navigate to="/portal" replace />;

  return (
    <Frame
      side
      home={`/portal/${id}`}
      switcher={
        mine.length > 1 && (
          <label className="portal__area">
            <span className="sr-only">{t.area}</span>
            <select value={id} onChange={(e) => navigate(`/portal/${e.target.value}`)}>
              {mine.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name[locale]}
                </option>
              ))}
            </select>
          </label>
        )
      }
    >
      <nav className="portal__nav" aria-label={t.nav}>
        <ul>
          {area.tabs.map((tab, i) => (
            <li key={tab.to}>
              {/* The first tab is the start of the area: without `end` it would be marked on every page, and not only on its own. */}
              <NavLink to={tab.to} end={i === 0 && !(tab.pages && pathname.startsWith(tab.pages))}>
                {tab.icon}
                <span>{tab.label[locale]}</span>
                {tab.unseen && unseen > 0 && (
                  <b className="portal__count">
                    {unseen} <span className="sr-only">{t.unseen}</span>
                  </b>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
        <NavLink className="portal__me" to={`/portal/${id}/perfil`}>
          <Avatar name={me.full_name} small />
          <span>
            <b>{me.full_name}</b>
            <small>{t.profile}</small>
          </span>
        </NavLink>
      </nav>
    </Frame>
  );
}

type FrameProps = {
  home: string;
  /** With a menu: when there is room, the whole bar goes to the side. */
  side?: boolean;
  switcher?: ReactNode;
  children?: ReactNode;
};

/** The bar with the logo and, around the page, the space of every page of the portal. */
export function Frame({ home, side = false, switcher, children }: FrameProps) {
  const t = useCopy(copy);
  return (
    <div className={`portal__frame ${side ? 'portal__frame--side' : ''}`.trim()}>
      <header className="portal__bar">
        <Link className="brand" to={home} aria-label={t.home}>
          <VoltikMark size={34} />
          <span className="brand__name" aria-hidden>
            Voltik
          </span>
        </Link>
        {switcher}
        {children}
        <div className="portal__tools">
          <LanguageMenu />
          <ThemeToggle />
        </div>
      </header>
      <main id="conteudo" className="portal__main" tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  );
}
