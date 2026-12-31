import { useCallback, useEffect, useState } from 'react';

/**
 * Loads now, every `everyMs` while the page is visible, when the connection comes
 * back, and on `reload`. What was loaded stays on screen when a later load fails.
 * `load` needs useCallback: another function loads again, and never shows what the
 * previous one brought.
 */
export function useLoad<T>(load: () => Promise<T>, everyMs: number) {
  const [state, setState] = useState<{ load: () => Promise<T>; data?: T; failed: boolean }>({ load, failed: false });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let current = true;
    const run = () =>
      load().then(
        (data) => current && setState({ load, data, failed: false }),
        () => current && setState((s) => ({ load, data: s.load === load ? s.data : undefined, failed: true })),
      );
    void run();
    const timer = window.setInterval(() => document.hidden || void run(), everyMs);
    window.addEventListener('online', run);
    return () => {
      current = false;
      window.clearInterval(timer);
      window.removeEventListener('online', run);
    };
  }, [load, everyMs, attempt]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  return state.load === load ? { data: state.data, failed: state.failed, reload } : { data: undefined, failed: false, reload };
}
