import { useErrorText } from './useErrorText';

/** Why something was not saved, at the end of a form. It is read out as soon as it appears. */
export function FormError({ error }: { error: unknown }) {
  const text = useErrorText();
  return error ? (
    <p className="field__error" role="alert">
      {text(error)}
    </p>
  ) : null;
}
