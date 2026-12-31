import { useCallback, useEffect, useState, type ReactNode } from 'react';

import { CheckIcon } from '../icons';
import { ToastContext } from './useToast';

const SHOWN_FOR = 5000;

export function ToastProvider({ children }: { children: ReactNode }) {
  // The number makes the same message twice in a row count as a new one.
  const [toast, setToast] = useState<{ message: string; n: number } | null>(null);
  const show = useCallback((message: string) => setToast((last) => ({ message, n: (last?.n ?? 0) + 1 })), []);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), SHOWN_FOR);
    return () => clearTimeout(timer);
  }, [toast]);

  return (
    <ToastContext value={show}>
      {children}
      {/* Always in the page: a screen reader only reads what changes inside a live region it already knows. */}
      <div className="toasts" role="status">
        {toast && (
          <p key={toast.n} className="toast">
            <CheckIcon width={20} height={20} />
            {toast.message}
          </p>
        )}
      </div>
    </ToastContext>
  );
}
