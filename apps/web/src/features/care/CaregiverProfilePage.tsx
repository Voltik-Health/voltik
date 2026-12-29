import { PlusIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { RowLink } from '../../components/ui/RowLink';
import { useCopy } from '../i18n/useLocale';
import { AccountForm } from '../profile/AccountForm';
import { AccountSection } from '../profile/AccountSection';
import { HOME } from './paths';

const pt = { title: 'Perfil', follow: 'Acompanhar alguém', followAbout: 'Com o código que a pessoa lhe enviou' };
const en: typeof pt = { title: 'Profile', follow: 'Follow someone', followAbout: 'With the code the person sent you' };

/** "Perfil" of a caregiver: the account, and a new person to follow. */
export function CaregiverProfilePage() {
  const t = useCopy({ pt, en });
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} />
      <AccountForm />
      <ul className="rows">
        <li>
          <RowLink
            to={`${HOME}/convite`}
            start={
              <span className="badge">
                <PlusIcon />
              </span>
            }
            title={t.follow}
          >
            {t.followAbout}
          </RowLink>
        </li>
      </ul>
      <AccountSection />
    </div>
  );
}
