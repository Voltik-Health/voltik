import { ApiError } from '../../api/client';
import { useErrorText } from './useErrorText';

type Props = {
  error: unknown;
  /** What this form says about some codes of the API, when it can be clearer than the usual words. */
  texts?: Record<string, string>;
};

/** Why something was not saved, at the end of a form. It is read out as soon as it appears. */
export function FormError({ error, texts = {} }: Props) {
  const errorText = useErrorText();
  if (!error) return null;
  const own = error instanceof ApiError ? texts[error.code] : undefined;
  return (
    <p className="field__error" role="alert">
      {own ?? errorText(error)}
    </p>
  );
}
