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
  about: 'Os números destes dias numa folha, para guardar em PDF ou imprimir.',
  create: 'Criar relatório',
  which: 'De que dias?',
  whichAbout: 'No máximo 90 dias de cada vez.',
  created: 'Relatório criado',
  row: (percent: string) => `${percent}% do tempo no intervalo`,
  by: { patient: 'pedido por si', professional: 'pedido por um médico', system_scheduled: 'automático' } satisfies Record<ClinicalReport['generated_by_role'], string>,
  byPatient: 'pedido pelo paciente',
  none: 'Ainda não há relatórios',
  noneAbout: 'Todas as segundas-feiras a Voltik faz um da semana anterior. Também pode criar um agora.',
  all: (n: number) => `Ver todos (${n})`,
  quota: 'Já se criaram 20 relatórios nas últimas 24 horas, que é o máximo. Tente amanhã.',
};
const en: typeof pt = {
  title: 'Reports',
  about: 'The numbers of these days on a page, to save as a PDF or print.',
  create: 'Create a report',
  which: 'Which days?',
  whichAbout: 'At most 90 days at a time.',
  created: 'Report created',
  row: (percent) => `${percent}% of the time in range`,
  by: { patient: 'you asked for it', professional: 'a doctor asked for it', system_scheduled: 'automatic' },
  byPatient: 'the patient asked for it',
  none: 'No reports yet',
  noneAbout: 'Every Monday Voltik makes one for the week before. You can also create one now.',
  all: (n) => `See all (${n})`,
  quota: '20 reports were created in the last 24 hours, which is the maximum. Try again tomorrow.',
};

const FEW = 4;

type Props = {
  /** Where the API keeps them: '/v1/me/reports', or the reports of someone who is followed. */
  path: string;
  /** Where the page of each one is, from this page: '' or 'relatorios/'. */
  pages?: string;
  /** With it new reports can be made, and these days come already chosen. */
  period?: Pick<Period, 'from' | 'to'>;
};

/** The reports of whoever is signed in, or of someone they follow, the newest first. */
export function ReportList({ path, pages = '', period }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const toast = useToast();
  const navigate = useNavigate();
  const reports = useGet<ReportPage>(`${path}?limit=100`);
  const send = useSend<ClinicalReport>([path]);
  const [creating, setCreating] = useState(false);
  const [all, setAll] = useState(false);
  const today = dayOf(useNow());

  function create(from: string, to: string) {
    send.mutate(
      { method: 'POST', path, body: reportFor(from, to) },
      {
        onSuccess: (report) => {
          toast(t.created);
          void navigate(pages + report.id);
        },
      },
    );
  }

  const byWhom = ({ generated_by_role: role }: ClinicalReport) => (role === 'patient' && !path.startsWith('/v1/me/') ? t.byPatient : t.by[role]);

  return (
    <section className="block" aria-labelledby="reports">
      <header className="block__head">
        <h2 id="reports">{t.title}</h2>
        {period && (
          <Button look="soft" icon={<PlusIcon width={20} height={20} />} onClick={() => setCreating(true)}>
            {t.create}
          </Button>
        )}
      </header>
      {period && <p className="lede">{t.about}</p>}
      <Loaded
        query={reports}
        isEmpty={({ items }) => items.length === 0}
        empty={
          <EmptyState icon={<FileIcon />} title={t.none}>
            {period && t.noneAbout}
          </EmptyState>
        }
      >
        {({ items }) => (
          <>
            <ul className="rows">
              {items.slice(0, all ? undefined : FEW).map((report) => (
                <li key={report.id}>
                  <RowLink
                    to={pages + report.id}
                    start={
                      <span className="badge">
                        <FileIcon />
                      </span>
                    }
                    title={periodText(report.start_date, report.end_date, locale)}
                  >
                    {t.row(num(report.time_in_range_percent, locale, 0))}, {byWhom(report)}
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

      {creating && period && (
        <Dialog title={t.create} onClose={() => setCreating(false)}>
          <p>
            {t.which} <span className="muted">{t.whichAbout}</span>
          </p>
          <DatesForm from={period.from} to={period.to} today={today} action={t.create} busy={send.isPending} onChange={create} />
          <FormError error={send.error} texts={{ rate_limited: t.quota }} />
        </Dialog>
      )}
    </section>
  );
}
