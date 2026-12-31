import type { ClinicianPatient, Patient } from '../../api/types';
import { CalendarIcon, ClockIcon, StethoscopeIcon, SyringeIcon, TargetIcon, UserIcon } from '../../components/icons';
import { agoText, dateText, whenText } from '../../lib/dates';
import { snapshotState } from '../../lib/glucose';
import { NowView } from '../glucose/NowView';
import { glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { diabetesNames, inSentence, therapyNames } from '../profile/texts';

const pt = {
  about: (years: number, type: string) => `${years} anos, ${type}`,
  measured: (when: string) => `Última leitura ${when}`,
  range: (min: number, max: number) => `Intervalo desta pessoa: ${min} a ${max} mg/dL`,
  since: (day: string) => `Acompanha desde ${day}`,
  next: (when: string) => `Próxima consulta: ${when}`,
};
const en: typeof pt = {
  about: (years, type) => `${years} years old, ${type}`,
  measured: (when) => `Last reading ${when}`,
  range: (min, max) => `This person’s range: ${min} to ${max} mg/dL`,
  since: (day) => `Followed since ${day}`,
  next: (when) => `Next consultation: ${when}`,
};

/** How the patient is now, and what a clinician has to know to read the numbers below. */
export function PatientNow({ patient, profile, now }: { patient: ClinicianPatient; profile: Patient | undefined; now: number }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts);
  const diabetes = useCopy(diabetesNames);
  const therapies = useCopy(therapyNames);
  const locale = useLocale();
  const { latest_glucose: latest, next_consultation_at: next } = patient;
  const state = snapshotState(latest, now);
  return (
    <NowView sentence={latest ? names.sentences[state] : names.noReadings} value={latest?.value_mg_dl ?? null} state={state} trend={latest?.trend}>
      <ul className="facts">
        {latest && (
          <li>
            <ClockIcon />
            {t.measured(agoText(latest.measured_at, now, locale))}
          </li>
        )}
        {profile && (
          <li>
            <TargetIcon />
            {t.range(profile.target_min_mg_dl, profile.target_max_mg_dl)}
          </li>
        )}
        <li>
          <UserIcon />
          {t.about(patient.age, inSentence(diabetes[patient.diabetes_type]))}
        </li>
        {profile?.current_therapy && (
          <li>
            <SyringeIcon />
            {therapies[profile.current_therapy]}
          </li>
        )}
        <li>
          <StethoscopeIcon />
          {t.since(dateText(patient.start_date, locale))}
        </li>
        {next && (
          <li>
            <CalendarIcon />
            {t.next(whenText(next, locale))}
          </li>
        )}
      </ul>
    </NowView>
  );
}
