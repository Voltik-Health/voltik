import { TextField } from '../../components/ui/Field';
import { useCopy } from '../i18n/useLocale';

const pt = {
  about: 'Servem para as cores e para o tempo no intervalo. Os alertas tocam com valores muito baixos, muito altos ou quando há risco de ficar baixo. Use os limites que combinou com o seu médico.',
  low: 'Baixo, abaixo de',
  high: 'Alto, acima de',
  note: 'Não sabe? Deixe 70 e 180. Pode mudar mais tarde no Perfil.',
};
const en: typeof pt = {
  about: 'They set the colours and your time in range. Alerts sound for very low or very high values, or when there is a risk of a low. Use the limits you agreed with your doctor.',
  low: 'Low, below',
  high: 'High, above',
  note: 'Not sure? Keep 70 and 180. You can change them later in Profile.',
};

type Limit = { name: string; value: string; error?: string; onChange: (value: string) => void };

/** The two ends of the person's own range. `field` of useForm gives each one what it needs. */
export function LimitsFields({ low, high }: { low: Limit; high: Limit }) {
  const t = useCopy({ pt, en });
  return (
    <>
      <p className="lede">{t.about}</p>
      <div className="form__pair">
        <TextField label={t.low} unit="mg/dL" inputMode="numeric" autoComplete="off" {...low} />
        <TextField label={t.high} unit="mg/dL" inputMode="numeric" autoComplete="off" {...high} />
      </div>
      <p className="muted">{t.note}</p>
    </>
  );
}
