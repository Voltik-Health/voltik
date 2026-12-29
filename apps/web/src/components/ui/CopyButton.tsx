import type { ReactNode } from 'react';

import { useCopy } from '../../features/i18n/useLocale';
import { CopyIcon } from '../icons';
import { Button } from './Button';
import { useToast } from './useToast';

const copy = {
  pt: { failed: 'Não foi possível copiar. Selecione o texto e copie-o.' },
  en: { failed: 'It could not be copied. Select the text and copy it.' },
};

type Props = {
  text: string;
  /** What to say once it is copied. */
  done: string;
  look?: 'primary' | 'soft';
  children: ReactNode;
};

/** Copies a text, to be pasted somewhere else. */
export function CopyButton({ text, done, look, children }: Props) {
  const t = useCopy(copy);
  const toast = useToast();
  async function copyText() {
    try {
      await navigator.clipboard.writeText(text);
      toast(done);
    } catch {
      toast(t.failed); // the browser can refuse, for instance outside https
    }
  }
  return (
    <Button look={look} icon={<CopyIcon />} onClick={() => void copyText()}>
      {children}
    </Button>
  );
}
