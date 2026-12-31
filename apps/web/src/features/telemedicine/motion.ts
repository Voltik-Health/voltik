import { flushSync } from 'react-dom';

/**
 * Makes a change of page or of view as one movement: one fades into the other. At
 * once where the browser cannot, or when the person asked for less motion.
 */
export function smoothly(change: () => void): void {
  if (typeof document.startViewTransition !== 'function' || window.matchMedia('(prefers-reduced-motion: reduce)').matches) change();
  else document.startViewTransition(() => flushSync(change));
}
