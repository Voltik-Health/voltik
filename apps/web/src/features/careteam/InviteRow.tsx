import { useState } from 'react';

import type { CareInvite } from '../../api/types';
import { ApiError } from '../../api/client';
import { KeyIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog, Dialog } from '../../components/ui/Dialog';
import { useToast } from '../../components/ui/useToast';
import { whenText } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';
import { InviteMessage } from './InviteMessage';
import { INVITES, TEAM } from './paths';
import { codeText, permissionTexts, relationText } from './texts';

const pt = {
  professional: 'Profissional de saúde',
  until: (when: string) => `Válido até ${when}`,
  send: 'Enviar convite',
  cancel: 'Cancelar',
  ask: 'Cancelar este convite?',
  about: (code: string) => `O código ${code} deixa de funcionar. Para convidar outra vez, precisa de um novo.`,
  yes: 'Sim, cancelar o convite',
  cancelled: 'Convite cancelado. O código já não funciona.',
  used: 'Este código já foi usado.',
};
const en: typeof pt = {
  professional: 'Health professional',
  until: (when) => `Valid until ${when}`,
  send: 'Send invitation',
  cancel: 'Cancel',
  ask: 'Cancel this invitation?',
  about: (code) => `The code ${code} will stop working. To invite again, you need a new one.`,
  yes: 'Yes, cancel the invitation',
  cancelled: 'Invitation cancelled. The code no longer works.',
  used: 'This code has already been used.',
};

/** A code that nobody used yet. Whoever has it could see the data, so it can be cancelled. */
export function InviteRow({ invite }: { invite: CareInvite }) {
  const t = useCopy({ pt, en });
  const permissions = useCopy(permissionTexts);
  const locale = useLocale();
  const toast = useToast();
  const errorText = useErrorText();
  const send = useSend([INVITES, TEAM]);
  const [open, setOpen] = useState<'message' | 'cancel' | null>(null);
  const code = codeText(invite.code);
  const what = invite.permission_level
    ? [invite.relationship && relationText(invite.relationship, locale), permissions[invite.permission_level].name].filter(Boolean).join(', ')
    : t.professional;

  function cancel() {
    send.mutate(
      { method: 'DELETE', path: `${INVITES}/${invite.id}` },
      {
        onSuccess: () => toast(t.cancelled),
        onError: (error) => toast(error instanceof ApiError && error.status === 409 ? t.used : errorText(error)),
        onSettled: () => setOpen(null),
      },
    );
  }

  return (
    <li className="row">
      <span className="badge">
        <KeyIcon />
      </span>
      <span className="row__text">
        <strong>{code}</strong>
        <span>{what}</span>
        <span>{t.until(whenText(invite.expires_at, locale))}</span>
      </span>
      <Button look="soft" onClick={() => setOpen('message')}>
        {t.send} <span className="sr-only">{code}</span>
      </Button>
      <Button look="quiet" onClick={() => setOpen('cancel')}>
        {t.cancel} <span className="sr-only">{code}</span>
      </Button>
      {open === 'message' && (
        <Dialog title={t.send} onClose={() => setOpen(null)}>
          <InviteMessage invite={invite} />
        </Dialog>
      )}
      {open === 'cancel' && (
        <ConfirmDialog title={t.ask} yes={t.yes} onYes={cancel} busy={send.isPending} onClose={() => setOpen(null)}>
          <p>{t.about(code)}</p>
        </ConfirmDialog>
      )}
    </li>
  );
}
