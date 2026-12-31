import { useLocation, useParams, useSearchParams } from 'react-router';

import { isMissing } from '../../api/client';
import type { ClinicalRecord, ClinicianPatient, ClinicianPatientList } from '../../api/types';
import { UsersIcon } from '../../components/icons';
import { MissingPage } from '../../components/ui/MissingPage';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { dayOf } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { ReportList } from '../history/ReportList';
import { useCopy } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';
import { ClinicalNotes } from './ClinicalNotes';
import { EndFollowUp } from './EndFollowUp';
import { HOME, PATIENTS, recordPath } from './paths';
import { PatientAlerts } from './PatientAlerts';
import { PatientDay } from './PatientDay';
import { PatientNow } from './PatientNow';
import { PatientPeriod } from './PatientPeriod';
import { daysFrom } from './period';
import './clinic.css';

const pt = {
  patient: 'Paciente',
  back: 'Pacientes',
  missing: 'Não acompanha este paciente',
  missingAbout: 'O acompanhamento pode ter terminado. Para voltar, o paciente tem de fazer um novo convite.',
};
const en: typeof pt = {
  patient: 'Patient',
  back: 'Patients',
  missing: 'You do not follow this patient',
  missingAbout: 'The follow-up may have ended. To come back, the patient has to make a new invitation.',
};

/** The file of a patient. Another patient is another page: the numbers of one never stay under the name of the other. */
export function PatientPage() {
  const { patientId = '' } = useParams();
  return <PatientFile key={patientId} patientId={patientId} />;
}

/** How they are now, one day at a time, the numbers of a period, the reports and the notes. */
function PatientFile({ patientId }: { patientId: string }) {
  const t = useCopy({ pt, en });
  const now = useNow();
  const { state } = useLocation() as { state: { list?: string } | null };
  const [params, setParams] = useSearchParams();
  const period = daysFrom(params, dayOf(now));
  const base = `/v1/patients/${patientId}`;

  const patients = useGet<ClinicianPatientList>(PATIENTS, { every: LISTS });
  const patient = patients.data?.items.find((p) => p.patient_id === patientId);
  const record = useGet<ClinicalRecord>(recordPath(base, period), { keep: true });
  const back = { to: HOME + (state?.list ?? ''), label: t.back };

  if (isMissing(record.error) || (patients.data && !patient))
    return (
      <MissingPage title={t.missing} back={back} icon={<UsersIcon />}>
        {t.missingAbout}
      </MissingPage>
    );

  const file = (known: ClinicianPatient) => (
    <>
      <PatientNow patient={known} profile={record.data?.profile} now={now} />
      <PatientDay base={base} />
      <div className="cols">
        <PatientAlerts base={base} />
        {record.data && <ClinicalNotes base={base} saved={record.data.profile.clinical_notes} />}
      </div>
      <PatientPeriod record={record} period={period} onChange={(next) => setParams(next, { replace: true, state })} />
      <ReportList path={`${base}/reports`} pages="relatorios/" period={period} />
      <EndFollowUp patient={known} />
    </>
  );
  return (
    <div className="page">
      <PageHead title={patient?.full_name ?? t.patient} back={back} />
      <Loaded query={patients} tall>
        {() => patient && file(patient)}
      </Loaded>
    </div>
  );
}
