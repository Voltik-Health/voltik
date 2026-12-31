import { useCopy } from '../i18n/useLocale';
import { FollowerProfile } from '../profile/FollowerProfile';
import { HOME } from './paths';

const copy = {
  pt: { join: 'Juntar paciente com código', about: 'Com o código que o paciente lhe enviou' },
  en: { join: 'Add a patient with a code', about: 'With the code the patient sent you' },
};

/** "Perfil" of a health professional. */
export function ClinicianProfilePage() {
  const t = useCopy(copy);
  return <FollowerProfile join={{ to: `${HOME}/convite`, title: t.join, about: t.about }} />;
}
