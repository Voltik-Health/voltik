import { useEffect, useRef } from 'react';
import { useLocation } from 'react-router';

/**
 * Going to another page inside the site does not load a new document, so a screen
 * reader is not told that the page changed. After each navigation (not the first
 * load) the focus goes to the `<h1>` of the new page, or to `<main>` if it has
 * none. A link to a section (#...) keeps its own place.
 */
export function usePageFocus() {
  const { pathname, hash } = useLocation();
  const firstPath = useRef(pathname);
  useEffect(() => {
    if (firstPath.current === pathname) return;
    firstPath.current = '';
    if (hash) return;
    const heading = document.querySelector<HTMLElement>('#conteudo h1');
    if (heading && !heading.hasAttribute('tabindex')) heading.setAttribute('tabindex', '-1');
    (heading ?? document.getElementById('conteudo'))?.focus({ preventScroll: true });
    // Only the path matters: a new hash on the same page is not a new page.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pathname]);
}
