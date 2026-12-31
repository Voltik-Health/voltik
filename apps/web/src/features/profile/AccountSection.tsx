import { useState, useSyncExternalStore } from 'react';

import { LogoutIcon, PlusIcon, TrashIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { RowLink } from '../../components/ui/RowLink';
import { Segmented } from '../../components/ui/Segmented';
import { applyLocale, LOCALES } from '../i18n/locale';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { useSignOut } from '../portal/useSignOut';
import { applyTheme, currentTheme, subscribeTheme, type Theme } from '../theme/theme';

const pt = {
  title: 'Conta',
  theme: 'Aspeto',
  themes: { light: 'Claro', dark: 'Escuro' } satisfies Record<Theme, string>,
  language: 'Língua',
  other: 'Usar a Voltik de outra forma',
  otherAbout: 'Pode ter diabetes, cuidar de alguém ou ser profissional de saúde, com a mesma conta.',
  out: 'Sair',
  remove: 'Apagar conta',
  ask: 'Apagar a conta?',
  about: 'A conta fica desativada já e todos os dados são apagados ao fim de 30 dias. Durante esse tempo pode pedir para a recuperar.',
  yes: 'Sim, apagar a conta',
};
const en: typeof pt = {
  title: 'Account',
  theme: 'Appearance',
  themes: { light: 'Light', dark: 'Dark' },
  language: 'Language',
  other: 'Use Voltik in another way',
  otherAbout: 'You can have diabetes, care for someone or be a health professional, with the same account.',
  out: 'Sign out',
  remove: 'Delete account',
  ask: 'Delete the account?',
  about: 'The account is deactivated now and all data is erased after 30 days. During that time you can ask to recover it.',
  yes: 'Yes, delete the account',
};

/** The end of the three profiles: how the portal looks, another profile, and the way out. */
export function AccountSection() {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const theme = useSyncExternalStore(subscribeTheme, currentTheme);
  const signOut = useSignOut();
  const send = useSend([]);
  const [asking, setAsking] = useState(false);

  return (
    <section className="block" aria-labelledby="account">
      <h2 id="account">{t.title}</h2>
      <ul className="rows">
        <li className="row">
          <strong className="row__text">{t.theme}</strong>
          <Segmented label={t.theme} options={(['light', 'dark'] as const).map((id) => ({ id, label: t.themes[id] }))} value={theme} onChange={applyTheme} />
        </li>
        <li className="row">
          <strong className="row__text">{t.language}</strong>
          <Segmented label={t.language} options={LOCALES.map(({ id, name, htmlLang }) => ({ id, label: name, lang: htmlLang }))} value={locale} onChange={applyLocale} />
        </li>
        <li>
          <RowLink
            to="/portal/comecar"
            start={
              <span className="badge">
                <PlusIcon />
              </span>
            }
            title={t.other}
          >
            {t.otherAbout}
          </RowLink>
        </li>
      </ul>
      <div className="actions">
        <Button look="soft" icon={<LogoutIcon />} onClick={signOut}>
          {t.out}
        </Button>
        <Button look="quiet" icon={<TrashIcon />} onClick={() => setAsking(true)}>
          {t.remove}
        </Button>
      </div>
      {asking && (
        <ConfirmDialog title={t.ask} yes={t.yes} busy={send.isPending} onYes={() => send.mutate({ method: 'DELETE', path: '/v1/me' }, { onSuccess: signOut })} onClose={() => setAsking(false)}>
          <p>{t.about}</p>
          <FormError error={send.error} />
        </ConfirmDialog>
      )}
    </section>
  );
}
