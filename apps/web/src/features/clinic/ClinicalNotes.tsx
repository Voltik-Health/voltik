import type { ClinicalNotes as Saved } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { LongTextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';

const pt = {
  title: 'Notas clínicas',
  label: 'O que quer guardar sobre este paciente',
  hint: 'O paciente também pode ler estas notas.',
  save: 'Guardar notas',
  done: 'Notas guardadas',
};
const en: typeof pt = {
  title: 'Clinical notes',
  label: 'What you want to keep about this patient',
  hint: 'The patient can read these notes too.',
  save: 'Save notes',
  done: 'Notes saved',
};

/** The most that the API keeps. */
const LONGEST = 5000;

/** The notes about a patient. There is one text: saving replaces the one before. */
export function ClinicalNotes({ base, saved }: { base: string; saved: string | null }) {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const send = useSend<Saved>([base]);
  const { ref, field, onSubmit } = useForm({ clinical_notes: saved ?? '' }, () => ({}));
  const save = ({ clinical_notes: text }: { clinical_notes: string }) =>
    send.mutate({ method: 'PATCH', path: `${base}/clinical-notes`, body: { clinical_notes: text.trim() || null } }, { onSuccess: () => toast(t.done) });
  return (
    <section className="block" aria-labelledby="notes">
      <h2 id="notes">{t.title}</h2>
      <form ref={ref} className="form" noValidate onSubmit={onSubmit(save)}>
        <LongTextField label={t.label} hint={t.hint} rows={5} maxLength={LONGEST} {...field('clinical_notes')} />
        <FormError error={send.error} />
        <div className="actions">
          <Button type="submit" busy={send.isPending}>
            {t.save}
          </Button>
        </div>
      </form>
    </section>
  );
}
