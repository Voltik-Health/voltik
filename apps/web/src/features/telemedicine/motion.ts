import { flushSync } from 'react-dom';

/**
 * Makes a change of page or of view as one movement: what is in both (the ring)
 * travels, the rest fades. At once where the browser cannot, or when the person
 * asked for less motion.
 */
export function smoothly(change: () => void): void {
  if (typeof document.startViewTransition !== 'function' || window.matchMedia('(prefers-reduced-motion: reduce)').matches) change();
  else document.startViewTransition(() => flushSync(change));
}
