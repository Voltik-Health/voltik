import { parsePhone } from '../../lib/person';
import { useCopy } from '../i18n/useLocale';

const pt = {
  short: 'Faltam números. Em Portugal são 9, por exemplo 912 345 678.',
  long: 'Tem números a mais. Em Portugal são 9, por exemplo 912 345 678.',
  unknown: 'Não parece um número português. Se for de outro país, comece por + e o indicativo, por exemplo +34 612 345 678.',
};
const en: typeof pt = {
  short: 'Some digits are missing. In Portugal there are 9, for example 912 345 678.',
  long: 'There are too many digits. In Portugal there are 9, for example 912 345 678.',
  unknown: 'It does not look like a Portuguese number. If it is from another country, start with + and the country code, for example +34 612 345 678.',
};

/** What is wrong with a phone number, in words. Nothing when it is fine. */
export function usePhoneProblem() {
  const t = useCopy({ pt, en });
  return (typed: string) => {
    const phone = parsePhone(typed);
    return 'problem' in phone ? t[phone.problem] : undefined;
  };
}
