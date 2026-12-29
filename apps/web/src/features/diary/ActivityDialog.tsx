import type { Activity, ActivityCreate, ActivityIntensity } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { ChoiceField, SelectField, TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { durationText, instantOf } from '../../lib/dates';
import { parseNumber } from '../../lib/numbers';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { CHANGES, PATHS } from './entries';
import { ACTIVITIES, intensityNames } from './texts';
import { useClock } from './useClock';

const pt = {
  title: 'Registar atividade',
  what: 'O que fez?',
  choose: 'Escolha a atividade',
  noName: 'Escolha a atividade.',
  long: 'Quanto tempo?',
  noMinutes: 'Escreva os minutos, de 1 a 1440.',
  effort: 'Como foi o esforço?',
  noEffort: 'Diga como foi o esforço.',
  start: 'A hora é a do início.',
  save: 'Guardar atividade',
  saved: (name: string, time: string) => `Guardado: ${name}, ${time}`,
};
const en: typeof pt = {
  title: 'Log activity',
  what: 'What did you do?',
  choose: 'Choose the activity',
  noName: 'Choose the activity.',
  long: 'For how long?',
  noMinutes: 'Type the minutes, from 1 to 1440.',
  effort: 'How hard was it?',
  noEffort: 'Say how hard it was.',
  start: 'The time is when it started.',
  save: 'Save activity',
  saved: (name, time) => `Saved: ${name}, ${time}`,
};

const INTENSITIES: ActivityIntensity[] = ['light', 'moderate', 'vigorous'];

/** Logs something that was already done: what, when it started, for how long and how hard. */
export function ActivityDialog({ day, onClose }: { day: string; onClose: () => void }) {
  const t = useCopy({ pt, en });
  const names = useCopy(ACTIVITIES);
  const effort = useCopy(intensityNames);
  const toast = useToast();
  const send = useSend<Activity>(CHANGES.activity);
  const clock = useClock(day);

  const { ref, field, onSubmit, showServerErrors } = useForm({ activity_name: '', duration_minutes: '30', started_at: clock.start, intensity: '' }, (v) => {
    const minutes = parseNumber(v.duration_minutes);
    return {
      activity_name: v.activity_name ? undefined : t.noName,
      duration_minutes: minutes !== null && Number.isInteger(minutes) && minutes >= 1 && minutes <= 1440 ? undefined : t.noMinutes,
      started_at: clock.problem(v.started_at),
      intensity: v.intensity ? undefined : t.noEffort,
    };
  });

  const save = onSubmit((v) => {
    const body: Omit<ActivityCreate, 'idempotency_key'> = {
      activity_name: v.activity_name,
      started_at: instantOf(day, v.started_at).toISOString(),
      duration_minutes: parseNumber(v.duration_minutes)!,
      intensity: v.intensity as ActivityIntensity,
    };
    send.mutate(
      { method: 'POST', path: PATHS.activity, body, once: true },
      {
        onSuccess: () => {
          toast(t.saved(body.activity_name, durationText(body.duration_minutes)));
          onClose();
        },
        onError: (error) => showServerErrors(error, t.noMinutes),
      },
    );
  });

  return (
    <Dialog title={t.title} onClose={onClose}>
      <form ref={ref} className="form" noValidate onSubmit={save}>
        <SelectField label={t.what} empty={t.choose} options={names.map((name) => ({ value: name, label: name }))} {...field('activity_name')} />
        <div className="form__pair">
          <TextField label={clock.label} type="time" hint={t.start} {...field('started_at')} />
          <TextField label={t.long} unit="min" inputMode="numeric" autoComplete="off" {...field('duration_minutes')} />
        </div>
        <ChoiceField label={t.effort} inline options={INTENSITIES.map((value) => ({ value, label: effort[value] }))} {...field('intensity')} />
        <FormError error={send.error} />
        <Button type="submit" large busy={send.isPending}>
          {t.save}
        </Button>
      </form>
    </Dialog>
  );
}
