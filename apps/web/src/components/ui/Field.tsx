import { useId, type InputHTMLAttributes, type ReactNode, type TextareaHTMLAttributes } from 'react';

type About = {
  label: string;
  hint?: ReactNode;
  /** What is wrong with it, in words that say how to fix it. */
  error?: string;
};

/** The hint and the error are tied to the field with `aria-describedby`, so a screen reader reads them with it. */
function describe(id: string, { hint, error }: Pick<About, 'hint' | 'error'>) {
  const ids = [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(' ');
  return { 'aria-invalid': error ? (true as const) : undefined, 'aria-describedby': ids || undefined };
}

function Notes({ id, hint, error }: { id: string } & Pick<About, 'hint' | 'error'>) {
  return (
    <>
      {error && (
        <p className="field__error" id={`${id}-error`}>
          {error}
        </p>
      )}
      {hint && (
        <p className="field__hint" id={`${id}-hint`}>
          {hint}
        </p>
      )}
    </>
  );
}

type TextProps = About & {
  value: string;
  onChange: (value: string) => void;
  /** Shown inside the field, at the end: 'kg', 'mg/dL'. */
  unit?: string;
} & Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'>;

export function TextField({ label, hint, error, value, onChange, unit, ...input }: TextProps) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <span className="field__box">
        <input id={id} value={value} onChange={(e) => onChange(e.target.value)} {...describe(id, { hint, error })} {...input} />
        {unit && <span aria-hidden>{unit}</span>}
      </span>
      <Notes id={id} hint={hint} error={error} />
    </div>
  );
}

type LongTextProps = About & {
  value: string;
  onChange: (value: string) => void;
} & Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'value' | 'onChange'>;

/** For a text of several lines. */
export function LongTextField({ label, hint, error, value, onChange, ...textarea }: LongTextProps) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <span className="field__box">
        <textarea id={id} value={value} onChange={(e) => onChange(e.target.value)} {...describe(id, { hint, error })} {...textarea} />
      </span>
      <Notes id={id} hint={hint} error={error} />
    </div>
  );
}

export type Option<T extends string = string> = { value: T; label: string; detail?: string; icon?: ReactNode };

type SelectProps = About & {
  name?: string;
  value: string;
  onChange: (value: string) => void;
  options: Option[];
  /** The first line, while nothing is chosen. */
  empty?: string;
};

export function SelectField({ label, hint, error, name, value, onChange, options, empty }: SelectProps) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <span className="field__box field__box--select">
        <select id={id} name={name} value={value} onChange={(e) => onChange(e.target.value)} {...describe(id, { hint, error })}>
          {empty !== undefined && <option value="">{empty}</option>}
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </span>
      <Notes id={id} hint={hint} error={error} />
    </div>
  );
}

type ChoiceProps<T extends string> = About & {
  name: string;
  value: T | '';
  onChange: (value: T) => void;
  options: Option<T>[];
  /** Side by side when there is room, for short answers. */
  inline?: boolean;
};

/** One answer out of a few, all in sight: radio buttons, so the arrow keys move between them. */
export function ChoiceField<T extends string>({ label, hint, error, name, value, onChange, options, inline = false }: ChoiceProps<T>) {
  const id = useId();
  const group = useId();
  return (
    <fieldset className={`choice ${inline ? 'choice--inline' : ''}`.trim()} role="radiogroup" {...describe(id, { hint, error })}>
      <legend>{label}</legend>
      {options.map((o) => (
        <label key={o.value} className="choice__option">
          <input type="radio" name={`${name}${group}`} value={o.value} checked={value === o.value} onChange={() => onChange(o.value)} />
          {o.icon}
          <span>
            <b>{o.label}</b>
            {o.detail && <small>{o.detail}</small>}
          </span>
        </label>
      ))}
      <Notes id={id} hint={hint} error={error} />
    </fieldset>
  );
}

type CheckProps = { label: ReactNode; hint?: ReactNode; error?: string; name?: string; value: boolean; onChange: (value: boolean) => void };

export function CheckField({ label, hint, error, name, value, onChange }: CheckProps) {
  const id = useId();
  return (
    <div className="check">
      <input id={id} type="checkbox" name={name} checked={value} onChange={(e) => onChange(e.target.checked)} {...describe(id, { hint, error })} />
      <label htmlFor={id}>{label}</label>
      <Notes id={id} hint={hint} error={error} />
    </div>
  );
}
