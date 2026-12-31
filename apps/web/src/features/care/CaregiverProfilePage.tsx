import { useCopy } from '../i18n/useLocale';
import { FollowerProfile } from '../profile/FollowerProfile';
import { HOME } from './paths';

const copy = {
  pt: { follow: 'Acompanhar alguém', about: 'Com o código que a pessoa lhe enviou' },
  en: { follow: 'Follow someone', about: 'With the code the person sent you' },
};

/** "Perfil" of a caregiver. */
export function CaregiverProfilePage() {
  const t = useCopy(copy);
  return <FollowerProfile join={{ to: `${HOME}/convite`, title: t.follow, about: t.about }} />;
}
