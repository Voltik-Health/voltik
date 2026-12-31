import type { ButtonHTMLAttributes, ReactNode } from 'react';

type Props = ButtonHTMLAttributes<HTMLButtonElement> & {
  /** `primary` once in a view, `soft` beside it, `quiet` for what matters less, `danger` for what cannot be undone. */
  look?: 'primary' | 'soft' | 'quiet' | 'danger';
  large?: boolean;
  icon?: ReactNode;
  /** While the API answers: it shows that it is working, keeps the focus, and does not send twice. */
  busy?: boolean;
};

export function Button({ look = 'primary', large = false, icon, busy = false, className = '', children, onClick, ...props }: Props) {
  return (
    <button
      type="button"
      className={`button button--${look} ${large ? 'button--big' : ''} ${className}`.replace(/\s+/g, ' ').trim()}
      aria-busy={busy || undefined}
      onClick={busy ? (event) => event.preventDefault() : onClick}
      {...props}
    >
      {busy ? <span className="spinner" aria-hidden /> : icon}
      {children}
    </button>
  );
}
