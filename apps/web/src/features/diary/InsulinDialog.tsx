import { useState } from 'react';

import type { GlucoseReading, InsulinLog, InsulinLogCreate, InsulinLogList, InsulinType, Patient } from '../../api/types';
import { query } from '../../api/client';
import { WarningIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { ChoiceField, TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { addDays, dayOf, daysToInstants, instantOf, timeText } from '../../lib/dates';
import { heldPrick, isLow, stateOf } from '../../lib/glucose';
import { num, parseNumber } from '../../lib/numbers';
import { useNow } from '../../lib/useNow';
import { useRecentReadings } from '../home/useNowData';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { closeDose, isDose, isUnusual, largestDose } from './doses';
import { CHANGES, PATHS } from './entries';
import { useClock } from './useClock';

const pt = {
  title: 'Registar insulina',
  type: 'Que insulina tomou?',
  rapid: 'Rápida',
  rapidAbout: 'Às refeições',
  long: 'Lenta',
  longAbout: 'Uma vez por dia',
  units: 'Quantas unidades?',
  note: 'Registe a dose que tomou. A Voltik não calcula doses.',
  noType: 'Escolha a insulina.',
  noDose: 'Escreva de 0,5 a 100, de meia em meia unidade.',
  names: { rapid_bolus: 'insulina rápida', basal: 'insulina lenta' } as Record<InsulinType, string>,
  before: (units: string, name: string, time: string) => `Já registou ${units} U de ${name} às ${time}.`,
  save: 'Guardar',
  saved: (units: string, name: string) => `Guardado: ${units} U de ${name}`,
  sure: (units: string) => `São mesmo ${units} unidades?`,
  most: (units: string) => `Nos registos destes dois dias, o máximo foi ${units} unidades.`,
  large: 'É uma dose muito alta.',
  lowTitle: 'O último valor está baixo',
  low: (value: number, time: string) => `${value} mg/dL às ${time}. A insulina rápida baixa ainda mais a glicemia. Se já a tomou, trate agora do valor baixo, não fique só e ligue para o 112.`,
  taken: (units: string) => `Já tomei, guardar ${units} U`,
  yes: (units: string) => `Sim, guardar ${units} U`,
  fix: 'Voltar e corrigir',
  call: 'Ligar 112',
};
const en: typeof pt = {
  title: 'Log insulin',
  type: 'Which insulin did you take?',
  rapid: 'Rapid',
  rapidAbout: 'With meals',
  long: 'Long-acting',
  longAbout: 'Once a day',
  units: 'How many units?',
  note: 'Log the dose you took. Voltik does not calculate doses.',
  noType: 'Choose the insulin.',
  noDose: 'Type 0.5 to 100, in half units.',
  names: { rapid_bolus: 'rapid insulin', basal: 'long-acting insulin' } as Record<InsulinType, string>,
  before: (units, name, time) => `You already logged ${units} U of ${name} at ${time}.`,
  save: 'Save',
  saved: (units, name) => `Saved: ${units} U of ${name}`,
  sure: (units) => `Is it really ${units} units?`,
  most: (units) => `In your records for these two days, the most was ${units} units.`,
  large: 'This is a very large dose.',
  lowTitle: 'Your last reading is low',
  low: (value, time) => `${value} mg/dL at ${time}. Rapid insulin lowers your glucose further. If you have already taken it, treat the low now, do not stay alone and call 112.`,
  taken: (units) => `Already taken, save ${units} U`,
  yes: (units) => `Yes, save ${units} U`,
  fix: 'Go back and correct',
  call: 'Call 112',
};

/** The value of now, when it is low: the last one, or a finger-prick that no other has replaced yet. */
function useLowNow(): GlucoseReading | null {
  const now = useNow();
  const limits = useGet<Patient>('/v1/me/patient').data;
  const last = useGet<GlucoseReading | null>('/v1/me/glucose-readings/latest').data;
  const recent = useRecentReadings(3, now).data?.items ?? [];
  if (!limits) return null;
  const held = heldPrick(recent, limits, now);
  if (held && held.value_mg_dl < limits.target_min_mg_dl) return held;
  return last && isLow(stateOf(last, limits, now)) ? last : null;
}

type Values = { insulin_type: string; dose_units: string; administered_at: string };

/**
 * Logs a dose that was already taken. It never suggests one. It asks again when
 * something looks like a mistake: a very large dose, or rapid insulin with a low value.
 */
export function InsulinDialog({ day, onClose }: { day: string; onClose: () => void }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const toast = useToast();
  const send = useSend<InsulinLog>(CHANGES.insulin);
  const logs = useGet<InsulinLogList>(PATHS.insulin + query(daysToInstants(addDays(day, -1), day))).data?.items ?? [];
  const lowNow = useLowNow();
  const clock = useClock(day);
  const [asking, setAsking] = useState(false);

  const { ref, values, field, onSubmit, showServerErrors } = useForm<Values>(
    { insulin_type: '', dose_units: '', administered_at: clock.start },
    (v) => ({
      insulin_type: v.insulin_type ? undefined : t.noType,
      dose_units: isDose(parseNumber(v.dose_units)) ? undefined : t.noDose,
      administered_at: clock.problem(v.administered_at),
    }),
  );

  const type = values.insulin_type as InsulinType;
  const units = parseNumber(values.dose_units) ?? 0;
  const shown = num(units, locale);
  const before = values.insulin_type && values.administered_at && closeDose(logs, type, instantOf(day, values.administered_at).getTime());
  const most = largestDose(logs, type);
  const unusual = isUnusual(units, most);
  const low = type === 'rapid_bolus' && day === dayOf(new Date()) ? lowNow : null;

  function save() {
    setAsking(false);
    const body: Omit<InsulinLogCreate, 'idempotency_key'> = {
      insulin_type: type,
      dose_units: units,
      administered_at: instantOf(day, values.administered_at).toISOString(),
      reason: type === 'basal' ? 'scheduled_basal' : 'meal',
    };
    send.mutate(
      { method: 'POST', path: PATHS.insulin, body, once: true },
      {
        onSuccess: () => {
          toast(t.saved(shown, t.names[type]));
          onClose();
        },
        onError: (error) => showServerErrors(error, t.noDose),
      },
    );
  }

  return (
    <Dialog title={t.title} onClose={onClose}>
      <form ref={ref} className="form" noValidate onSubmit={onSubmit(() => (unusual || low ? setAsking(true) : save()))}>
        <ChoiceField
          label={t.type}
          inline
          options={[
            { value: 'rapid_bolus', label: t.rapid, detail: t.rapidAbout },
            { value: 'basal', label: t.long, detail: t.longAbout },
          ]}
          {...field('insulin_type')}
        />
        <div className="form__pair">
          <TextField label={t.units} unit="U" inputMode="decimal" autoComplete="off" {...field('dose_units')} />
          <TextField label={clock.label} type="time" {...field('administered_at')} />
        </div>
        {before && (
          <p className="chip chip--high" role="status">
            <WarningIcon />
            {t.before(num(before.dose_units, locale), t.names[type], timeText(before.administered_at))}
          </p>
        )}
        <p className="muted">{t.note}</p>
        <FormError error={send.error} />
        <Button type="submit" large busy={send.isPending}>
          {t.save}
        </Button>
      </form>

      {asking && (
        <Dialog title={low ? t.lowTitle : t.sure(shown)} onClose={() => setAsking(false)}>
          {low && <p>{t.low(low.value_mg_dl, timeText(low.measured_at))}</p>}
          {unusual && <p>{most > 0 ? t.most(num(most, locale)) : t.large}</p>}
          <footer className="actions">
            <Button onClick={save}>{low ? t.taken(shown) : t.yes(shown)}</Button>
            {low && (
              <a className="button button--danger" href="tel:112">
                {t.call}
              </a>
            )}
            <Button look="quiet" onClick={() => setAsking(false)}>
              {t.fix}
            </Button>
          </footer>
        </Dialog>
      )}
    </Dialog>
  );
}
