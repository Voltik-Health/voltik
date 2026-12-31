import { useState } from 'react';

import type { CaregiverLink, CarePermission } from '../../api/types';
import { Avatar } from '../../components/ui/Avatar';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog, Dialog } from '../../components/ui/Dialog';
import { ChoiceField, TextField } from '../../components/ui/Field';
import { useToast } from '../../components/ui/useToast';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { TEAM } from './paths';
import { permissionTexts, relationText } from './texts';

const pt = {
  change: 'Mudar',
  what: 'O que pode ver?',
  save: 'Guardar',
  saved: 'Alterações guardadas',
  revoke: 'Tirar o acesso',
  revokeAsk: (name: string) => `Tirar o acesso a ${name}?`,
  revokeAbout: 'Deixa de ver os seus dados e de receber os seus alertas.',
  reason: 'Motivo (opcional)',
  reasonHint: 'A pessoa não vê o que escrever aqui.',
  revokeYes: 'Sim, tirar o acesso',
  revoked: (name: string) => `${name} já não vê os seus dados`,
};
const en: typeof pt = {
  change: 'Change',
  what: 'What can they see?',
  save: 'Save',
  saved: 'Changes saved',
  revoke: 'Remove access',
  revokeAsk: (name) => `Remove access for ${name}?`,
  revokeAbout: 'They will stop seeing your data and getting your alerts.',
  reason: 'Reason (optional)',
  reasonHint: 'They do not see what you write here.',
  revokeYes: 'Yes, remove access',
  revoked: (name) => `${name} no longer sees your data`,
};

/** Someone of the family: what they see, and the way to change it or take it away. */
export function CaregiverRow({ caregiver }: { caregiver: CaregiverLink }) {
  const t = useCopy({ pt, en });
  const permissions = useCopy(permissionTexts);
  const locale = useLocale();
  const [open, setOpen] = useState<'access' | 'revoke' | null>(null);
  const { full_name: name, relationship, permission_level } = caregiver;
  return (
    <li className="row">
      <Avatar name={name} />
      <span className="row__text">
        <strong>{name}</strong>
        {relationship && <span>{relationText(relationship, locale)}</span>}
        <span>{permissions[permission_level].sees}</span>
      </span>
      <Button look="soft" onClick={() => setOpen('access')}>
        {t.change} <span className="sr-only">{name}</span>
      </Button>
      {open === 'access' && <AccessDialog caregiver={caregiver} onRevoke={() => setOpen('revoke')} onClose={() => setOpen(null)} />}
      {open === 'revoke' && <RevokeDialog caregiver={caregiver} onClose={() => setOpen(null)} />}
    </li>
  );
}

type Props = { caregiver: CaregiverLink; onClose: () => void };

function AccessDialog({ caregiver, onRevoke, onClose }: Props & { onRevoke: () => void }) {
  const t = useCopy({ pt, en });
  const permissions = useCopy(permissionTexts);
  const toast = useToast();
  const send = useSend<CaregiverLink>([TEAM]);
  const [level, setLevel] = useState<CarePermission>(caregiver.permission_level);

  function save() {
    send.mutate(
      { method: 'PATCH', path: `/v1/me/caregivers/${caregiver.id}`, body: { permission_level: level } },
      {
        onSuccess: () => {
          toast(t.saved);
          onClose();
        },
      },
    );
  }

  return (
    <Dialog title={caregiver.full_name} onClose={onClose}>
      <ChoiceField
        label={t.what}
        name="permission_level"
        value={level}
        onChange={setLevel}
        options={(Object.keys(permissions) as CarePermission[]).map((value) => ({ value, label: permissions[value].name, detail: permissions[value].invite }))}
      />
      <FormError error={send.error} />
      <footer className="actions">
        <Button busy={send.isPending} onClick={save}>
          {t.save}
        </Button>
        <Button look="danger" onClick={onRevoke}>
          {t.revoke}
        </Button>
      </footer>
    </Dialog>
  );
}

function RevokeDialog({ caregiver, onClose }: Props) {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const send = useSend([TEAM]);
  const [reason, setReason] = useState('');

  function revoke() {
    send.mutate(
      { method: 'POST', path: `/v1/me/caregivers/${caregiver.id}/revoke`, body: { reason: reason.trim() || null } },
      {
        onSuccess: () => {
          toast(t.revoked(caregiver.full_name));
          onClose();
        },
      },
    );
  }

  return (
    <ConfirmDialog title={t.revokeAsk(caregiver.full_name)} yes={t.revokeYes} onYes={revoke} busy={send.isPending} onClose={onClose}>
      <p>{t.revokeAbout}</p>
      <TextField label={t.reason} hint={t.reasonHint} value={reason} onChange={setReason} maxLength={255} autoComplete="off" />
      <FormError error={send.error} />
    </ConfirmDialog>
  );
}
