import { useEffect, type RefObject } from 'react';

/**
 * Closes a disclosure (menu, panel) on Escape and, when `ref` is given, on a
 * click or tap outside it. Used by the header's "Para quem" and language menus
 * and by the mobile menu.
 */
export function useDismiss(
  open: boolean,
  close: () => void,
  ref?: RefObject<HTMLElement | null>,
  triggerRef?: RefObject<HTMLElement | null>,
) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        const inside = ref?.current ? ref.current.contains(document.activeElement) : true;
        close();
        if (inside) triggerRef?.current?.focus({ preventScroll: true });
      }
    };
    const onPointer = (e: PointerEvent) => {
      if (ref?.current && !ref.current.contains(e.target as Node)) close();
    };
    window.addEventListener('keydown', onKey);
    if (ref) window.addEventListener('pointerdown', onPointer);
    return () => {
      window.removeEventListener('keydown', onKey);
      window.removeEventListener('pointerdown', onPointer);
    };
  }, [open, close, ref, triggerRef]);
}
