import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';

import type { ClinicianPatientList } from '../../api/types';
import { PlusIcon, SearchIcon, UsersIcon } from '../../components/icons';
import { TextField } from '../../components/ui/Field';
import { PageHead } from '../../components/ui/PageHead';
import { Segmented } from '../../components/ui/Segmented';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useNow } from '../../lib/useNow';
import { useCopy } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';
import { FILTERS, matching, type Filter } from './patients';
import { HOME, PATIENTS } from './paths';
import { PatientTable } from './PatientTable';
import './clinic.css';

const pt = {
  title: 'Pacientes',
  join: 'Juntar paciente com código',
  search: 'Procurar paciente',
  which: 'Que pacientes mostrar',
  filters: { todos: 'Todos', alertas: 'Com alertas', fora: 'Fora do intervalo' } satisfies Record<Filter, string>,
  all: (n: number) => `${n} com acesso autorizado`,
  some: (n: number, all: number) => `${n} de ${all} pacientes`,
  none: 'Ainda não segue nenhum paciente',
  noneAbout: 'É o paciente que faz o convite, na app dele. Escreva aqui o código que recebeu.',
  nobody: 'Nenhum paciente nesta lista',
  nobodyAbout: 'Mude o filtro ou confirme o nome.',
};
const en: typeof pt = {
  title: 'Patients',
  join: 'Add a patient with a code',
  search: 'Search patient',
  which: 'Which patients to show',
  filters: { todos: 'All', alertas: 'With alerts', fora: 'Out of range' },
  all: (n) => `${n} with authorised access`,
  some: (n, all) => `${n} of ${all} patients`,
  none: 'You have no patients yet',
  noneAbout: 'The patient makes the invitation, in their app. Enter the code you received here.',
  nobody: 'No patients in this list',
  nobodyAbout: 'Change the filter or check the name.',
};

/** "Pacientes": everyone who gave access, whoever needs a look first, with a search and a filter. */
export function PatientsPage() {
  const t = useCopy({ pt, en });
  const now = useNow();
  const patients = useGet<ClinicianPatientList>(PATIENTS, { every: LISTS });
  // What was chosen is also in the address, so that coming back to the page finds the same list.
  const [params, setParams] = useSearchParams();
  const [name, setName] = useState(params.get('nome') ?? '');
  const filter = FILTERS.find((f) => f === params.get('ver')) ?? 'todos';

  function choose(ver: Filter, nome: string) {
    setName(nome);
    setParams({ ...(ver !== 'todos' && { ver }), ...(nome && { nome }) }, { replace: true });
  }

  const join = (
    <Link className="button button--soft" to={`${HOME}/convite`}>
      <PlusIcon />
      {t.join}
    </Link>
  );
  return (
    <div className="page">
      <PageHead title={t.title}>{!!patients.data?.items.length && join}</PageHead>
      <Loaded
        query={patients}
        tall
        isEmpty={({ items }) => items.length === 0}
        empty={
          <EmptyState icon={<UsersIcon />} title={t.none} action={join}>
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ items }) => {
          const shown = matching(items, filter, name, now);
          return (
            <>
              <div className="find" role="search">
                <TextField label={t.search} type="search" autoComplete="off" value={name} onChange={(nome) => choose(filter, nome)} />
                <Segmented
                  label={t.which}
                  options={FILTERS.map((id) => ({ id, label: `${t.filters[id]} (${matching(items, id, name, now).length})` }))}
                  value={filter}
                  onChange={(ver) => choose(ver, name)}
                />
              </div>
              <section className="block" aria-label={t.title}>
                <p className="muted" role="status">
                  {shown.length === items.length ? t.all(items.length) : t.some(shown.length, items.length)}
                </p>
                {shown.length ? (
                  <PatientTable patients={shown} now={now} />
                ) : (
                  <EmptyState icon={<SearchIcon />} title={t.nobody}>
                    {t.nobodyAbout}
                  </EmptyState>
                )}
              </section>
            </>
          );
        }}
      </Loaded>
    </div>
  );
}
