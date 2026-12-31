import { useNavigate } from 'react-router';

import type { GlucoseLimits, GlucoseReading, ManualGlucoseReadingCreate } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { instantOf } from '../../lib/dates';
import { HIGHEST_VALUE, isLow, LOWEST_VALUE, stateOf } from '../../lib/glucose';
import { parseNumber } from '../../lib/numbers';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { CHANGES, PATHS } from './entries';
import { useClock } from './useClock';

const pt = {
  title: 'Registar picada',
  value: 'Que valor deu o medidor?',
  wrong: `Escreva o valor do medidor, de ${LOWEST_VALUE} a ${HIGHEST_VALUE}, sem casas decimais.`,
  save: 'Guardar picada',
  saved: (value: number) => `Picada guardada: ${value} mg/dL`,
};
const en: typeof pt = {
  title: 'Log a finger-prick',
  value: 'What did the meter show?',
  wrong: `Type the value of the meter, from ${LOWEST_VALUE} to ${HIGHEST_VALUE}, without decimals.`,
  save: 'Save finger-prick',
  saved: (value) => `Finger-prick saved: ${value} mg/dL`,
};

const inRange = (value: number | null) => value !== null && Number.isInteger(value) && value >= LOWEST_VALUE && value <= HIGHEST_VALUE;

/** Logs a value of the meter. When it is dangerous now, goes to the home, which says what to do. */
export function PrickDialog({ day, limits, onClose }: { day: string; limits: GlucoseLimits; onClose: () => void }) {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const navigate = useNavigate();
  const send = useSend<GlucoseReading>(CHANGES.prick);
  const clock = useClock(day);
  const { ref, field, onSubmit, showServerErrors } = useForm({ value_mg_dl: '', measured_at: clock.start }, (v) => ({
    value_mg_dl: inRange(parseNumber(v.value_mg_dl)) ? undefined : t.wrong,
    measured_at: clock.problem(v.measured_at),
  }));

  const save = onSubmit((v) => {
    const body: Omit<ManualGlucoseReadingCreate, 'idempotency_key'> = { value_mg_dl: parseNumber(v.value_mg_dl)!, measured_at: instantOf(day, v.measured_at).toISOString() };
    send.mutate(
      { method: 'POST', path: PATHS.prick, body, once: true },
      {
        onSuccess: (reading) => {
          toast(t.saved(reading.value_mg_dl));
          const state = stateOf(reading, limits, Date.now());
          if (isLow(state) || state === 'critical_high') void navigate('/portal/paciente');
          else onClose();
        },
        onError: (error) => showServerErrors(error, t.wrong),
      },
    );
  });

  return (
    <Dialog title={t.title} onClose={onClose}>
      <form ref={ref} className="form" noValidate onSubmit={save}>
        <div className="form__pair">
          <TextField label={t.value} unit="mg/dL" inputMode="numeric" autoComplete="off" {...field('value_mg_dl')} />
          <TextField label={clock.label} type="time" {...field('measured_at')} />
        </div>
        <FormError error={send.error} />
        <Button type="submit" large busy={send.isPending}>
          {t.save}
        </Button>
      </form>
    </Dialog>
  );
}
