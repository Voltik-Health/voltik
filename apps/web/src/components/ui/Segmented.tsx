import type { CSSProperties } from 'react';

type Props<T extends string> = {
  /** What is being chosen, for screen readers. */
  label: string;
  options: { id: T; label: string }[];
  value: T;
  onChange: (id: T) => void;
};

/** A few views of the same thing, one at a time. The mark slides to the chosen one (ui.css). */
export function Segmented<T extends string>({ label, options, value, onChange }: Props<T>) {
  const at = options.findIndex((o) => o.id === value);
  return (
    <div className="segmented" role="group" aria-label={label} style={{ '--n': options.length, '--at': at } as CSSProperties}>
      {options.map((o) => (
        <button key={o.id} type="button" aria-pressed={o.id === value} onClick={() => onChange(o.id)}>
          {o.label}
        </button>
      ))}
    </div>
  );
}
