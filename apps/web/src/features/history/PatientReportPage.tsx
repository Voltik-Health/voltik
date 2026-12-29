import { useLocation, useParams } from 'react-router';

import { isMissing, query } from '../../api/client';
import type { ClinicalRecord, PatientDashboard, ReportPage } from '../../api/types';
import { FileIcon } from '../../components/icons';
import { MissingPage } from '../../components/ui/MissingPage';
import { Loaded } from '../../components/ui/states';
import { daysToInstants } from '../../lib/dates';
import { lineOf } from '../glucose/series';
import { useCopy } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { daysOf } from './period';
import { ReportView } from './ReportView';

const pt = { back: 'Voltar à pessoa', missing: 'Este relatório não existe', missingAbout: 'Pode ter sido apagado, ou já não tem acesso a ele.' };
const en: typeof pt = { back: 'Back to the person', missing: 'This report does not exist', missingAbout: 'It may have been deleted, or you no longer have access to it.' };

/** What a caregiver can ask for at a time. A longer report comes without the chart. */
const CAREGIVER_DAYS = 14;

/** A report of someone who is followed: by a clinician, or by a caregiver who sees everything. */
export function PatientReportPage() {
  const t = useCopy({ pt, en });
  const { patientId = '', reportId = '' } = useParams();
  const clinician = useLocation().pathname.startsWith('/portal/clinico');
  const base = `/v1/patients/${patientId}`;

  // The API gives the reports of someone else only as a list.
  const reports = useGet<ReportPage>(`${base}/reports?limit=100`);
  const report = reports.data?.items.find((r) => r.id === reportId);
  const days = report ? daysOf({ from: report.start_date, to: report.end_date }) : 0;
  const range = report && (clinician || days <= CAREGIVER_DAYS) ? query({ ...daysToInstants(report.start_date, report.end_date), resolution: '1h' }) : '';
  const record = useGet<ClinicalRecord>(report && clinician ? `${base}/clinical-record${range}` : null);
  const dashboard = useGet<PatientDashboard>(report && !clinician ? `${base}/dashboard${range}` : null);

  const back = { to: `/portal/${clinician ? 'clinico/pacientes' : 'cuidador/pessoas'}/${patientId}`, label: t.back };
  if (isMissing(reports.error) || (reports.data && !report))
    return (
      <MissingPage title={t.missing} back={back} icon={<FileIcon />}>
        {t.missingAbout}
      </MissingPage>
    );
  return (
    <Loaded query={clinician ? record : dashboard} tall>
      {(person: ClinicalRecord | PatientDashboard) => {
        const profile = 'profile' in person ? person.profile : null;
        const limits = profile ?? ('limits' in person ? person.limits : null);
        if (!report || !limits) return null;
        return (
          <ReportView
            report={report}
            person={{ ...profile, full_name: person.full_name }}
            limits={limits}
            line={range && person.glucose_series ? lineOf(person.glucose_series, days) : undefined}
            back={back}
          />
        );
      }}
    </Loaded>
  );
}
