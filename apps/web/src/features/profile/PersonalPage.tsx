import type { Patient } from '../../api/types';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { useCopy } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { AccountForm } from './AccountForm';
import { PatientForm } from './PatientForm';

const copy = { pt: { title: 'Dados pessoais', back: 'Perfil' }, en: { title: 'Personal details', back: 'Profile' } };

/** /portal/paciente/perfil/dados. Two forms, because the API keeps the account and the patient apart. */
export function PersonalPage() {
  const t = useCopy(copy);
  const patient = useGet<Patient>('/v1/me/patient');
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente/perfil', label: t.back }} />
      <AccountForm />
      <Loaded query={patient} tall>
        {(data) => <PatientForm patient={data} />}
      </Loaded>
    </div>
  );
}
