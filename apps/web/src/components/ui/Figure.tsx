import type { ReactNode } from 'react';

/** A figure with its name, inside a `<dl className="figures">`. */
export function Figure({ label, value, unit, note }: { label: string; value: ReactNode; unit?: string; note?: ReactNode }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>
        <strong>{value}</strong>
        {unit && <span> {unit}</span>}
        {note && <small>{note}</small>}
      </dd>
    </div>
  );
}
