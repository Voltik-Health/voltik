import { useState } from 'react';
import { useNavigate } from 'react-router';

import type { ClinicalReport, ReportPage } from '../../api/types';
import { FileIcon, PlusIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { RowLink } from '../../components/ui/RowLink';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useToast } from '../../components/ui/useToast';
import { dayOf, periodText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { useNow } from '../../lib/useNow';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { DatesForm } from './DatesForm';
import { reportFor, type Period } from './period';

const pt = {
  title: 'Relatórios',
  about: 'Os números destes dias numa folha, para guardar em PDF ou levar à consulta.',
  create: 'Criar relatório',
  which: 'De que dias?',
  whichAbout: 'No máximo 90 dias de cada vez.',
  created: 'Relatório criado',
  row: (percent: string) => `${percent}% do tempo no intervalo`,
  by: { patient: 'pedido por si', professional: 'pedido pelo médico', system_scheduled: 'automático' } satisfies Record<ClinicalReport['generated_by_role'], string>,
  none: 'Ainda não há relatórios',
  noneAbout: 'Todas as segundas-feiras a Voltik faz um da semana anterior. Também pode criar um agora.',
  all: (n: number) => `Ver todos (${n})`,
};
const en: typeof pt = {
  title: 'Reports',
  about: 'The numbers of these days on a page, to save as a PDF or take to an appointment.',
  create: 'Create a report',
  which: 'Which days?',
  whichAbout: 'At most 90 days at a time.',
  created: 'Report created',
  row: (percent) => `${percent}% of the time in range`,
  by: { patient: 'you asked for it', professional: 'your doctor asked for it', system_scheduled: 'automatic' },
  none: 'No reports yet',
  noneAbout: 'Every Monday Voltik makes one for the week before. You can also create one now.',
  all: (n) => `See all (${n})`,
};

const REPORTS = '/v1/me/reports';
const FEW = 4;

export function ReportList({ period }: { period: Period }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const toast = useToast();
  const navigate = useNavigate();
  const reports = useGet<ReportPage>(`${REPORTS}?limit=100`);
  const send = useSend<ClinicalReport>([REPORTS]);
  const [creating, setCreating] = useState(false);
  const [all, setAll] = useState(false);
  const today = dayOf(useNow());

  function create(from: string, to: string) {
    send.mutate(
      { method: 'POST', path: REPORTS, body: reportFor(from, to) },
      {
        onSuccess: (report) => {
          toast(t.created);
          void navigate(report.id);
        },
      },
    );
  }

  const button = (
    <Button look="soft" icon={<PlusIcon width={20} height={20} />} onClick={() => setCreating(true)}>
      {t.create}
    </Button>
  );

  return (
    <section className="block" aria-labelledby="reports">
      <header className="block__head">
        <h2 id="reports">{t.title}</h2>
        {button}
      </header>
      <p className="lede">{t.about}</p>
      <Loaded
        query={reports}
        isEmpty={({ items }) => items.length === 0}
        empty={
          <EmptyState icon={<FileIcon />} title={t.none}>
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ items }) => (
          <>
            <ul className="rows">
              {items.slice(0, all ? undefined : FEW).map((report) => (
                <li key={report.id}>
                  <RowLink
                    to={report.id}
                    start={
                      <span className="badge">
                        <FileIcon />
                      </span>
                    }
                    title={periodText(report.start_date, report.end_date, locale)}
                  >
                    {t.row(num(report.time_in_range_percent, locale, 0))}, {t.by[report.generated_by_role]}
                  </RowLink>
                </li>
              ))}
            </ul>
            {items.length > FEW && !all && (
              <Button look="quiet" onClick={() => setAll(true)}>
                {t.all(items.length)}
              </Button>
            )}
          </>
        )}
      </Loaded>

      {creating && (
        <Dialog title={t.create} onClose={() => setCreating(false)}>
          <p>
            {t.which} <span className="muted">{t.whichAbout}</span>
          </p>
          <DatesForm from={period.from} to={period.to} today={today} action={t.create} busy={send.isPending} onChange={create} />
          <FormError error={send.error} />
        </Dialog>
      )}
    </section>
  );
}
