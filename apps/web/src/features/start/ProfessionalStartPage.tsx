import { useState } from 'react';
import { Link, Navigate } from 'react-router';

import type { Me } from '../../api/types';
import { api } from '../../api/client';
import { MailIcon, RefreshIcon, ShieldIcon } from '../../components/icons';
import { CONTACT_EMAIL } from '../../components/SiteFooter';
import { Button } from '../../components/ui/Button';
import { PageHead } from '../../components/ui/PageHead';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useErrorText } from '../portal/useErrorText';
import { useMe, useSession } from '../session/sessionContext';

const pt = {
  title: 'Profissional de saúde',
  back: 'Escolher outro perfil',
  strong: 'O perfil de profissional é ativado pela equipa Voltik.',
  about: (email: string) =>
    `Escreva-nos com a sua cédula profissional para ${email}. Depois de a confirmarmos junto da Ordem, ativamos o perfil. Até lá, a conta não vê dados de nenhum doente.`,
  write: 'Escrever à equipa Voltik',
  more: 'Saber mais',
  check: 'Verificar se já está ativo',
  notYet: 'O perfil ainda não está ativo. Se já nos escreveu, tente mais tarde.',
  subject: 'Ativar o perfil de profissional de saúde',
  body: (me: Me) => `Nome: ${me.full_name}\nConta Voltik: ${me.email ?? ''}\nNúmero da cédula profissional: \nEspecialidade: \nLocal de trabalho: \n`,
};
const en: typeof pt = {
  title: 'Health professional',
  back: 'Choose another profile',
  strong: 'The Voltik team activates professional profiles.',
  about: (email) =>
    `Send us your professional licence at ${email}. Once we confirm it with your professional council, we activate the profile. Until then, the account sees no patient data.`,
  write: 'Write to the Voltik team',
  more: 'Learn more',
  check: 'Check if it is active',
  notYet: 'The profile is not active yet. If you already wrote to us, try again later.',
  subject: 'Activate a health professional profile',
  body: (me) => `Name: ${me.full_name}\nVoltik account: ${me.email ?? ''}\nProfessional licence number: \nSpecialty: \nWorkplace: \n`,
};

/** /portal/comecar/profissional: nobody becomes a doctor alone, the Voltik team checks the licence (SRS UC039). */
export function ProfessionalStartPage() {
  const t = useCopy({ pt, en });
  const me = useMe();
  const { request, updateMe } = useSession();
  const toast = useToast();
  const errorText = useErrorText();
  const [busy, setBusy] = useState(false);

  async function check() {
    setBusy(true);
    try {
      const account = await api<Me>(request, '/v1/me');
      if (account.profile_types.includes('health_professional')) updateMe(account);
      else toast(t.notYet);
    } catch (error) {
      toast(errorText(error));
    }
    setBusy(false);
  }

  if (me.profile_types.includes('health_professional')) return <Navigate to="/portal/clinico" replace />;
  const mail = `mailto:${CONTACT_EMAIL}?subject=${encodeURIComponent(t.subject)}&body=${encodeURIComponent(t.body(me))}`;
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/comecar', label: t.back }} />
      <section className="sheet" aria-labelledby="who">
        <span className="badge">
          <ShieldIcon />
        </span>
        <h2 id="who">{t.strong}</h2>
        <p className="lede">
          {t.about(CONTACT_EMAIL)} <Link to="/medicos#verificacao">{t.more}</Link>
        </p>
        <div className="actions">
          <a className="button button--primary" href={mail}>
            <MailIcon />
            {t.write}
          </a>
          <Button look="soft" icon={<RefreshIcon />} busy={busy} onClick={() => void check()}>
            {t.check}
          </Button>
        </div>
      </section>
    </div>
  );
}
