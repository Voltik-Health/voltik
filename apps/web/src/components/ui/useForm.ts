import { useRef, useState, type FormEvent } from 'react';
import { flushSync } from 'react-dom';

import { ApiError } from '../../api/client';

type Values = Record<string, string | boolean>;
/** What is wrong, by field. A field that is not here is fine. */
export type Errors<V> = Partial<Record<keyof V, string>>;

/**
 * The state of a form: what is written in each field and what is wrong with it.
 * `validate` looks at everything when the person sends the form; nothing goes to
 * the API while it finds something. The fields have the names of the API, so an
 * error of the server lands in the right one.
 */
export function useForm<V extends Values>(initial: V, validate: (values: V) => Errors<V>) {
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useState<Errors<V>>({});
  const ref = useRef<HTMLFormElement>(null);

  /** Changes one field and takes away its error. */
  function set<K extends keyof V>(name: K, value: V[K]) {
    setValues((all) => ({ ...all, [name]: value }));
    setErrors((all) => ({ ...all, [name]: undefined }));
  }

  /** What a field needs: `<TextField label="Nome" {...field('full_name')} />`. */
  function field<K extends keyof V & string>(name: K) {
    return { name, value: values[name], error: errors[name], onChange: (value: V[K]) => set(name, value) };
  }

  /** Shows the errors and puts the focus on the first wrong field. */
  function show(found: Errors<V>) {
    flushSync(() => setErrors(found)); // drawn now, so the field is already marked when we look for it
    const wrong = ref.current?.querySelector<HTMLElement>('[aria-invalid="true"]');
    (wrong?.querySelector('input') ?? wrong)?.focus(); // in a group of radio buttons, the first of them
  }

  const onSubmit = (save: (values: V) => void) => (event: FormEvent) => {
    event.preventDefault();
    const found = validate(values);
    if (Object.values(found).some(Boolean)) show(found);
    else save(values);
  };

  /** Puts the errors of the API in their fields. Says whether there was any to put. */
  function showServerErrors(error: unknown, message: string): boolean {
    if (!(error instanceof ApiError)) return false;
    const names = error.details.map((d) => d.field).filter((name) => name in values);
    if (names.length) show(Object.fromEntries(names.map((name) => [name, message])) as Errors<V>);
    return names.length > 0;
  }

  return { ref, values, set, field, onSubmit, showServerErrors };
}
