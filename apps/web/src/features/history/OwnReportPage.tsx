import { useCallback, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';

import type { ClinicalReport, GlucoseSeries, Patient } from '../../api/types';
import { ApiError, query, type Request } from '../../api/client';
import { FileIcon, TrashIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useToast } from '../../components/ui/useToast';
import { daysToInstants } from '../../lib/dates';
import { lineOf } from '../glucose/series';
import { useCopy } from '../i18n/useLocale';
import { ReportSummary } from '../iris/ReportSummary';
import { together, useGet, useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';
import { useMe, useSession } from '../session/sessionContext';
import { daysOf } from './period';
import { ReportTable } from './ReportTable';
import { ReportView } from './ReportView';

const pt = {
  back: 'Histórico',
  remove: 'Apagar',
  ask: 'Apagar este relatório?',
  askAbout: 'As leituras ficam guardadas. Pode criar outro igual quando quiser.',
  yes: 'Sim, apagar',
  removed: 'Relatório apagado',
  missing: 'Este relatório não existe',
  missingAbout: 'Pode ter sido apagado. Veja os outros no Histórico.',
};
const en: typeof pt = {
  back: 'History',
  remove: 'Delete',
  ask: 'Delete this report?',
  askAbout: 'Your readings are kept. You can create the same report again any time.',
  yes: 'Yes, delete',
  removed: 'Report deleted',
  missing: 'This report does not exist',
  missingAbout: 'It may have been deleted. See the others in the History.',
};

const HISTORY = '/portal/paciente/historico';
const REPORTS = '/v1/me/reports';

/** One report of whoever is signed in, with the summary by Iris. */
export function OwnReportPage() {
  const t = useCopy({ pt, en });
  const me = useMe();
  const { reportId = '' } = useParams();
  const { request } = useSession();
  const client = useQueryClient();
  const report = useGet<ClinicalReport>(`${REPORTS}/${reportId}`);
  const patient = useGet<Patient>('/v1/me/patient');
  const range = report.data && daysToInstants(report.data.start_date, report.data.end_date);
  const series = useGet<GlucoseSeries>(range ? `/v1/me/glucose-readings/series${query({ ...range, resolution: '1h' })}` : null);

  // Iris writes the summary into the report, so the copy we have is old after asking for it.
  const askIris = useCallback<Request>(
    async (path, init) => {
      const response = await request(path, init);
      if (response.ok) void client.invalidateQueries({ queryKey: [me.id, `${REPORTS}/${reportId}`] });
      return response;
    },
    [request, client, me.id, reportId],
  );

  const back = { to: HISTORY, label: t.back };
  if (report.error instanceof ApiError && report.error.status === 404)
    return (
      <div className="page">
        <PageHead title={t.missing} back={back} />
        <EmptyState icon={<FileIcon />} title={t.missing}>
          {t.missingAbout}
        </EmptyState>
      </div>
    );

  return (
    <Loaded query={together<[ClinicalReport, Patient]>(report, patient)} tall>
      {([r, limits]) => (
        <ReportView
          report={r}
          person={{ ...limits, full_name: me.full_name }}
          limits={limits}
          line={series.data && lineOf(series.data, daysOf({ from: r.start_date, to: r.end_date }))}
          back={back}
          actions={r.generated_by_role !== 'professional' && <DeleteReport id={r.id} />}
        >
          <ReportSummary request={askIris} reportId={r.id} irisSummary={r.iris_summary}>
            <ReportTable report={r} />
          </ReportSummary>
        </ReportView>
      )}
    </Loaded>
  );
}

/** Only for the person's own: a report made by a doctor is part of the doctor's records. */
function DeleteReport({ id }: { id: string }) {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const errorText = useErrorText();
  const navigate = useNavigate();
  const [asking, setAsking] = useState(false);
  const send = useSend([`${REPORTS}?`]);

  function remove() {
    send.mutate(
      { method: 'DELETE', path: `${REPORTS}/${id}` },
      {
        onSuccess: () => {
          toast(t.removed);
          void navigate(HISTORY);
        },
        onError: (error) => toast(errorText(error)),
        onSettled: () => setAsking(false),
      },
    );
  }

  return (
    <>
      <Button look="soft" icon={<TrashIcon />} onClick={() => setAsking(true)}>
        {t.remove}
      </Button>
      {asking && (
        <ConfirmDialog title={t.ask} yes={t.yes} onYes={remove} busy={send.isPending} onClose={() => setAsking(false)}>
          <p>{t.askAbout}</p>
        </ConfirmDialog>
      )}
    </>
  );
}
