import { LogoutIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { useCopy } from '../i18n/useLocale';
import { Frame } from '../portal/AreaLayout';
import { useSignOut } from '../portal/useSignOut';

const copy = { pt: { out: 'Sair' }, en: { out: 'Sign out' } };

/** The frame of the first steps: there is no menu yet, only the way out. */
export function StartFrame() {
  const t = useCopy(copy);
  const signOut = useSignOut();
  return (
    <Frame home="/portal">
      <Button look="soft" icon={<LogoutIcon />} onClick={signOut}>
        {t.out}
      </Button>
    </Frame>
  );
}
