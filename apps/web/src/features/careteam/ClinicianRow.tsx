import { useState } from 'react';

import type { ClinicianAssignment } from '../../api/types';
import { Avatar } from '../../components/ui/Avatar';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { useToast } from '../../components/ui/useToast';
import { dateText } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { TEAM } from './paths';
import { permissionTexts } from './texts';

const pt = {
  since: (day: string) => `Desde ${day}`,
  end: 'Terminar',
  ask: (name: string) => `Terminar o acompanhamento com ${name}?`,
  about: 'Esta pessoa deixa de ver os seus dados e as consultas marcadas ficam canceladas. Para voltar, precisa de um novo convite.',
  yes: 'Sim, terminar',
  done: (name: string) => `${name} já não vê os seus dados`,
};
const en: typeof pt = {
  since: (day) => `Since ${day}`,
  end: 'End',
  ask: (name) => `End the follow-up with ${name}?`,
  about: 'They will stop seeing your data, and booked consultations are cancelled. To come back, they need a new invitation.',
  yes: 'Yes, end it',
  done: (name) => `${name} no longer sees your data`,
};

/** A doctor or a nurse who follows the person. They see everything, so there is no level to change. */
export function ClinicianRow({ clinician }: { clinician: ClinicianAssignment }) {
  const t = useCopy({ pt, en });
  const permissions = useCopy(permissionTexts);
  const locale = useLocale();
  const toast = useToast();
  const send = useSend([TEAM]);
  const [asking, setAsking] = useState(false);
  const { id, full_name: name, specialty_label, institution, start_date } = clinician;

  function end() {
    send.mutate(
      { method: 'POST', path: `/v1/assignments/${id}/end` },
      {
        onSuccess: () => {
          toast(t.done(name));
          setAsking(false);
        },
      },
    );
  }

  return (
    <li className="row">
      <Avatar name={name} />
      <span className="row__text">
        <strong>{name}</strong>
        <span lang="pt-PT">{[specialty_label, institution].filter(Boolean).join(', ')}</span>
        <span>
          {permissions.full_access.sees} {t.since(dateText(start_date, locale))}.
        </span>
      </span>
      <Button look="soft" onClick={() => setAsking(true)}>
        {t.end} <span className="sr-only">{name}</span>
      </Button>
      {asking && (
        <ConfirmDialog title={t.ask(name)} yes={t.yes} onYes={end} busy={send.isPending} onClose={() => setAsking(false)}>
          <p>{t.about}</p>
          <FormError error={send.error} />
        </ConfirmDialog>
      )}
    </li>
  );
}
