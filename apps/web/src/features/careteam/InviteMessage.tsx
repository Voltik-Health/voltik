import type { CareInvite } from '../../api/types';
import { CopyIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { useToast } from '../../components/ui/useToast';
import { whenText } from '../../lib/dates';
import { firstName } from '../../lib/names';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useMe } from '../session/sessionContext';
import { codeText } from './texts';

const pt = {
  code: 'Código do convite',
  until: (when: string) => `Só funciona uma vez, até ${when}.`,
  message: 'Copie esta mensagem e envie-a à pessoa:',
  family: (name: string, code: string, link: string) =>
    `${name} quer partilhar a glicemia consigo na Voltik. Crie conta em ${link} e escreva o código ${code}.`,
  professional: (name: string, code: string, link: string) =>
    `${name} quer partilhar a glicemia consigo na Voltik. Entre em ${link} com a sua conta de profissional, escolha «Juntar doente com código» e escreva o código ${code}.`,
  copy: 'Copiar mensagem',
  copied: 'Mensagem copiada',
  notCopied: 'Não foi possível copiar. Selecione o texto e copie-o.',
};
const en: typeof pt = {
  code: 'Invitation code',
  until: (when) => `Works only once, until ${when}.`,
  message: 'Copy this message and send it to them:',
  family: (name, code, link) => `${name} wants to share their glucose with you on Voltik. Create an account at ${link} and enter the code ${code}.`,
  professional: (name, code, link) =>
    `${name} wants to share their glucose with you on Voltik. Sign in at ${link} with your professional account, choose “Add a patient with a code” and enter the code ${code}.`,
  copy: 'Copy message',
  copied: 'Message copied',
  notCopied: 'It could not be copied. Select the text and copy it.',
};

/** The code of an invitation, and a message ready to send with it. */
export function InviteMessage({ invite }: { invite: CareInvite }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const me = useMe();
  const toast = useToast();
  const code = codeText(invite.code);
  const professional = invite.invite_type === 'health_professional';
  const link = location.origin + (professional ? '/entrar' : '/registar?perfil=cuidador');
  const text = (professional ? t.professional : t.family)(firstName(me.full_name), code, link);

  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      toast(t.copied);
    } catch {
      toast(t.notCopied); // the browser can refuse, for instance outside https
    }
  }

  return (
    <div className="invite">
      <p>
        <span className="muted">{t.code}</span>
        <strong className="invite__code">{code}</strong>
        <span>{t.until(whenText(invite.expires_at, locale))}</span>
      </p>
      <p className="muted">{t.message}</p>
      <blockquote>{text}</blockquote>
      <Button icon={<CopyIcon />} onClick={() => void copy()}>
        {t.copy}
      </Button>
    </div>
  );
}
