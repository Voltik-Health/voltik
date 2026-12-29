import type { DiabetesType, Gender, Patient, PatientUpdate, Therapy } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { SelectField, TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { dayOf } from '../../lib/dates';
import { decimalText, FIRST_BIRTH_DATE, parseHeight, parseWeight } from '../../lib/person';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { optionsOf } from './optionsOf';
import { diabetesNames, genderNames, therapyNames } from './texts';

const pt = {
  title: 'Sobre si e a sua diabetes',
  birth: 'Data de nascimento',
  badBirth: 'Escreva a sua data de nascimento, com o ano em quatro números.',
  gender: 'Sexo',
  job: 'Profissão',
  jobHint: 'Ajuda a prever descidas em dias de trabalho físico.',
  type: 'Tipo de diabetes',
  therapy: 'Tratamento',
  weight: 'Peso',
  badWeight: 'Escreva só o número, de 2 a 500. Por exemplo 72,5.',
  height: 'Altura',
  badHeight: 'Escreva só o número, de 30 a 260. Por exemplo 172.',
  empty: 'Por preencher',
  note: 'Mudar o tipo ou o tratamento aqui não altera doses nem limites. Isso combina-se com o seu médico.',
  save: 'Guardar dados',
  saved: 'Dados guardados',
  wrong: 'Este valor não foi aceite.',
};
const en: typeof pt = {
  title: 'About you and your diabetes',
  birth: 'Date of birth',
  badBirth: 'Enter your date of birth, with the year in four digits.',
  gender: 'Sex',
  job: 'Occupation',
  jobHint: 'It helps predict drops on days of physical work.',
  type: 'Type of diabetes',
  therapy: 'Treatment',
  weight: 'Weight',
  badWeight: 'Enter only the number, from 2 to 500. For example 72.5.',
  height: 'Height',
  badHeight: 'Enter only the number, from 30 to 260. For example 172.',
  empty: 'Not filled in',
  note: 'Changing the type or the treatment here does not change doses or limits. Agree those with your doctor.',
  save: 'Save details',
  saved: 'Details saved',
  wrong: 'This value was not accepted.',
};

type Values = { birth_date: string; gender: string; occupation: string; diabetes_type: string; current_therapy: string; weight_kg: string; height_cm: string };

export function PatientForm({ patient }: { patient: Patient }) {
  const t = useCopy({ pt, en });
  const genders = useCopy(genderNames);
  const types = useCopy(diabetesNames);
  const therapies = useCopy(therapyNames);
  const locale = useLocale();
  const toast = useToast();
  const send = useSend<Patient>(['/v1/me/patient']);
  const today = dayOf(new Date());
  const { ref, field, onSubmit, showServerErrors } = useForm<Values>(
    {
      birth_date: patient.birth_date,
      gender: patient.gender ?? '',
      occupation: patient.occupation ?? '',
      diabetes_type: patient.diabetes_type,
      current_therapy: patient.current_therapy ?? '',
      weight_kg: decimalText(patient.weight_kg, locale),
      height_cm: decimalText(patient.height_cm, locale),
    },
    (v) => ({
      birth_date: v.birth_date >= FIRST_BIRTH_DATE && v.birth_date <= today ? undefined : t.badBirth,
      weight_kg: v.weight_kg.trim() && parseWeight(v.weight_kg) === null ? t.badWeight : undefined,
      height_cm: v.height_cm.trim() && parseHeight(v.height_cm) === null ? t.badHeight : undefined,
    }),
  );

  function save(v: Values) {
    // What was left empty goes as `null`, which takes it out of the profile.
    const body: PatientUpdate = {
      birth_date: v.birth_date,
      gender: (v.gender as Gender) || null,
      occupation: v.occupation.trim() || null,
      diabetes_type: v.diabetes_type as DiabetesType,
      current_therapy: (v.current_therapy as Therapy) || null,
      weight_kg: parseWeight(v.weight_kg),
      height_cm: parseHeight(v.height_cm),
    };
    send.mutate(
      { method: 'PATCH', path: '/v1/me/patient', body },
      { onSuccess: () => toast(t.saved), onError: (error) => showServerErrors(error, t.wrong) },
    );
  }

  return (
    <form ref={ref} className="block" noValidate aria-labelledby="patient-form" onSubmit={onSubmit(save)}>
      <h2 id="patient-form">{t.title}</h2>
      <div className="form__pair">
        <TextField label={t.birth} type="date" min={FIRST_BIRTH_DATE} max={today} autoComplete="bday" {...field('birth_date')} />
        <SelectField label={t.gender} empty={t.empty} options={optionsOf(genders)} {...field('gender')} />
        <SelectField label={t.type} options={optionsOf(types)} {...field('diabetes_type')} />
        <SelectField label={t.therapy} empty={t.empty} options={optionsOf(therapies)} {...field('current_therapy')} />
        <TextField label={t.weight} unit="kg" inputMode="decimal" autoComplete="off" {...field('weight_kg')} />
        <TextField label={t.height} unit="cm" inputMode="decimal" autoComplete="off" {...field('height_cm')} />
        <TextField label={t.job} hint={t.jobHint} autoComplete="organization-title" maxLength={100} {...field('occupation')} />
      </div>
      <p className="muted">{t.note}</p>
      <FormError error={send.error} />
      <div className="actions">
        <Button type="submit" busy={send.isPending}>
          {t.save}
        </Button>
      </div>
    </form>
  );
}
